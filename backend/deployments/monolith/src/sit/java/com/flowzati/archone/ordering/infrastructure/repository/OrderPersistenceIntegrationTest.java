package com.flowzati.archone.ordering.infrastructure.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.ordering.domain.aggregate.Order;
import com.flowzati.archone.ordering.domain.entity.OrderLine;
import com.flowzati.archone.ordering.domain.enums.OrderStatus;
import com.flowzati.archone.ordering.infrastructure.persistence.jpa.model.OrderEntity;
import com.flowzati.archone.ordering.infrastructure.persistence.jpa.model.OrderLineEntity;
import com.flowzati.archone.ordering.infrastructure.persistence.jpa.repository.JpaOrderRepository;
import com.flowzati.archone.ordering.infrastructure.persistence.jpa.store.OrderStoreAdapter;
import com.flowzati.archone.testsupport.OrderFixtures;
import com.flowzati.archone.testsupport.PostgreSQLTestConfiguration;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;

@DataJpaTest(properties = "spring.data.jpa.repositories.enabled=false", showSql = false)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ImportAutoConfiguration(FlywayAutoConfiguration.class)
@ActiveProfiles("test")
@Import({
    PostgreSQLTestConfiguration.class,
    OrderStoreAdapter.class,
    OrderPersistenceIntegrationTest.RepositoryConfiguration.class
})
@DisplayName("Order PostgreSQL persistence adapter")
class OrderPersistenceIntegrationTest {

    private static final Instant RECEIVED_AT = Instant.parse("2026-07-23T08:00:00Z");
    private static final Instant BACKORDERED_AT = Instant.parse("2026-07-23T08:01:00Z");

    @Autowired
    private JpaOrderRepository jpaRepository;

    @Autowired
    private OrderStoreAdapter repositoryAdapter;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /** 訂單行的 {@code (owner_id, sku_code)} 有外鍵指向 {@code skus}，主檔必須先存在。 */
    @BeforeEach
    void seedCatalog() {
        OrderFixtures.seedCatalog(jdbcTemplate, OrderFixtures.OWNER_ID, "SKU-1", "SKU-2");
    }

    @Test
    @DisplayName("應寫入並還原完整 Order state 與 version")
    void persistsAndRestoresOrder() {
        UUID orderId = uuid(1);
        Order order = OrderFixtures.backorderedOrder(
                orderId, OrderFixtures.OWNER_ID, "SKU-1", 3, RECEIVED_AT, BACKORDERED_AT, null);

        repositoryAdapter.save(order);
        jpaRepository.flush();
        entityManager.clear();

        Order restored = repositoryAdapter.findById(orderId).orElseThrow();

        assertThat(restored.getId()).isEqualTo(orderId);
        assertThat(restored.getOwnerId()).isEqualTo(OrderFixtures.OWNER_ID);
        assertThat(restored.getDemand()).isEqualTo(Map.of("SKU-1", 3));
        assertThat(restored.getStatus()).isEqualTo(OrderStatus.PENDING);
        assertThat(restored.getReceivedAt()).isEqualTo(RECEIVED_AT);
        // fixture 不帶上游的下單時刻，往返之後仍然不帶。
        assertThat(restored.getPlacedAt()).isNull();
        assertThat(restored.getAllocatedAt()).isNull();
        assertThat(restored.getCancelledAt()).isNull();
        assertThat(restored.getVersion()).isZero();
    }

    @Test
    @DisplayName("應持久化並還原 FULFILLED 與 fulfilledAt")
    void persistsAndRestoresFulfilledOrder() {
        UUID orderId = uuid(5);
        Instant allocatedAt = RECEIVED_AT.plusSeconds(10);
        Instant fulfilledAt = RECEIVED_AT.plusSeconds(20);
        UUID shipmentId = uuid(6);
        Order order = OrderFixtures.pendingOrder(orderId, "SKU-1", 3, RECEIVED_AT);
        order.markAllocated(allocatedAt);
        order.markFulfilled(shipmentId, fulfilledAt);

        repositoryAdapter.save(order);
        jpaRepository.flush();
        entityManager.clear();

        Order restored = repositoryAdapter.findById(orderId).orElseThrow();

        assertThat(restored.getStatus()).isEqualTo(OrderStatus.FULFILLED);
        assertThat(restored.getAllocatedAt()).isEqualTo(allocatedAt);
        assertThat(restored.getFulfilledAt()).isEqualTo(fulfilledAt);
        assertThat(restored.getFulfilledByShipmentId()).isEqualTo(shipmentId);
    }

