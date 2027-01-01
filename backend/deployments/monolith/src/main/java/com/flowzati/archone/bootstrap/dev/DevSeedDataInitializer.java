package com.flowzati.archone.bootstrap.dev;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.identity.application.store.UserStore;
import com.flowzati.archone.identity.domain.aggregate.User;
import com.flowzati.archone.identity.domain.enums.Role;
import com.flowzati.archone.inventory.balance.application.store.StockQuantStore;
import com.flowzati.archone.inventory.balance.domain.aggregate.StockQuant;
import com.flowzati.archone.inventory.location.application.store.StockLocationStore;
import com.flowzati.archone.inventory.location.domain.entity.StockLocation;
import com.flowzati.archone.inventory.location.domain.enums.LocationUsageType;
import com.flowzati.archone.inventory.movement.application.store.StockMoveLineStore;
import com.flowzati.archone.inventory.movement.application.store.StockMoveStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationStore;
import com.flowzati.archone.inventory.movement.application.store.StockOperationTypeStore;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockMove;
import com.flowzati.archone.inventory.movement.domain.aggregate.StockOperation;
import com.flowzati.archone.inventory.movement.domain.entity.StockMoveLine;
import com.flowzati.archone.inventory.movement.domain.entity.StockOperationType;
import com.flowzati.archone.inventory.movement.domain.enums.MovementAssignmentPolicy;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationDirection;
import com.flowzati.archone.inventory.movement.domain.enums.StockOperationState;
import com.flowzati.archone.inventory.movement.domain.valueobject.ExpiryRequirement;
import com.flowzati.archone.inventory.movement.domain.valueobject.StockOperationSource;
import com.flowzati.archone.logisticsdata.application.store.CarrierStore;
import com.flowzati.archone.logisticsdata.application.store.FacilityStore;
import com.flowzati.archone.logisticsdata.application.store.OwnerStore;
import com.flowzati.archone.logisticsdata.application.store.ProductStore;
import com.flowzati.archone.logisticsdata.application.store.SkuStore;
import com.flowzati.archone.logisticsdata.domain.aggregate.Carrier;
import com.flowzati.archone.logisticsdata.domain.aggregate.Facility;
import com.flowzati.archone.logisticsdata.domain.aggregate.Owner;
import com.flowzati.archone.logisticsdata.domain.aggregate.Product;
import com.flowzati.archone.logisticsdata.domain.aggregate.Sku;
import com.flowzati.archone.logisticsdata.domain.enums.TemperatureZoneType;
import com.flowzati.archone.logisticsdata.domain.valueobject.CarrierDetails;
import com.flowzati.archone.ordering.application.store.OrderStore;
import com.flowzati.archone.ordering.domain.aggregate.Order;
import com.flowzati.archone.ordering.domain.entity.OrderLine;
import com.flowzati.archone.ordering.domain.enums.DeliveryMethod;
import com.flowzati.archone.ordering.domain.enums.OrderStatus;
import com.flowzati.archone.ordering.domain.valueobject.DeliveryTerms;
import com.flowzati.archone.outbound.loading.application.store.DockDoorStore;
import com.flowzati.archone.outbound.loading.domain.aggregate.DockDoor;
import com.flowzati.archone.outbound.loading.domain.valueobject.DockDoorDetails;
import jakarta.transaction.Transactional;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Creates a small, internally consistent dataset for local development only.
 *
 * <p>資料的組合是刻意的，每一項都為了讓某個後續決策在畫面上看得出來：
 *
 * <ul>
 *   <li><strong>兩個貨主共用同一個 {@code sku_code}</strong>（{@code SKU-AVAILABLE}）——
 *       3PL 撞號情境的最小再現。跨貨主隔離要靠它驗證。
 *   <li><strong>拆單許可一真一假</strong>——同一組庫存、同樣需求，兩種結果，是選點決策
 *       最強的對比。
 *   <li><strong>常溫與冷凍各一款</strong>——溫層硬約束要有兩種溫層才看得出篩掉了什麼。
 *   <li><strong>其中一款帶兩個重量不同的規格</strong>——讓「款／規格」兩層在畫面上看得
 *       出來，重量不同才驗得到成本函數。
 * </ul>
 *
 * <p><strong>庫存以效期相對於今天計算，不寫死日期。</strong>寫死的話種子會過期——「還有一個
 * 月到期」的那批，過三個月之後變成過期批，而排序與過期的示範就全錯了。相對計算讓**批與批
 * 之間的關係**恆定，而那正是這份資料要展示的東西。
 */
@Component
@Profile("dev")
public class DevSeedDataInitializer implements ApplicationRunner {

    public static final String DEMO_PASSWORD = "archone-demo";

    public static final String AVAILABLE_SKU = "SKU-AVAILABLE";
    public static final String EMPTY_SKU = "SKU-EMPTY";
    public static final String PARTIALLY_RESERVED_SKU = "SKU-PARTIALLY-RESERVED";

