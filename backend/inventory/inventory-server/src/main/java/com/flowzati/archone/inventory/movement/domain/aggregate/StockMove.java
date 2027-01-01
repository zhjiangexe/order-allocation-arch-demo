package com.flowzati.archone.inventory.movement.domain.aggregate;

import com.flowzati.archone.inventory.movement.domain.enums.MoveState;
import com.flowzati.archone.inventory.movement.domain.valueobject.ExpiryRequirement;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * 一個 SKU 的一段移動。**庫存數量的真相。**
 *
 * <p>兩端都必須有。少了目的地，這一列就退回舊 {@code StockReservation} 的處境——記了鎖住
 * 多少，沒記要去哪，而那正是出貨時要補、補了就得重新詮釋既有資料的那一半。
 *
 * <p>Inbound and stock-consuming outbound movements both begin in {@link com.flowzati.archone.inventory.movement.domain.enums.MoveState#CONFIRMED}. An
 * outbound move stays there while it waits for stock, then the assignment transaction adds move lines
 * and changes the existing move to {@link com.flowzati.archone.inventory.movement.domain.enums.MoveState#ASSIGNED}.
 *
 * <p>來源文件的行只留下 source-neutral {@code sourceLineId + lineSequence} trace；Inventory core
 * 不知道 order line。Inbound move 沒有 source line，但收貨與出貨的 moves 都屬於一張 operation，讓群組狀態與
 * move-line coverage 能由資料庫完整約束。更正庫存與放回到別的儲位的 move 沒有 operation，改記那次動作的編號。
 */
public class StockMove {

    private final UUID id;
    /** 更正庫存或放回到別的儲位的搬運為 {@code null}。 */
    private final UUID stockOperationId;
    /** 那次更正或放回的編號；與 {@code stockOperationId} 恰好有一個。 */
    private final UUID referenceId;

    private final UUID ownerId;
    private final String skuCode;
    private final UUID fromLocationId;
    private final UUID toLocationId;
    private final String sourceLineId;
    private final Integer lineSequence;
    private final int demandQuantity;
    /** 出貨要求的貨要多新鮮；沒有效期的商品與不是出貨的搬運為 {@code null}。 */
    private final ExpiryRequirement expiryRequirement;

    private MoveState state;
    /** 這一段什麼時候被建立。「還在等貨」的價值有一半在這裡——看得出它躺了多久。 */
    private final Instant createdAt;
    /** 什麼時候配到貨。還在等時為空。與 {@code createdAt} 回答不同的問題。 */
    private Instant assignedAt;

    private final Long version;

    public StockMove(
            UUID id,
            UUID stockOperationId,
            UUID referenceId,
            UUID ownerId,
            String skuCode,
            UUID fromLocationId,
            UUID toLocationId,
            String sourceLineId,
            Integer lineSequence,
            int demandQuantity,
            ExpiryRequirement expiryRequirement,
            MoveState state,
            Instant createdAt,
            Instant assignedAt,
            Long version) {
        if ((sourceLineId == null) != (lineSequence == null)) {
            throw new IllegalArgumentException("Source line and line sequence must appear together");
        }
        if (sourceLineId != null && (sourceLineId.isBlank() || lineSequence <= 0)) {
            throw new IllegalArgumentException("Source line must be non-blank and line sequence must be positive");
        }
        validateOrigin(stockOperationId, referenceId, state);
        validateCore(id, ownerId, skuCode, fromLocationId, toLocationId, demandQuantity, state, createdAt, assignedAt);
        this.id = id;
        this.stockOperationId = stockOperationId;
        this.referenceId = referenceId;
        this.ownerId = ownerId;
        this.skuCode = skuCode;
        this.fromLocationId = fromLocationId;
        this.toLocationId = toLocationId;
        this.sourceLineId = sourceLineId;
        this.lineSequence = lineSequence;
        this.demandQuantity = demandQuantity;
        this.expiryRequirement = expiryRequirement;
        this.state = state;
        this.createdAt = createdAt;
        this.assignedAt = assignedAt;
        this.version = version;
    }

    private static void validateOrigin(UUID stockOperationId, UUID referenceId, MoveState state) {
        if ((stockOperationId == null) == (referenceId == null)) {
            throw new IllegalArgumentException("A movement requires either a stock operation ID or a reference ID");
        }
        if (referenceId != null && state != MoveState.DONE) {
            throw new IllegalArgumentException("A movement without a stock operation must already be done");
        }
    }

    private static void validateCore(
            UUID id,
            UUID ownerId,
            String skuCode,
            UUID fromLocationId,
            UUID toLocationId,
            int demandQuantity,
            MoveState state,
            Instant createdAt,
            Instant assignedAt) {
        if (id == null || ownerId == null) {
            throw new IllegalArgumentException("Move ID and owner ID are required");
        }
        if (skuCode == null || skuCode.isBlank()) {
            throw new IllegalArgumentException("SKU code is required");
        }
        if (fromLocationId == null || toLocationId == null) {
            throw new IllegalArgumentException("A movement must say where the goods move between");
        }
        if (demandQuantity <= 0 || state == null || createdAt == null) {
            throw new IllegalArgumentException("Movement quantity, state and created time are required");
        }
        if ((state == MoveState.CONFIRMED || state == MoveState.RESERVED) && assignedAt != null) {
            throw new IllegalArgumentException("A movement without locations cannot have an assigned time");
        }
        if ((state == MoveState.ASSIGNED || state == MoveState.DONE) && assignedAt == null) {
            throw new IllegalArgumentException("An assigned movement must say when it was assigned");
        }
    }

    /**
     * 收單時建立的那一段：需求已確認、庫存還沒保留。
     *
     * <p><b>形容詞，不是動詞。</b>{@code confirm(...)} 會暗示一步轉換，而這裡沒有起點——Odoo 的
     * {@code _action_confirm()} 做的是 {@code draft → confirmed}，本系統沒有草稿階段（理由見
     * {@link MoveState}）。動詞會招來兩個找不到的東西：那一步轉換，以及 {@code confirmed} 與
     * {@code waiting} 的分岔。
     *
     * <p>名字直接取自 {@link MoveState#CONFIRMED}，不另創說法。<b>建立的意圖由
     * {@code InboundReceiptRegistrationService} 那一層說</b>——它才是解析作業類型、組單據、決定起訖的地方；這裡
     * 只回答「這個實例從哪個狀態開始」。
     */
    public static StockMove confirmed(
            UUID id,
            UUID stockOperationId,
            UUID ownerId,
            String skuCode,
            UUID fromLocationId,
            UUID toLocationId,
            int demandQuantity,
            Instant createdAt) {
        return new StockMove(
                id,
                stockOperationId,
                null,
                ownerId,
                skuCode,
                fromLocationId,
                toLocationId,
                null,
                null,
                demandQuantity,
                null,
                MoveState.CONFIRMED,
                createdAt,
                null,
                null);
    }

    public static StockMove confirmedForSourceLine(
            UUID id,
            UUID stockOperationId,
            UUID ownerId,
            String skuCode,
            UUID fromLocationId,
            UUID toLocationId,
            String sourceLineId,
            int lineSequence,
            int demandQuantity,
            ExpiryRequirement expiryRequirement,
            Instant createdAt) {
        return new StockMove(
                id,
                stockOperationId,
                null,
                ownerId,
                skuCode,
                fromLocationId,
                toLocationId,
                sourceLineId,
                lineSequence,
                demandQuantity,
                expiryRequirement,
                MoveState.CONFIRMED,
                createdAt,
                null,
                null);
    }

    /** 更正庫存或放回到別的儲位：貨已經在那裡，只是把紀錄補上，因此建立時就已完成。 */
    public static StockMove completedWithoutOperation(
            UUID id,
            UUID referenceId,
            UUID ownerId,
            String skuCode,
            UUID fromLocationId,
            UUID toLocationId,
            int quantity,
            Instant completedAt) {
        return new StockMove(
                id,
                null,
                referenceId,
                ownerId,
                skuCode,
                fromLocationId,
                toLocationId,
                null,
                null,
                quantity,
                null,
                MoveState.DONE,
                completedAt,
                completedAt,
                null);
    }

    /** 數量答應了；冪等，已經保留時回 {@code false}。 */
    public boolean reserve() {
        if (state == MoveState.RESERVED) {
            return false;
        }
        if (state != MoveState.CONFIRMED) {
            throw new IllegalStateException("Only a confirmed movement can be reserved, was " + state);
        }
        state = MoveState.RESERVED;
        return true;
    }

    /**
     * 決定從哪幾批拿了。是否必須先保留，由所屬的 {@link StockOperation#assign()} 依方向判斷。
     *
     * <p>冪等：已經是 {@code ASSIGNED} 時回 {@code false}，讓呼叫端知道這一次沒有改變任何事。
     */
    public boolean assign(Instant assignedAt) {
        if (state == MoveState.ASSIGNED) {
            return false;
        }
        if (state != MoveState.CONFIRMED && state != MoveState.RESERVED) {
            throw new IllegalStateException("Only a confirmed or reserved movement can be assigned, was " + state);
        }
        if (assignedAt == null) {
            throw new IllegalArgumentException("Assigned time is required");
        }
        state = MoveState.ASSIGNED;
        this.assignedAt = assignedAt;
        return true;
    }

    /** 出貨單收回：拿掉儲位，數量仍然保留；move line 由呼叫端刪除。 */
    public boolean unassign() {
        if (state == MoveState.RESERVED) {
            return false;
        }
        if (state != MoveState.ASSIGNED) {
            throw new IllegalStateException("Only an assigned movement can be unassigned, was " + state);
        }
        state = MoveState.RESERVED;
        assignedAt = null;
        return true;
    }

    /** 放掉已保留或已指定的庫存，回到等待；move line 由呼叫端刪除。 */
    public boolean unreserve() {
        if (state == MoveState.CONFIRMED) {
            return false;
        }
        if (state != MoveState.RESERVED && state != MoveState.ASSIGNED) {
            throw new IllegalStateException("Only a reserved or assigned movement can be unreserved, was " + state);
        }
        state = MoveState.CONFIRMED;
        assignedAt = null;
        return true;
    }

    /** Replay equality ignores generated identity, lifecycle state, timestamps and optimistic version. */
    public boolean hasSameRegistrationContent(StockMove candidate) {
        return candidate != null
                && Objects.equals(stockOperationId, candidate.stockOperationId)
                && ownerId.equals(candidate.ownerId)
                && skuCode.equals(candidate.skuCode)
                && fromLocationId.equals(candidate.fromLocationId)
                && toLocationId.equals(candidate.toLocationId)
                && Objects.equals(sourceLineId, candidate.sourceLineId)
                && Objects.equals(lineSequence, candidate.lineSequence)
                && demandQuantity == candidate.demandQuantity
                && Objects.equals(expiryRequirement, candidate.expiryRequirement);
    }

    /**
     * 貨真的動了。
     *
     * <p>只從已鎖定進入：完成的前提是貨已經在手上。收貨也一樣——它的鎖定那一步不預留任何東西，
     * 但仍然要走過（Odoo 的 {@code _should_bypass_reservation} 分支就是那個形狀）。
     *
     * <p>冪等：已完成時回 {@code false}。取消過的則拋錯——那不是重送，是有人想完成一段已經
     * 宣告不做的搬運。
     */
    public boolean complete(Instant completedAt) {
        if (state == MoveState.DONE) {
            return false;
        }
        if (state != MoveState.ASSIGNED) {
            throw new IllegalStateException("Only an assigned movement can be completed, was " + state);
        }
        if (completedAt == null) {
            throw new IllegalArgumentException("Completed time is required");
        }
        state = MoveState.DONE;
        return true;
    }

    /**
     * 這一段不做了。
     *
     * <p>冪等，理由與 {@code Order.cancel} 相同：取消可能被重送，而第二次不該報錯。
     */
    public boolean canCancel() {
        return state == MoveState.CONFIRMED || state == MoveState.RESERVED || state == MoveState.ASSIGNED;
    }

    public boolean cancel() {
        if (state == MoveState.CANCELLED) {
            return false;
        }
        if (state == MoveState.DONE) {
            throw new IllegalStateException("A completed movement cannot be cancelled");
        }
        state = MoveState.CANCELLED;
        // 取消時清掉配到的時刻：那一段沒有配到任何東西了，明細也一併刪除。留著它會讓
        // 「這一段曾經配到過」與「它現在鎖著貨」在讀取端分不開。
        assignedAt = null;
        return true;
    }

    public boolean isCancelled() {
        return state == MoveState.CANCELLED;
    }

    public UUID getId() {
        return id;
    }

    public UUID getStockOperationId() {
        return stockOperationId;
    }

    public UUID getReferenceId() {
        return referenceId;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public String getSkuCode() {
        return skuCode;
    }

    public UUID getFromLocationId() {
        return fromLocationId;
    }

    public UUID getToLocationId() {
        return toLocationId;
    }

    public String getSourceLineId() {
        return sourceLineId;
    }

    public Integer getLineSequence() {
        return lineSequence;
    }

    public ExpiryRequirement getExpiryRequirement() {
        return expiryRequirement;
    }

    /** 今天可以拿的最早效期；沒有另外要求時，只要還沒過期。 */
    public LocalDate earliestAcceptableExpiry(LocalDate today) {
        return expiryRequirement == null ? today : expiryRequirement.earliestAcceptableOn(today);
    }

    public int getDemandQuantity() {
        return demandQuantity;
    }

    public MoveState getState() {
        return state;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getAssignedAt() {
        return assignedAt;
    }

    public Long getVersion() {
        return version;
    }
}