    @Test
    @DisplayName("應持久化並還原取消 request correlation")
    void persistsAndRestoresCancellationCorrelation() {
        UUID orderId = uuid(7);
        UUID requestId = uuid(8);
        Instant cancelledAt = RECEIVED_AT.plusSeconds(20);
        String reason = "Customer requested cancellation";
        Order order = OrderFixtures.pendingOrder(orderId, "SKU-1", 3, RECEIVED_AT);
        order.cancel(requestId, cancelledAt, reason);

        repositoryAdapter.save(order);
        jpaRepository.flush();
        entityManager.clear();

        Order restored = repositoryAdapter.findById(orderId).orElseThrow();

        assertThat(restored.getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(restored.getCancelledAt()).isEqualTo(cancelledAt);
        assertThat(restored.getCancellationRequestId()).isEqualTo(requestId);
        assertThat(restored.getCancellationReason()).isEqualTo(reason);
    }

    @Test
    @DisplayName("找不到 Order 時應忠實回傳 empty Optional")
    void returnsEmptyWhenOrderDoesNotExist() {
        assertThat(repositoryAdapter.findById(uuid(1))).isEmpty();
    }

    // 「查同 SKU 的缺貨佇列」那支測試移除了：那個查詢已不在 OrderRepository 上。
    //
    // 待配佇列現在由 demand_lines view 回答，而它的範圍、排序與「還欠什麼」的判準都不同——
    // 含倉別、依 order_id（UUID v7，等於到達順序）排序、以有無預留決定而不是看訂單狀態。
    // 對應的測試屬於 DemandRepository 的 SIT。

    @Test
    @DisplayName("stale Order snapshot 寫回時應被 optimistic locking 拒絕")
    void rejectsStaleVersion() {
        UUID orderId = uuid(1);
        persistOrder(orderId, "SKU-1", OrderStatus.PENDING, null, null);
        entityManager.clear();
        Order staleOrder = repositoryAdapter.findById(orderId).orElseThrow();

        jdbcTemplate.update("UPDATE orders SET version = version + 1 WHERE id = ?", orderId);
        entityManager.clear();

        assertThatThrownBy(() -> {
                    repositoryAdapter.save(staleOrder);
                    jpaRepository.flush();
                })
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }

    @ParameterizedTest(name = "[{index}] quantity={0}")
    @ValueSource(ints = {0, -1})
    @DisplayName("資料庫應拒絕非正數的訂單行數量——數量隨 sku 一起搬到了行上")
    void rejectsNonPositiveLineQuantity(int quantity) {
        persistOrder(uuid(1), "SKU-1", OrderStatus.PENDING, null, null);

        assertThatThrownBy(() -> jdbcTemplate.update("""
        INSERT INTO order_lines (id, order_id, line_no, owner_id, sku_code, quantity)
        VALUES (?, ?, 2, ?, ?, ?)
        """, uuid(9), uuid(1), OrderFixtures.OWNER_ID, "SKU-2", quantity))
                .isInstanceOf(DataIntegrityViolationException.class)
                .rootCause()
                .hasMessageContaining("ck_order_lines_quantity_positive");
    }

    @Test
    @DisplayName("訂單行指向該貨主沒有的 SKU 時應被外鍵擋下")
    void rejectsLineReferencingASkuTheOwnerDoesNotHave() {
        Order order = OrderFixtures.pendingOrder(uuid(1), "SKU-NOT-IN-CATALOG", 3, RECEIVED_AT);

        // 應用層刻意不預先查主檔：多一層檢查只換到更好的錯誤訊息，卻多一條「檢查通過但
        // 寫入時已被刪除」的競爭路徑。完整性由外鍵保證。
        //
        // 只斷言「被擋下」，不斷言「資料庫裡沒殘留」——後者靠的是交易回滾，而那已由
        // DatabaseFoundationIntegrationTest 的「交易失敗時應回滾資料庫變更」驗過。在這裡再驗
        // 一次得跳出交易（constraint 違反後同一交易的任何查詢都會失敗於 aborted），換到的只是
        // 同一個機制的第二份覆蓋。
        assertThatThrownBy(() -> {
                    repositoryAdapter.save(order);
                    jpaRepository.flush();
                })
                .isInstanceOf(DataIntegrityViolationException.class)
                .rootCause()
                .hasMessageContaining("fk_order_lines_sku");
    }

    @Test
    @DisplayName("同一貨主的同一上游單號不得建立第二筆訂單")
    void rejectsDuplicateExternalOrderNoWithinOneOwner() {
        repositoryAdapter.save(orderWithExternalNo(uuid(1), "EXT-DUP"));
        jpaRepository.flush();

        // 這裡失敗是刻意的：本階段尚未實作冪等，重送得到的是明確的錯誤而不是既有訂單。
        // 倉儲場景下，「靜默建立第二筆」是資料事故，「明確報錯」只是錯誤訊息。
        assertThatThrownBy(() -> {
                    repositoryAdapter.save(orderWithExternalNo(uuid(2), "EXT-DUP"));
                    jpaRepository.flush();
                })
                .isInstanceOf(DataIntegrityViolationException.class)
                .rootCause()
                .hasMessageContaining("uq_orders_owner_external_no");
    }

    @Test
    @DisplayName("不同貨主應可使用相同的上游單號")
    void allowsTheSameExternalOrderNoAcrossOwners() {
        OrderFixtures.seedCatalog(jdbcTemplate, OrderFixtures.OTHER_OWNER_ID, "SKU-1");
        repositoryAdapter.save(orderWithExternalNo(uuid(1), "EXT-SHARED"));
        repositoryAdapter.save(Order.rehydrate(
                uuid(2),
                OrderFixtures.OTHER_OWNER_ID,
                "EXT-SHARED",
                OrderFixtures.deliveryTerms(),
                List.of(OrderLine.create(uuid(12), 1, OrderFixtures.OTHER_OWNER_ID, "SKU-1", 3, null)),
                OrderStatus.PENDING,
                RECEIVED_AT,
                null,
                null,
                null,
                null,
                null));
        jpaRepository.flush();

        assertThat(jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM orders WHERE external_order_no = 'EXT-SHARED'", Integer.class))
                .isEqualTo(2);
    }

    @Test
    @DisplayName("應以下單時間遞減取最近訂單，並在時間相同時以 ID 穩定排序")
    void findsRecentOrdersInStableDescendingOrder() {
        // 前三筆刻意共用同一個 received_at：沒有 id 作為 tie-breaker 的話，重複查詢的順序不保證一致
        persistOrder(uuid(1), "SKU-1", OrderStatus.PENDING, null, null);
        persistOrder(uuid(2), "SKU-1", OrderStatus.PENDING, null, null);
        persistOrder(uuid(3), "SKU-2", OrderStatus.PENDING, null, null);
        persistOrderAt(uuid(4), "SKU-1", RECEIVED_AT.plusSeconds(1));
        entityManager.clear();

        assertThat(repositoryAdapter.findRecent(10))
                .extracting(Order::getId)
                .containsExactly(uuid(4), uuid(3), uuid(2), uuid(1));
        assertThat(repositoryAdapter.findRecent(2)).extracting(Order::getId).containsExactly(uuid(4), uuid(3));
        assertThat(repositoryAdapter.findRecent(10))
                .extracting(Order::getId)
                .containsExactly(uuid(4), uuid(3), uuid(2), uuid(1));
    }

    @Test
    @DisplayName("限定貨主時只取那些貨主的訂單，沒有任何貨主時沒有結果")
    void limitsRecentOrdersToGivenOwners() {
        OrderFixtures.seedCatalog(jdbcTemplate, OrderFixtures.OTHER_OWNER_ID, "SKU-1");
        persistOrder(uuid(1), "SKU-1", OrderStatus.PENDING, null, null);
        persistOrder(uuid(2), OrderFixtures.OTHER_OWNER_ID, "SKU-1", OrderStatus.PENDING, null, null, RECEIVED_AT);
        entityManager.clear();

        assertThat(repositoryAdapter.findRecent(Set.of(OrderFixtures.OWNER_ID), 10))
                .extracting(Order::getId)
                .containsExactly(uuid(1));
        assertThat(repositoryAdapter.findRecent(Set.of(OrderFixtures.OWNER_ID, OrderFixtures.OTHER_OWNER_ID), 10))
                .extracting(Order::getId)
                .containsExactly(uuid(2), uuid(1));
        assertThat(repositoryAdapter.findRecent(Set.of(), 10)).isEmpty();
    }

    @Test
    @DisplayName("migration 應建立支援最近訂單查詢的 index，方向與 ORDER BY 一致")
    void createsRecentOrdersIndex() {
        String indexDefinition = jdbcTemplate.queryForObject("""
        SELECT indexdef
        FROM pg_indexes
        WHERE schemaname = 'public'
          AND tablename = 'orders'
          AND indexname = 'idx_orders_recent'
        """, String.class);

        assertThat(indexDefinition).contains("(received_at DESC, id DESC)");
    }

    /** 一張指定上游單號的訂單——上游單號正是 unique constraint 的一半。 */
    private Order orderWithExternalNo(UUID orderId, String externalOrderNo) {
        return Order.rehydrate(
                orderId,
                OrderFixtures.OWNER_ID,
                externalOrderNo,
                OrderFixtures.deliveryTerms(),
                List.of(OrderLine.create(IdGenerator.nextId(), 1, OrderFixtures.OWNER_ID, "SKU-1", 3, null)),
                OrderStatus.PENDING,
                RECEIVED_AT,
                null,
                null,
                null,
                null,
                null);
    }

    private void persistOrder(UUID id, String sku, OrderStatus status, Instant allocatedAt, Instant backorderedSince) {
        persistOrder(id, OrderFixtures.OWNER_ID, sku, status, allocatedAt, backorderedSince, RECEIVED_AT);
    }

    private void persistOrder(
            UUID id,
            UUID ownerId,
            String sku,
            OrderStatus status,
            Instant allocatedAt,
            Instant backorderedSince,
            Instant receivedAt) {
        jpaRepository.saveAndFlush(new OrderEntity(
                id,
                ownerId,
                "EXT-" + id,
                "100",
                "台北市中正區重慶南路一段 122 號",
                LocalDate.of(2026, 8, 1),
                OrderFixtures.DISPATCH_BY,
                OrderFixtures.RELEASE_PRIORITY,
                OrderFixtures.FACILITY_ID,
                com.flowzati.archone.ordering.domain.enums.DeliveryMethod.OWN_FLEET,
                null,
                List.of(new OrderLineEntity(IdGenerator.nextId(), 1, ownerId, sku, 1, null)),
                status,
                receivedAt,
                // 上游的下單時刻——這些 fixture 一律不帶，它們驗的是排序與狀態，與上游時間無關。
                null,
                allocatedAt,
                backorderedSince,
                null,
                null));
    }

    private void persistOrderAt(UUID id, String sku, Instant receivedAt) {
        persistOrder(id, OrderFixtures.OWNER_ID, sku, OrderStatus.PENDING, null, null, receivedAt);
    }

    private static UUID uuid(int suffix) {
        return UUID.fromString("00000000-0000-0000-0000-%012d".formatted(suffix));
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableJpaRepositories(basePackageClasses = JpaOrderRepository.class)
    static class RepositoryConfiguration {}
}
