package com.flowzati.archone.fulfillment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.flowzati.archone.ArchoneApplication;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.fulfillment.application.enums.CancellationRecordType;
import com.flowzati.archone.fulfillment.application.state.CancellationRecord;
import com.flowzati.archone.fulfillment.application.store.CancellationRecordStore;
import com.flowzati.archone.ordering.application.store.OrderRecordStore;
import com.flowzati.archone.ordering.domain.valueobject.OrderRecord;
import com.flowzati.archone.testsupport.PostgreSQLTestConfiguration;
import com.flowzati.archone.testsupport.SitDatabase;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(
        classes = ArchoneApplication.class,
        properties = "spring.kafka.listener.auto-startup=false",
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(PostgreSQLTestConfiguration.class)
@DisplayName("訂單操作紀錄的儲存")
class OrderRecordStorageIntegrationTest {

    private static final Map<String, String> INSERTS = Map.of(
            "order_records",
            "INSERT INTO order_records (order_id, type) VALUES (gen_random_uuid(), 'PLACED')",
            "order_cancellation_records",
            "INSERT INTO order_cancellation_records (order_id, cancellation_request_id, type, reason)"
                    + " VALUES (gen_random_uuid(), gen_random_uuid(), 'REQUESTED', '客戶改變心意')",
            "stock_operation_records",
            "INSERT INTO stock_operation_records (stock_operation_id, type)"
                    + " VALUES (gen_random_uuid(), 'RESERVED')",
            "outbound_shipment_records",
            "INSERT INTO outbound_shipment_records (shipment_id, type) VALUES (gen_random_uuid(), 'CREATED')");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private CancellationRecordStore cancellationRecordStore;

    @Autowired
    private OrderRecordStore orderRecordStore;

    @AfterEach
    void clearDatabase() {
        SitDatabase.clear(jdbcTemplate);
    }

    @Test
    @DisplayName("四張紀錄表都只能新增：直接在資料庫修改或刪除會被拒絕")
    void neverChangesRecords() {
        INSERTS.forEach((table, insert) -> {
            for (String change : new String[] {"UPDATE " + table + " SET type = type", "DELETE FROM " + table}) {
                // 指向的訂單、出貨單並不存在；交易結束前就被拒絕並還原，不會走到檢查關聯的那一步。
                assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(ignored -> {
                            jdbcTemplate.update(insert);
                            jdbcTemplate.update(change);
                        }))
                        .as(change)
                        .hasMessageContaining("only accepts new rows");
            }
        });
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM pg_trigger WHERE tgname = 'trg_stock_operation_record_lines_append_only'",
                        Integer.class))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("同一次取消申請重送，申請與拒絕都各只留一筆")
    void keepsOneRecordPerCancellationRequest() {
        UUID orderId = IdGenerator.nextId();
        UUID requestId = IdGenerator.nextId();
        var requested = new CancellationRecord(orderId, requestId, CancellationRecordType.REQUESTED, "客戶改變心意", null);

        cancellationRecordStore.save(requested);
        cancellationRecordStore.save(requested);
        cancellationRecordStore.save(CancellationRecord.rejected(orderId, requestId));
        cancellationRecordStore.save(CancellationRecord.rejected(orderId, requestId));

        assertThat(cancellationRecordStore.findByOrderId(orderId))
                .extracting(entry -> entry.type())
                .containsExactly(CancellationRecordType.REQUESTED, CancellationRecordType.REJECTED);
    }

    @Test
    @DisplayName("訂單拒絕同一次取消申請兩次只留一筆；另一次申請另外留一筆")
    void keepsOneRejectionPerRequestOnAnOrder() {
        UUID orderId = IdGenerator.nextId();
        UUID requestId = IdGenerator.nextId();

        transactionTemplate.executeWithoutResult(transaction -> {
            orderRecordStore.save(OrderRecord.cancellationRejected(orderId, requestId));
            orderRecordStore.save(OrderRecord.cancellationRejected(orderId, requestId));
            orderRecordStore.save(OrderRecord.cancellationRejected(orderId, IdGenerator.nextId()));

            assertThat(jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM order_records WHERE order_id = ?", Integer.class, orderId))
                    .isEqualTo(2);
            // 這張訂單並不存在，不留下這些紀錄。
            transaction.setRollbackOnly();
        });
    }
}