    public static final UUID FIRST_OWNER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    /** 與上一個貨主共用 {@link #AVAILABLE_SKU} 與 {@link #EMPTY_SKU} 兩個代碼。 */
    public static final UUID SECOND_OWNER_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");

    /**
     * 三個倉庫，兩個貨主各掛兩個、共用中部倉。
     *
     * <p>三件事要同時成立：同一貨主有多個倉、不同貨主的倉不同、**一個倉服務多個貨主**。
     * 第三件是 3PL 的定義性特徵——少了它，一個「以倉庫而非指派關係做過濾」的錯誤實作會安靜
     * 通過，因為每個倉剛好只屬於一個貨主時兩種寫法結果相同。
     */
    public static final UUID NORTH_FACILITY_ID = UUID.fromString("00000000-0000-0000-0000-000000000011");

    public static final UUID CENTRAL_FACILITY_ID = UUID.fromString("00000000-0000-0000-0000-000000000012");
    public static final UUID SOUTH_FACILITY_ID = UUID.fromString("00000000-0000-0000-0000-000000000013");

    /**
     * 位置：每個倉一個內部位置，加上三個不屬於任何倉的虛擬位置。
     *
     * <p>虛擬位置是搬運的另一端——入庫從供應商來、出庫往客戶去，而那兩個地方不是本系統經營
     * 的倉。此階段沒有任何東西讀它們，但值域必須一次定完，理由見 {@code seedLocations()}。
     */
    public static final UUID NORTH_STOCK_LOCATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000021");

    public static final UUID CENTRAL_STOCK_LOCATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000022");
    public static final UUID SOUTH_STOCK_LOCATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000023");
    public static final UUID VENDORS_LOCATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000024");
    public static final UUID CUSTOMERS_LOCATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000025");
    public static final UUID INVENTORY_ADJUSTMENT_LOCATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000026");

    /** 要求重量、每箱各有物流單號的物流商；示範訂單都指定這一家。 */
    public static final UUID FIRST_CARRIER_ID = UUID.fromString("00000000-0000-0000-0000-000000000051");

    /** 不要求重量、同一張單的箱子可以共用物流單號。 */
    public static final UUID SECOND_CARRIER_ID = UUID.fromString("00000000-0000-0000-0000-000000000052");

    /** 已停用，下單畫面不會列出。 */
    public static final UUID DISABLED_CARRIER_ID = UUID.fromString("00000000-0000-0000-0000-000000000053");

    /** 示範倉庫的門口：北部倉兩個，其他倉庫各一個。 */
    public static final UUID NORTH_FIRST_DOCK_DOOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000061");

    public static final UUID NORTH_SECOND_DOCK_DOOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000062");
    public static final UUID CENTRAL_DOCK_DOOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000063");
    public static final UUID SOUTH_DOCK_DOOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000064");

    /** 每個倉一個出庫作業類型。入庫與內部調撥還沒有產生者，因此不建。 */
    public static final UUID NORTH_OUTBOUND_TYPE_ID = UUID.fromString("00000000-0000-0000-0000-000000000031");

    public static final UUID CENTRAL_OUTBOUND_TYPE_ID = UUID.fromString("00000000-0000-0000-0000-000000000032");
    public static final UUID SOUTH_OUTBOUND_TYPE_ID = UUID.fromString("00000000-0000-0000-0000-000000000033");
    /** 每個倉一個入庫作業類型，保留作為倉庫作業主檔；availability 路徑不會使用它。 */
    public static final UUID NORTH_INBOUND_TYPE_ID = UUID.fromString("00000000-0000-0000-0000-000000000034");

    public static final UUID CENTRAL_INBOUND_TYPE_ID = UUID.fromString("00000000-0000-0000-0000-000000000035");
    public static final UUID SOUTH_INBOUND_TYPE_ID = UUID.fromString("00000000-0000-0000-0000-000000000036");

    public static final String AMBIENT_PRODUCT_CODE = "P-TEA";
    public static final String FROZEN_PRODUCT_CODE = "P-DUMPLING";

    /**
     * {@link #AVAILABLE_SKU} 在甲貨主北部倉分成四批，四批各自展示一件事：
     *
     * <ul>
     *   <li><b>近效期</b>——FEFO 會先取的那一批。
     *   <li><b>中效期、早入庫</b>與<b>中效期、晚入庫</b>——**同效期不同入庫日**。少了這一對，
     *       同效期的 tie-breaker 完全沒有被測到，而「同一生產批分兩車送到」是最常見的情況。
     *   <li><b>已過期</b>——「有貨但一件都出不了」與「什麼都沒有」在畫面上必須分得開。
     * </ul>
     */
    public static final UUID NEAR_EXPIRY_STOCK_QUANT_ID = UUID.fromString("00000000-0000-0000-0000-000000000101");

