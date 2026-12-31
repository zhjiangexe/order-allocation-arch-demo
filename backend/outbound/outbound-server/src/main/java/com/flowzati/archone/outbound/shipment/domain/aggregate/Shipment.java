package com.flowzati.archone.outbound.shipment.domain.aggregate;

import com.flowzati.archone.foundation.error.DomainConflictException;
import com.flowzati.archone.outbound.shipment.domain.enums.CancelShipmentStatus;
import com.flowzati.archone.outbound.shipment.domain.enums.DeliveryMethod;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentCancellationState;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentErrorCode;
import com.flowzati.archone.outbound.shipment.domain.enums.ShipmentStatus;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipTo;
import com.flowzati.archone.outbound.shipment.domain.valueobject.ShipmentLine;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 一次由單一 Facility 對客戶執行的出庫交付。
 *
 * <p>它管理 Outbound 作業狀態，不修改 StockQuant；完成承運人交接後，由 application use case 明確發布
 * Integration Event 通知 inventory／TMS 邊界。
 */
public class Shipment {

    private final UUID id;
    private final UUID stockOperationId;
    private final UUID orderId;
    private final String externalOrderNo;
    private final DeliveryMethod deliveryMethod;
    private final UUID carrierId;
    private final ShipTo shipTo;
    private final UUID ownerId;
    private final UUID facilityId;
    private final List<ShipmentLine> lines;
    private final Instant createdAt;
    private final Instant dispatchBy;
    private final int releasePriority;
    private ShipmentStatus status;
    private UUID waveId;
    private Boolean stagingRequired;
    private Instant expeditedAt;
    private ShipmentCancellationState cancellationState;
    private UUID cancellationRequestId;
    private Instant cancellationRequestedAt;
    private String cancellationReason;
    private Instant cancelledAt;

    private Shipment(
            UUID id,
            UUID stockOperationId,
            UUID orderId,
            String externalOrderNo,
            DeliveryMethod deliveryMethod,
            UUID carrierId,
            ShipTo shipTo,
            UUID ownerId,
            UUID facilityId,
            List<ShipmentLine> lines,
            Instant createdAt,
            Instant dispatchBy,
            int releasePriority) {
        if (id == null || stockOperationId == null || orderId == null || ownerId == null || facilityId == null) {
            throw new IllegalArgumentException("Shipment requires shipment, picking, order, owner and facility IDs");
        }
        if (externalOrderNo == null || externalOrderNo.isBlank()) {
            throw new IllegalArgumentException("Shipment requires the owner's order number");
        }
        if (deliveryMethod == null || (deliveryMethod == DeliveryMethod.CARRIER) != (carrierId != null)) {
            throw new IllegalArgumentException(
                    "Shipment requires a delivery method, and a carrier only for delivery by carrier");
        }
        if (shipTo == null) {
            throw new IllegalArgumentException("Shipment requires where it ships to");
        }
        if (lines == null || lines.isEmpty()) {
            throw new IllegalArgumentException("Shipment requires movement lines");
        }
        Set<UUID> moveIds = new HashSet<>();
        if (lines.stream().anyMatch(line -> line == null || !moveIds.add(line.moveId()))) {
            throw new IllegalArgumentException("Shipment requires one non-null line per move");
        }
        if (createdAt == null || dispatchBy == null) {
            throw new IllegalArgumentException("Shipment requires creation time and dispatch deadline");
        }
        if (releasePriority < 0 || releasePriority > 100) {
            throw new IllegalArgumentException("Release priority must be between 0 and 100");
        }
        this.id = id;
        this.stockOperationId = stockOperationId;
        this.orderId = orderId;
        this.externalOrderNo = externalOrderNo;
        this.deliveryMethod = deliveryMethod;
        this.carrierId = carrierId;
        this.shipTo = shipTo;
        this.ownerId = ownerId;
        this.facilityId = facilityId;
        this.lines = List.copyOf(lines);
        this.createdAt = createdAt;
        this.dispatchBy = dispatchBy;
        this.releasePriority = releasePriority;
        this.status = ShipmentStatus.CREATED;
    }