    public static final UUID EMPTY_STOCK_QUANT_ID = UUID.fromString("00000000-0000-0000-0000-000000000102");
    public static final UUID PARTIALLY_RESERVED_STOCK_QUANT_ID =
            UUID.fromString("00000000-0000-0000-0000-000000000103");
    public static final UUID MID_EXPIRY_EARLY_ARRIVAL_STOCK_QUANT_ID =
            UUID.fromString("00000000-0000-0000-0000-000000000104");
    public static final UUID MID_EXPIRY_LATE_ARRIVAL_STOCK_QUANT_ID =
            UUID.fromString("00000000-0000-0000-0000-000000000105");
    public static final UUID EXPIRED_STOCK_QUANT_ID = UUID.fromString("00000000-0000-0000-0000-000000000106");
    /** 乙貨主南部倉的 {@link #AVAILABLE_SKU}：**充足**，卻配不出去——見 {@link #BASKET_ORDER_ID}。 */
    public static final UUID SECOND_OWNER_AVAILABLE_STOCK_QUANT_ID =
            UUID.fromString("00000000-0000-0000-0000-000000000107");

    public static final UUID PARTIALLY_RESERVED_ORDER_ID = UUID.fromString("00000000-0000-0000-0000-000000000201");
    public static final UUID BACKORDERED_ORDER_ID = UUID.fromString("00000000-0000-0000-0000-000000000203");
    /** 需求 80 件，跨近效期的 60 與中效期的 20——多批取用與多筆預留唯一的資料來源。 */
    public static final UUID SPANNING_ORDER_ID = UUID.fromString("00000000-0000-0000-0000-000000000205");
    /**
     * 一張跨兩個 SKU 的缺貨單：{@link #AVAILABLE_SKU} 很充足，{@link #EMPTY_SKU} 一件都沒有。
     *
     * <p><b>操作台一打開就看得到「有貨卻不配」</b>，而那正是 ship-complete 的內容——整張配或
     * 整張不配，所以充足的那一行一件都不會被鎖住。這是全域最反直覺的一條規則，種子裡沒有它的
     * 話，要看到得自己先湊出一張多 SKU 的單再讓其中一個缺貨。
     */
    public static final UUID BASKET_ORDER_ID = UUID.fromString("00000000-0000-0000-0000-000000000207");

    private static final UUID PARTIALLY_RESERVED_LINE_ID = UUID.fromString("00000000-0000-0000-0000-000000000202");
    private static final UUID BACKORDERED_LINE_ID = UUID.fromString("00000000-0000-0000-0000-000000000204");
    private static final UUID SPANNING_LINE_ID = UUID.fromString("00000000-0000-0000-0000-000000000206");
    private static final UUID BASKET_PLENTIFUL_LINE_ID = UUID.fromString("00000000-0000-0000-0000-000000000208");
    private static final UUID BASKET_SHORT_LINE_ID = UUID.fromString("00000000-0000-0000-0000-000000000209");
    private static final UUID PARTIALLY_RESERVED_RESERVATION_ID =
            UUID.fromString("00000000-0000-0000-0000-000000000301");
    private static final UUID SPANNING_NEAR_RESERVATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000302");
    private static final UUID SPANNING_MID_RESERVATION_ID = UUID.fromString("00000000-0000-0000-0000-000000000303");
    private static final Instant PARTIALLY_RESERVED_AT = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant BACKORDERED_SINCE = Instant.parse("2026-01-01T00:00:00Z");
    /**
     * 上游說客戶下單的時刻，比我們收到早 90 分鐘——上游批次送單造成的延遲。
     *
     * <p>刻意早於收單時刻（{@code PARTIALLY_RESERVED_AT.minusSeconds(1)}）而不是相同：兩個值
     * 一樣的話，畫面上分不出「上游真的送了時間」與「我們把收單時刻填了進去」。
     */
    private static final Instant UPSTREAM_PLACED_AT = Instant.parse("2025-12-31T22:29:59Z");

    private final OwnerStore ownerStore;
    private final ProductStore productStore;
    private final SkuStore skuStore;
    private final FacilityStore facilityStore;
    private final CarrierStore carrierStore;
    private final StockLocationStore stockLocationStore;
    private final DockDoorStore dockDoorStore;
    private final StockQuantStore stockQuantStore;
    private final OrderStore orderStore;
    private final StockOperationStore stockOperationStore;
    private final StockMoveStore stockMoveStore;
    private final StockMoveLineStore stockMoveLineStore;
    private final StockOperationTypeStore stockOperationTypeStore;
    private final UserStore userStore;
    private final PasswordEncoder passwordEncoder;
    private final BusinessClock appClock;

    public DevSeedDataInitializer(
            OwnerStore ownerStore,
            ProductStore productStore,
            SkuStore skuStore,
            FacilityStore facilityStore,
            CarrierStore carrierStore,
            StockLocationStore stockLocationStore,
            DockDoorStore dockDoorStore,
            StockQuantStore stockQuantStore,
            OrderStore orderStore,
            StockOperationStore stockOperationStore,
            StockMoveStore stockMoveStore,
            StockMoveLineStore stockMoveLineStore,
            StockOperationTypeStore stockOperationTypeStore,
            UserStore userStore,
            PasswordEncoder passwordEncoder,
            BusinessClock appClock) {
        this.ownerStore = ownerStore;
        this.productStore = productStore;
        this.skuStore = skuStore;
        this.facilityStore = facilityStore;
        this.carrierStore = carrierStore;
        this.stockLocationStore = stockLocationStore;
        this.dockDoorStore = dockDoorStore;
        this.stockQuantStore = stockQuantStore;
        this.orderStore = orderStore;
        this.stockOperationStore = stockOperationStore;
        this.stockMoveStore = stockMoveStore;
        this.stockMoveLineStore = stockMoveLineStore;
        this.stockOperationTypeStore = stockOperationTypeStore;
        this.userStore = userStore;
        this.passwordEncoder = passwordEncoder;
        this.appClock = appClock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        seedCatalog();
        seedFacilities();
        seedCarriers();
        seedStockQuants();
        seedOrders();
        seedUsers();
    }

    /** 每種角色一個帳號，貨主人員各屬一個貨主。密碼公開在 repo 裡，只能用於 dev profile。 */
    private void seedUsers() {
        user(901, "warehouse", "倉庫人員", Role.WAREHOUSE_STAFF, Set.of());
        user(902, "owner-a", "甲貨主人員", Role.OWNER_STAFF, Set.of(FIRST_OWNER_ID));
        user(903, "owner-b", "乙貨主人員", Role.OWNER_STAFF, Set.of(SECOND_OWNER_ID));
        user(904, "support", "系統維運人員", Role.SYSTEM_SUPPORT, Set.of());
    }

    private void user(int idSuffix, String username, String displayName, Role role, Set<UUID> ownerIds) {
        if (userStore.findByUsername(username).isPresent()) {
            return;
        }
        userStore.save(new User(
                uuid(idSuffix), username, displayName, passwordEncoder.encode(DEMO_PASSWORD), role, true, ownerIds));
    }

    /**
     * 主檔必須先於庫存與訂單建立：訂單行的 {@code (owner_id, sku_code)} 有外鍵指向
     * {@code skus}。
     *
     * <p>{@code stock_quants} 同樣透過 {@code (owner_id, sku_code)} 參照 {@code skus}，
     * 所有示範批次使用的 SKU 都必須先建立。Seed 直接寫入現行模型，不依賴 migration 回填。
     */
    private void seedCatalog() {
        if (ownerStore.findById(FIRST_OWNER_ID).isPresent()) {
            return;
        }

        ownerStore.save(new Owner(FIRST_OWNER_ID, "OWNER-A", "甲貨主"));
        ownerStore.save(new Owner(SECOND_OWNER_ID, "OWNER-B", "乙貨主"));

        // 甲貨主：常溫一款帶兩個規格（重量不同），冷凍一款
        product(FIRST_OWNER_ID, 11, AMBIENT_PRODUCT_CODE, "烏龍茶", TemperatureZoneType.AMBIENT);
        product(FIRST_OWNER_ID, 12, FROZEN_PRODUCT_CODE, "冷凍水餃", TemperatureZoneType.FROZEN);
        // 條碼用 20 開頭的店內碼，不會撞到真實商品；留一個規格沒有條碼，示範現場改掃規格編碼。
        sku(FIRST_OWNER_ID, 21, AVAILABLE_SKU, AMBIENT_PRODUCT_CODE, "500ml", 520, "2000000000213");
        sku(FIRST_OWNER_ID, 22, EMPTY_SKU, AMBIENT_PRODUCT_CODE, "1L", 1000, "2000000000220");
        sku(FIRST_OWNER_ID, 23, PARTIALLY_RESERVED_SKU, FROZEN_PRODUCT_CODE, "500g", 500, null);

        // 乙貨主：刻意使用與甲貨主相同的款號與 SKU 代碼，且是完全不同的商品
        product(SECOND_OWNER_ID, 13, AMBIENT_PRODUCT_CODE, "麥茶", TemperatureZoneType.AMBIENT);
        sku(SECOND_OWNER_ID, 24, AVAILABLE_SKU, AMBIENT_PRODUCT_CODE, "600ml", 610, "2000000000244");
        sku(SECOND_OWNER_ID, 25, EMPTY_SKU, AMBIENT_PRODUCT_CODE, "1L", 1050, null);
    }

    /** 物流商必須先於訂單建立：示範訂單都指定第一家。 */
    private void seedCarriers() {
        if (carrierStore.findById(FIRST_CARRIER_ID).isPresent()) {
            return;
        }
        carrierStore.save(new Carrier(FIRST_CARRIER_ID, new CarrierDetails("SWIFT", "迅捷貨運", true, false, false)));
        carrierStore.save(new Carrier(SECOND_CARRIER_ID, new CarrierDetails("ISLAND", "環島物流", false, true, false)));
        carrierStore.save(new Carrier(DISABLED_CARRIER_ID, new CarrierDetails("OLDLINE", "舊線快遞", false, false, true)));
    }