    public static Shipment create(
            UUID id,
            UUID stockOperationId,
            UUID orderId,
            String externalOrderNo,
            DeliveryMethod deliveryMethod,
            UUID carrierId,
            ShipTo shipTo,
            UUID ownerId,
            UUID facilityId,
            List<ShipmentLine> lines,
            Instant dispatchBy,
            int releasePriority,
            Instant createdAt) {
        return new Shipment(
                id,
                stockOperationId,
                orderId,
                externalOrderNo,
                deliveryMethod,
                carrierId,
                shipTo,
                ownerId,
                facilityId,
                lines,
                createdAt,
                dispatchBy,
                releasePriority);
    }

    /** 由 persistence adapter 還原完整 aggregate，不重播 command。 */
    public static Shipment rehydrate(
            UUID id,
            UUID stockOperationId,
            UUID orderId,
            String externalOrderNo,
            DeliveryMethod deliveryMethod,
            UUID carrierId,
            ShipTo shipTo,
            UUID ownerId,
            UUID facilityId,
            List<ShipmentLine> lines,
            Instant dispatchBy,
            int releasePriority,
            Instant createdAt,
            ShipmentStatus status,
            UUID waveId,
            Boolean stagingRequired,
            Instant expeditedAt,
            ShipmentCancellationState cancellationState,
            UUID cancellationRequestId,
            Instant cancellationRequestedAt,
            String cancellationReason,
            Instant cancelledAt) {
        Shipment shipment = new Shipment(
                id,
                stockOperationId,
                orderId,
                externalOrderNo,
                deliveryMethod,
                carrierId,
                shipTo,
                ownerId,
                facilityId,
                lines,
                createdAt,
                dispatchBy,
                releasePriority);
        if (status == null) {
            throw new IllegalArgumentException("Persisted Shipment status is required");
        }
        validateCancellationState(
                status,
                cancellationState,
                cancellationRequestId,
                cancellationRequestedAt,
                cancellationReason,
                cancelledAt);
        if ((waveId == null) != (stagingRequired == null)) {
            throw new IllegalArgumentException("A released Shipment keeps the staging setting it was released with");
        }
        shipment.status = status;
        shipment.waveId = waveId;
        shipment.stagingRequired = stagingRequired;
        shipment.expeditedAt = expeditedAt;
        shipment.cancellationState = cancellationState;
        shipment.cancellationRequestId = cancellationRequestId;
        shipment.cancellationRequestedAt = cancellationRequestedAt;
        shipment.cancellationReason = cancellationReason;
        shipment.cancelledAt = cancelledAt;
        return shipment;
    }

    /**
     * 由一個波次放行到現場。
     *
     * @param stagingRequired 放行當下倉庫的集貨設定；之後修改設定不影響這張單
     * @return 是否由這次呼叫放行；重送時為 {@code false}
     */
    public boolean release(UUID waveId, boolean stagingRequired, Instant releasedAt) {
        requireTime(releasedAt, "Release time is required");
        if (waveId == null) {
            throw new IllegalArgumentException("Release requires a Wave ID");
        }
        if (hasPassedRelease()) {
            if (!waveId.equals(this.waveId)) {
                throw new IllegalStateException("Shipment was already released by another Wave");
            }
            return false;
        }
        requireStatus(ShipmentStatus.CREATED, "Only a Shipment waiting for release can be released");
        this.waveId = waveId;
        this.stagingRequired = stagingRequired;
        status = ShipmentStatus.RELEASED;
        return true;
    }