    /**
     * 倉庫與指派。倉庫必須先於訂單建立：{@code orders} 的
     * {@code (owner_id, facility_id)} 有複合外鍵指向 {@code owner_facilities}。
     */
    private void seedFacilities() {
        if (facilityStore.findById(NORTH_FACILITY_ID).isPresent()) {
            return;
        }
        facilityStore.save(new Facility(NORTH_FACILITY_ID, "WH-NORTH", "北部倉"));
        facilityStore.save(new Facility(CENTRAL_FACILITY_ID, "WH-CENTRAL", "中部倉"));
        facilityStore.save(new Facility(SOUTH_FACILITY_ID, "WH-SOUTH", "南部倉"));

        seedLocations();
        seedStockOperationTypes();
        dockDoor(NORTH_FIRST_DOCK_DOOR_ID, NORTH_FACILITY_ID, "DOOR-1", "一號門");
        dockDoor(NORTH_SECOND_DOCK_DOOR_ID, NORTH_FACILITY_ID, "DOOR-2", "二號門");
        dockDoor(CENTRAL_DOCK_DOOR_ID, CENTRAL_FACILITY_ID, "DOOR-1", "一號門");
        dockDoor(SOUTH_DOCK_DOOR_ID, SOUTH_FACILITY_ID, "DOOR-1", "一號門");

        // 倉庫有儲位之後才能分配給貨主。
        facilityStore.assign(FIRST_OWNER_ID, NORTH_FACILITY_ID);
        facilityStore.assign(FIRST_OWNER_ID, CENTRAL_FACILITY_ID);
        facilityStore.assign(SECOND_OWNER_ID, CENTRAL_FACILITY_ID);
        facilityStore.assign(SECOND_OWNER_ID, SOUTH_FACILITY_ID);
    }

    private void dockDoor(UUID id, UUID facilityId, String code, String name) {
        dockDoorStore.save(new DockDoor(id, facilityId, new DockDoorDetails(code, name, false)));
    }

    /**
     * 每個倉一個出庫類型、一個入庫類型。
     *
     * <p>入庫類型是倉庫作業主檔的一部分，但目前沒有本地 receipt use case；外部倉儲系統發出的
     * availability event 只更新庫存投影，不使用入庫類型建立 operation 或 move。
     * <b>內部調撥仍然不建</b>，因為目前連主檔展示與執行路徑都沒有需要它。
     */
    private void seedStockOperationTypes() {
        outboundType(NORTH_OUTBOUND_TYPE_ID, NORTH_FACILITY_ID, NORTH_STOCK_LOCATION_ID, "北部倉出貨");
        outboundType(CENTRAL_OUTBOUND_TYPE_ID, CENTRAL_FACILITY_ID, CENTRAL_STOCK_LOCATION_ID, "中部倉出貨");
        outboundType(SOUTH_OUTBOUND_TYPE_ID, SOUTH_FACILITY_ID, SOUTH_STOCK_LOCATION_ID, "南部倉出貨");

        inboundType(NORTH_INBOUND_TYPE_ID, NORTH_FACILITY_ID, NORTH_STOCK_LOCATION_ID, "北部倉收貨");
        inboundType(CENTRAL_INBOUND_TYPE_ID, CENTRAL_FACILITY_ID, CENTRAL_STOCK_LOCATION_ID, "中部倉收貨");
        inboundType(SOUTH_INBOUND_TYPE_ID, SOUTH_FACILITY_ID, SOUTH_STOCK_LOCATION_ID, "南部倉收貨");
    }

    private void outboundType(UUID id, UUID facilityId, UUID stockLocationId, String name) {
        stockOperationTypeStore.save(new StockOperationType(
                id, facilityId, StockOperationDirection.OUTBOUND, name, stockLocationId, CUSTOMERS_LOCATION_ID));
    }

    /** 入庫的方向與出庫相反：供應商 → 該倉的庫存位置。 */
    private void inboundType(UUID id, UUID facilityId, UUID stockLocationId, String name) {
        stockOperationTypeStore.save(new StockOperationType(
                id, facilityId, StockOperationDirection.INBOUND, name, VENDORS_LOCATION_ID, stockLocationId));
    }

    /**
     * 位置：每個倉一個內部位置，加上三個虛擬位置。
     *
     * <p><b>三個虛擬位置在此階段沒有任何讀者</b>——還沒有東西移動貨。它們現在就建，是因為
     * {@code usage} 的值域必須一次定完：晚一步引入等於同時改 CHECK 約束與回頭補種子資料，
     * 把兩個獨立的失效模式放進同一次改動。參考資料多一列的成本是零，欄位多一個的成本是每個
     * 讀取端都要處理它。
     *
     * <p>命名沿用 {@code <倉代碼>/Stock}：一眼看得出屬於哪個倉，而不需要位置樹。虛擬位置沒有
     * 倉，因此是裸名——用途已經由 {@code usage} 說了，前綴只是重複。
     */
    private void seedLocations() {
        stockLocationStore.save(
                StockLocation.internal(NORTH_STOCK_LOCATION_ID, NORTH_FACILITY_ID, "WH-NORTH/Stock", "北部倉／庫存"));
        stockLocationStore.save(
                StockLocation.internal(CENTRAL_STOCK_LOCATION_ID, CENTRAL_FACILITY_ID, "WH-CENTRAL/Stock", "中部倉／庫存"));
        stockLocationStore.save(
                StockLocation.internal(SOUTH_STOCK_LOCATION_ID, SOUTH_FACILITY_ID, "WH-SOUTH/Stock", "南部倉／庫存"));

        stockLocationStore.save(
                StockLocation.virtual(VENDORS_LOCATION_ID, "Vendors", "供應商", LocationUsageType.SUPPLIER));
        stockLocationStore.save(
                StockLocation.virtual(CUSTOMERS_LOCATION_ID, "Customers", "客戶", LocationUsageType.CUSTOMER));
        stockLocationStore.save(StockLocation.virtual(
                INVENTORY_ADJUSTMENT_LOCATION_ID, "Inventory adjustment", "盤點調整", LocationUsageType.INVENTORY));
    }

    private void seedStockQuants() {
        LocalDate today = appClock.today();

        // 甲貨主北部倉的 SKU-AVAILABLE 分成四批。近效期那批已被跨批訂單全部吃掉（60/60），
        // 中效期早入庫那批被吃掉 20——因此畫面上同時看得到「配完的批」與「配一半的批」。
        batch(
                NEAR_EXPIRY_STOCK_QUANT_ID,
                FIRST_OWNER_ID,
                NORTH_STOCK_LOCATION_ID,
                AVAILABLE_SKU,
                today.minusMonths(2),
                today.plusMonths(1),
                60,
                60);
        batch(
                MID_EXPIRY_EARLY_ARRIVAL_STOCK_QUANT_ID,
                FIRST_OWNER_ID,
                NORTH_STOCK_LOCATION_ID,
                AVAILABLE_SKU,
                today.minusMonths(2),
                today.plusMonths(6),
                40,
                20);
        // 與上一批同效期、晚一個月入庫。兩者的先後只由入庫日決定，這是 tie-breaker 的唯一證據。
        batch(
                MID_EXPIRY_LATE_ARRIVAL_STOCK_QUANT_ID,
                FIRST_OWNER_ID,
                NORTH_STOCK_LOCATION_ID,
                AVAILABLE_SKU,
                today.minusMonths(1),
                today.plusMonths(6),
                30,
                0);
        // 有貨但已過期，配不到。不刪除、不隱藏——倉庫裡真的有這 25 件。
        batch(
                EXPIRED_STOCK_QUANT_ID,
                FIRST_OWNER_ID,
                NORTH_STOCK_LOCATION_ID,
                AVAILABLE_SKU,
                today.minusMonths(12),
                today.minusDays(1),
                25,
                0);

        // 乙貨主南部倉：on-hand 0。補這個 SKU 會喚醒下面那兩張缺貨單。
        batch(
                EMPTY_STOCK_QUANT_ID,
                SECOND_OWNER_ID,
                SOUTH_STOCK_LOCATION_ID,
                EMPTY_SKU,
                today.minusMonths(2),
                today.plusMonths(3),
                0,
                0);

        // 同一個貨主同一個倉的另一個 SKU，**一件都沒被預留**——即使跨 SKU 那張單需要它 5 件。
        // 整張單卡在 SKU-EMPTY，所以這 50 件動都不動。
        batch(
                SECOND_OWNER_AVAILABLE_STOCK_QUANT_ID,
                SECOND_OWNER_ID,
                SOUTH_STOCK_LOCATION_ID,
                AVAILABLE_SKU,
                today.minusMonths(1),
                today.plusMonths(8),
                50,
                0);

        batch(
                PARTIALLY_RESERVED_STOCK_QUANT_ID,
                FIRST_OWNER_ID,
                NORTH_STOCK_LOCATION_ID,
                PARTIALLY_RESERVED_SKU,
                today.minusMonths(2),
                today.plusMonths(9),
                20,
                0);
    }