    /**
     * 收回還沒開始揀的出貨單，之後由人重新放行。曾經由哪一波放行留在波次上。
     *
     * @return 是否由這次呼叫收回；本來就不在放行狀態時為 {@code false}
     */
    public boolean unrelease() {
        if (status == ShipmentStatus.CREATED || status == ShipmentStatus.WAITING_FOR_STOCK) {
            return false;
        }
        if (status != ShipmentStatus.RELEASED) {
            throw new DomainConflictException(
                    ShipmentErrorCode.NOT_AWAITING_PICKING,
                    "Only a released Shipment that has not started picking can be unreleased, was " + status);
        }
        waveId = null;
        stagingRequired = null;
        status = ShipmentStatus.CREATED;
        return true;
    }

    /**
     * 調到佇列最前面；只影響還沒開始揀的單。
     *
     * @return 是否由這次呼叫調整；已經調過時為 {@code false}
     */
    public boolean expedite(Instant expeditedAt) {
        requireTime(expeditedAt, "Expedite time is required");
        if (status != ShipmentStatus.CREATED
                && status != ShipmentStatus.WAITING_FOR_STOCK
                && status != ShipmentStatus.RELEASED) {
            throw new DomainConflictException(
                    ShipmentErrorCode.NOT_AWAITING_PICKING,
                    "Only a Shipment that has not started picking can be expedited, was " + status);
        }
        if (this.expeditedAt != null) {
            return false;
        }
        this.expeditedAt = expeditedAt;
        return true;
    }

    /**
     * 放行後才知道貨不夠：離開波次等待補貨。還沒有揀貨工作，因此沒有現場作業要收回。
     *
     * <p>放行後馬上被收回的單也可能收到這個結果，因此待放行的單同樣改成等待。
     *
     * @return 是否由這次呼叫改成等待；其他狀態（例如已取消）不變
     */
    public boolean holdForStock() {
        if (status != ShipmentStatus.RELEASED && status != ShipmentStatus.CREATED) {
            return false;
        }
        waveId = null;
        stagingRequired = null;
        status = ShipmentStatus.WAITING_FOR_STOCK;
        return true;
    }

    /** 補到貨並重新保留後回到待放行，由人重新放行；不在等待時不變。 */
    public boolean resumeAfterStockReserved() {
        if (status != ShipmentStatus.WAITING_FOR_STOCK) {
            return false;
        }
        status = ShipmentStatus.CREATED;
        return true;
    }

    /** Command 可能重送；已越過 release checkpoint 就視為冪等成功。 */
    private boolean hasPassedRelease() {
        return switch (status) {
            case RELEASED, PICKING, PICKED, PACKING, PACKED, STAGED, HANDED_OVER_TO_CARRIER -> true;
            case CREATED, WAITING_FOR_STOCK, CANCELLING, CANCELLED -> false;
        };
    }

    public void recordPickingStarted(Instant occurredAt) {
        requireTime(occurredAt, "Picking status time is required");
        if (status == ShipmentStatus.PICKING) {
            return;
        }
        requireStatus(ShipmentStatus.RELEASED, "Only a released Shipment can start picking");
        status = ShipmentStatus.PICKING;
    }

    public void recordPickingCompleted(Instant occurredAt) {
        requireTime(occurredAt, "Picking completion time is required");
        if (status == ShipmentStatus.PICKED) {
            return;
        }
        if (status != ShipmentStatus.RELEASED && status != ShipmentStatus.PICKING) {
            throw new IllegalStateException("Only a released or picking Shipment can complete picking, was " + status);
        }
        status = ShipmentStatus.PICKED;
    }

    public void recordPackingStarted(Instant occurredAt) {
        requireTime(occurredAt, "Packing start time is required");
        if (status == ShipmentStatus.PACKING) {
            return;
        }
        requireStatus(ShipmentStatus.PICKED, "Only a picked Shipment can start packing");
        status = ShipmentStatus.PACKING;
    }

    public void recordPackingCompleted(Instant occurredAt) {
        requireTime(occurredAt, "Packing completion time is required");
        if (status == ShipmentStatus.PACKED) {
            return;
        }
        requireStatus(ShipmentStatus.PACKING, "Only a Shipment being packed can complete packing");
        status = ShipmentStatus.PACKED;
    }

    /** @return 是否由這次呼叫改成已集貨；已經集貨或交給物流商時為 {@code false} */
    public boolean stage(Instant stagedAt) {
        requireTime(stagedAt, "Stage time is required");
        if (status == ShipmentStatus.STAGED || status == ShipmentStatus.HANDED_OVER_TO_CARRIER) {
            return false;
        }
        requireStatus(ShipmentStatus.PACKED, "Only a packed shipment can be staged");
        status = ShipmentStatus.STAGED;
        return true;
    }

    public boolean handOverToCarrier(Instant handedOverAt) {
        requireTime(handedOverAt, "Handover time is required");
        if (status == ShipmentStatus.HANDED_OVER_TO_CARRIER) {
            return false;
        }
        requireStatus(ShipmentStatus.STAGED, "Only a staged shipment can be handed over");
        status = ShipmentStatus.HANDED_OVER_TO_CARRIER;
        return true;
    }

    public CancelShipmentStatus cancel(UUID requestId, Instant requestedAt, String reason, Instant handledAt) {
        if (requestId == null) {
            throw new IllegalArgumentException("Cancellation request ID is required");
        }
        requireTime(requestedAt, "Cancellation request time is required");
        requireTime(handledAt, "Cancellation handling time is required");
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Cancellation reason is required");
        }
        if (reason.length() > 512) {
            throw new IllegalArgumentException("Cancellation reason must not exceed 512 characters");
        }
        if (cancellationState != null) {
            if (!requestId.equals(cancellationRequestId)
                    || !requestedAt.equals(cancellationRequestedAt)
                    || !reason.equals(cancellationReason)) {
                throw new DomainConflictException(
                        ShipmentErrorCode.CANCELLATION_REQUEST_CONFLICT,
                        "Shipment already has a different immutable cancellation request: " + id);
            }
            return cancellationState == ShipmentCancellationState.REJECTED
                    ? CancelShipmentStatus.REJECTED
                    : CancelShipmentStatus.ALREADY_ACCEPTED;
        }
        cancellationRequestId = requestId;
        cancellationRequestedAt = requestedAt;
        cancellationReason = reason;
        if (status == ShipmentStatus.HANDED_OVER_TO_CARRIER) {
            cancellationState = ShipmentCancellationState.REJECTED;
            return CancelShipmentStatus.REJECTED;
        }
        if (status != ShipmentStatus.CREATED
                && status != ShipmentStatus.WAITING_FOR_STOCK
                && status != ShipmentStatus.RELEASED) {
            status = ShipmentStatus.CANCELLING;
            cancellationState = ShipmentCancellationState.REQUESTED;
            return CancelShipmentStatus.ACCEPTED;
        }