    private void seedOrders() {
        if (orderStore.findById(PARTIALLY_RESERVED_ORDER_ID).isPresent()) {
            return;
        }

        // 甲貨主：一張數量已保留、還沒指定儲位的單。庫存頁的「已保留，還沒指定儲位」由它顯示
        Order partiallyReservedOrder = allocatedOrder(
                PARTIALLY_RESERVED_ORDER_ID,
                PARTIALLY_RESERVED_LINE_ID,
                FIRST_OWNER_ID,
                NORTH_FACILITY_ID,
                "SEED-A-0001",
                PARTIALLY_RESERVED_SKU,
                5);
        orderStore.save(partiallyReservedOrder);
        seedMovementGroup(
                uuid(501),
                411,
                partiallyReservedOrder,
                NORTH_OUTBOUND_TYPE_ID,
                NORTH_STOCK_LOCATION_ID,
                StockOperationState.RESERVED);

        // 甲貨主：一張需求跨兩批的單。80 件 = 近效期 60 + 中效期 20，因此有兩筆預留。
        // 這是「多批取用」與「一條行對多筆預留」在種子裡唯一的證據——少了它，跨批那條路徑
        // 只有測試看得到，畫面上看不到。
        Order spanningOrder = allocatedOrder(
                SPANNING_ORDER_ID,
                SPANNING_LINE_ID,
                FIRST_OWNER_ID,
                NORTH_FACILITY_ID,
                "SEED-A-0002",
                AVAILABLE_SKU,
                80);
        orderStore.save(spanningOrder);
        seedMovementGroup(
                uuid(502),
                412,
                spanningOrder,
                NORTH_OUTBOUND_TYPE_ID,
                NORTH_STOCK_LOCATION_ID,
                StockOperationState.ASSIGNED);
        // **一條行對兩條明細**——「多批取用」在種子裡唯一的證據。少了它，跨批那條路徑只有
        // 測試看得到，畫面上看不到。
        UUID spanningMove = uuid(412);
        moveLine(uuid(422), spanningMove, NEAR_EXPIRY_STOCK_QUANT_ID, 60);
        moveLine(uuid(423), spanningMove, MID_EXPIRY_EARLY_ARRIVAL_STOCK_QUANT_ID, 20);

        // 乙貨主：一張缺貨排隊中的單。SKU 代碼與甲貨主相同但指的是另一個商品（麥茶 1L）。
        //
        // 訂單維持 PENDING；CONFIRMED operation/move 是唯一的 waiting fact。這樣補 SKU-EMPTY
        // 時由 stock scheduler / availability event 喚醒同一組既有 movements。
        // 撞號展示也還在，兩個貨主都有 SKU-EMPTY。
        // 刻意指定南部倉：與甲貨主那張單的北部倉不同，R3 的分倉庫存才有資料可分。
        Order backordered = backorderedOrder(
                BACKORDERED_ORDER_ID,
                BACKORDERED_LINE_ID,
                SECOND_OWNER_ID,
                SOUTH_FACILITY_ID,
                "SEED-B-0001",
                EMPTY_SKU,
                2);
        orderStore.save(backordered);
        seedMovementGroup(
                uuid(503),
                413,
                backordered,
                SOUTH_OUTBOUND_TYPE_ID,
                SOUTH_STOCK_LOCATION_ID,
                StockOperationState.CONFIRMED);

        // 乙貨主：一張跨兩個 SKU 的缺貨單。SKU-AVAILABLE 在同一個倉有 50 件、要 5 件；
        // SKU-EMPTY 一件都沒有、要 3 件。整張因此掛帳，而那 50 件一件都不會被鎖住。
        //
        // 這是操作台上唯一一處「有貨卻不配」的證據。少了它，ship-complete 只在測試裡成立。
        Order basket = backorderedBasket(
                BASKET_ORDER_ID,
                SECOND_OWNER_ID,
                SOUTH_FACILITY_ID,
                "SEED-B-0002",
                List.of(
                        OrderLine.create(BASKET_PLENTIFUL_LINE_ID, 1, SECOND_OWNER_ID, AVAILABLE_SKU, 5, 0),
                        OrderLine.create(BASKET_SHORT_LINE_ID, 2, SECOND_OWNER_ID, EMPTY_SKU, 3, 0)));
        orderStore.save(basket);
        seedMovementGroup(
                uuid(504), 414, basket, SOUTH_OUTBOUND_TYPE_ID, SOUTH_STOCK_LOCATION_ID, StockOperationState.CONFIRMED);
        // 兩條 moves 都維持 CONFIRMED 且沒有 move lines：任一行不足時，充足行也不會先被預留。
    }

    /**
     * 已配置的單，**帶上游的下單時刻**：上游比我們早 90 分鐘收到這張單。
     *
     * <p>與下方的缺貨單刻意成對——一張有、一張沒有，操作台上就同時看得到兩種情形，而
     * 「上游沒送時顯示為空」這件事只有在畫面上真的有一列是空的時候才驗得到。
     */
    private Order allocatedOrder(
            UUID orderId,
            UUID lineId,
            UUID ownerId,
            UUID facilityId,
            String externalOrderNo,
            String skuCode,
            int quantity) {
        return order(
                orderId,
                lineId,
                ownerId,
                facilityId,
                externalOrderNo,
                skuCode,
                quantity,
                OrderStatus.ALLOCATED,
                UPSTREAM_PLACED_AT,
                PARTIALLY_RESERVED_AT,
                null);
    }

    /** 缺貨排隊中的單，**不帶上游的下單時刻**——上游沒有義務送這個值。 */
    private Order backorderedOrder(
            UUID orderId,
            UUID lineId,
            UUID ownerId,
            UUID facilityId,
            String externalOrderNo,
            String skuCode,
            int quantity) {
        return order(
                orderId,
                lineId,
                ownerId,
                facilityId,
                externalOrderNo,
                skuCode,
                quantity,
                OrderStatus.PENDING,
                null,
                null,
                null);
    }

    /** 缺貨排隊中的多行單。行由呼叫端給定——這種單存在的理由就是它那幾條行的組合。 */
    private Order backorderedBasket(
            UUID orderId, UUID ownerId, UUID facilityId, String externalOrderNo, List<OrderLine> lines) {
        return Order.rehydrate(
                orderId,
                ownerId,
                externalOrderNo,
                deliveryTerms(facilityId),
                lines,
                OrderStatus.PENDING,
                PARTIALLY_RESERVED_AT.minusSeconds(1),
                null,
                null,
                null,
                null,
                null);
    }

    private static DeliveryTerms deliveryTerms(UUID facilityId) {
        return new DeliveryTerms(
                facilityId,
                "100",
                "台北市中正區重慶南路一段 122 號",
                LocalDate.of(2026, 1, 5),
                PARTIALLY_RESERVED_AT.plusSeconds(86_400),
                50,
                DeliveryMethod.CARRIER,
                FIRST_CARRIER_ID);
    }

    /**
     * 唯一的單行訂單建構出口。三個 {@code Instant} 相鄰且都可為 null，直接讓呼叫端填很容易
     * 對調，因此對外只開放上面兩個語意化的入口。
     */
    private Order order(
            UUID orderId,
            UUID lineId,
            UUID ownerId,
            UUID facilityId,
            String externalOrderNo,
            String skuCode,
            int quantity,
            OrderStatus status,
            Instant placedAt,
            Instant allocatedAt,
            Instant backOrderedSince) {
        return Order.rehydrate(
                orderId,
                ownerId,
                externalOrderNo,
                deliveryTerms(facilityId),
                List.of(OrderLine.create(lineId, 1, ownerId, skuCode, quantity, 0)),
                status,
                PARTIALLY_RESERVED_AT.minusSeconds(1),
                placedAt,
                allocatedAt,
                backOrderedSince,
                null,
                null);
    }

    private void product(UUID ownerId, int idSuffix, String productCode, String name, TemperatureZoneType zone) {
        productStore.save(new Product(uuid(idSuffix), ownerId, productCode, name, zone, true, null, 0));
    }

    private void sku(
            UUID ownerId,
            int idSuffix,
            String skuCode,
            String productCode,
            String specName,
            int weight,
            String barcode) {
        skuStore.save(new Sku(uuid(idSuffix), ownerId, skuCode, productCode, specName, weight, barcode));
    }

    private void batch(
            UUID id,
            UUID ownerId,
            UUID locationId,
            String skuCode,
            LocalDate inDate,
            LocalDate expiryDate,
            int onHandQuantity,
            int reservedQuantity) {
        if (stockQuantStore.findById(id).isPresent()) {
            return;
        }
        stockQuantStore.save(new StockQuant(
                id, ownerId, locationId, skuCode, inDate, expiryDate, onHandQuantity, reservedQuantity, null));
    }

    private void seedMovementGroup(
            UUID stockOperationId,
            int firstMoveSuffix,
            Order order,
            UUID stockOperationTypeId,
            UUID fromLocationId,
            StockOperationState state) {
        StockOperation operation = StockOperation.confirmedStockConsumption(
                stockOperationId,
                stockOperationTypeId,
                StockOperationDirection.OUTBOUND,
                order.getOwnerId(),
                StockOperationSource.primaryOrder(order.getId().toString()),
                fromLocationId,
                CUSTOMERS_LOCATION_ID,
                MovementAssignmentPolicy.SHIP_COMPLETE,
                order.getReceivedAt(),
                order.getDeliveryTerms().dispatchBy(),
                order.getDeliveryTerms().releasePriority());
        if (state != StockOperationState.CONFIRMED) {
            operation.reserve();
        }
        if (state == StockOperationState.ASSIGNED) {
            operation.assign();
        }
        stockOperationStore.save(operation);

        AtomicInteger moveIds = new AtomicInteger(firstMoveSuffix);
        AtomicInteger lineSequence = new AtomicInteger(1);
        order.getLines().forEach(line -> {
            StockMove move = StockMove.confirmedForSourceLine(
                    uuid(moveIds.getAndIncrement()),
                    stockOperationId,
                    order.getOwnerId(),
                    line.getSkuCode(),
                    fromLocationId,
                    CUSTOMERS_LOCATION_ID,
                    line.getId().toString(),
                    lineSequence.getAndIncrement(),
                    line.getQuantity(),
                    ExpiryRequirement.of(
                            line.getMinRemainingDays(),
                            appClock.dateOf(order.getDeliveryTerms().dispatchBy())),
                    order.getReceivedAt());
            if (state != StockOperationState.CONFIRMED) {
                move.reserve();
            }
            if (state == StockOperationState.ASSIGNED) {
                move.assign(PARTIALLY_RESERVED_AT);
            }
            stockMoveStore.save(move);
        });
    }

    private void moveLine(UUID id, UUID moveId, UUID stockQuantId, int quantity) {
        stockMoveLineStore.saveAll(List.of(new StockMoveLine(id, moveId, stockQuantId, quantity)));
    }

    private static UUID uuid(int suffix) {
        return UUID.fromString("00000000-0000-0000-0000-%012d".formatted(suffix));
    }
}