        status = ShipmentStatus.CANCELLED;
        cancellationState = ShipmentCancellationState.COMPLETED;
        cancelledAt = handledAt;
        return CancelShipmentStatus.ACCEPTED;
    }

    /** Outbound 已完成停止作業與必要的實體 recovery；保留原 PickTask 作業歷史。 */
    public boolean completeCancellation(Instant completedAt) {
        requireTime(completedAt, "Cancellation completion time is required");
        if (cancellationState == ShipmentCancellationState.COMPLETED) {
            return false;
        }
        if (status != ShipmentStatus.CANCELLING || cancellationState != ShipmentCancellationState.REQUESTED) {
            throw new IllegalStateException("Only a cancelling Shipment can complete cancellation");
        }
        status = ShipmentStatus.CANCELLED;
        cancellationState = ShipmentCancellationState.COMPLETED;
        cancelledAt = completedAt;
        return true;
    }

    private void requireStatus(ShipmentStatus expected, String message) {
        if (status != expected) {
            throw new IllegalStateException(message + ", was " + status);
        }
    }

    private static void requireTime(Instant time, String message) {
        if (time == null) {
            throw new IllegalArgumentException(message);
        }
    }

    public UUID id() {
        return id;
    }

    public UUID stockOperationId() {
        return stockOperationId;
    }

    public UUID orderId() {
        return orderId;
    }

    /** 貨主給這張訂單的單號；建立出貨單時記下，之後不變。 */
    public String externalOrderNo() {
        return externalOrderNo;
    }

    public DeliveryMethod deliveryMethod() {
        return deliveryMethod;
    }

    /** 交給物流商時是哪一家；其他方式為 {@code null}。 */
    public UUID carrierId() {
        return carrierId;
    }

    public ShipTo shipTo() {
        return shipTo;
    }

    /** 揀完了、還沒有人開始包裝。 */
    public boolean isAwaitingPacking() {
        return status == ShipmentStatus.PICKED;
    }

    public UUID ownerId() {
        return ownerId;
    }

    public UUID facilityId() {
        return facilityId;
    }

    public List<ShipmentLine> lines() {
        return lines;
    }

    /** 已申請取消或已取消：現場不能再揀、再包。 */
    public boolean isStoppedByCancellation() {
        return status == ShipmentStatus.CANCELLING || status == ShipmentStatus.CANCELLED;
    }

    /** 數量已保留、還沒放行，也沒有被取消。 */
    public boolean isReleasable() {
        return status == ShipmentStatus.CREATED;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant dispatchBy() {
        return dispatchBy;
    }

    public int releasePriority() {
        return releasePriority;
    }

    /** 目前由哪一個波次放行；待放行、等待補貨或收回後是 {@code null}。 */
    public UUID waveId() {
        return waveId;
    }

    /** 放行當下倉庫的集貨設定；沒有 {@link #waveId()} 時是 {@code null}。 */
    public Boolean stagingRequired() {
        return stagingRequired;
    }

    /** 調到最前面的時間；沒有調過是 {@code null}。 */
    public Instant expeditedAt() {
        return expeditedAt;
    }

    public ShipmentStatus status() {
        return status;
    }

    public UUID cancellationRequestId() {
        return cancellationRequestId;
    }

    public java.util.Optional<ShipmentCancellationState> cancellationStateValue() {
        return java.util.Optional.ofNullable(cancellationState);
    }

    public Instant cancellationRequestedAt() {
        return cancellationRequestedAt;
    }

    public String cancellationReason() {
        return cancellationReason;
    }

    public Instant cancelledAt() {
        return cancelledAt;
    }

    private static void validateCancellationState(
            ShipmentStatus shipmentStatus,
            ShipmentCancellationState cancellationState,
            UUID requestId,
            Instant requestedAt,
            String reason,
            Instant cancelledAt) {
        boolean hasRequest = requestId != null && requestedAt != null && reason != null && !reason.isBlank();
        if (cancellationState == null) {
            if (hasRequest || requestId != null || requestedAt != null || reason != null || cancelledAt != null) {
                throw new IllegalArgumentException("Shipment without cancellation state cannot contain metadata");
            }
            return;
        }
        if (!hasRequest) {
            throw new IllegalArgumentException("Shipment cancellation state requires complete request metadata");
        }
        switch (cancellationState) {
            case REQUESTED -> {
                if (shipmentStatus != ShipmentStatus.CANCELLING || cancelledAt != null) {
                    throw new IllegalArgumentException("Requested cancellation requires a cancelling Shipment");
                }
            }
            case COMPLETED -> {
                if (shipmentStatus != ShipmentStatus.CANCELLED || cancelledAt == null) {
                    throw new IllegalArgumentException("Completed cancellation requires a cancelled Shipment and time");
                }
            }
            case REJECTED -> {
                if (shipmentStatus != ShipmentStatus.HANDED_OVER_TO_CARRIER || cancelledAt != null) {
                    throw new IllegalArgumentException("Rejected cancellation requires a handed-over Shipment");
                }
            }
        }
    }
}
