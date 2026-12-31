package com.flowzati.archone.outbound.loading.domain.aggregate;

import com.flowzati.archone.foundation.error.DomainConflictException;
import com.flowzati.archone.foundation.error.DomainRuleViolationException;
import com.flowzati.archone.outbound.loading.domain.enums.OutboundLoadErrorCode;
import com.flowzati.archone.outbound.loading.domain.enums.OutboundLoadRecordType;
import com.flowzati.archone.outbound.loading.domain.enums.OutboundLoadStatus;
import com.flowzati.archone.outbound.loading.domain.valueobject.OutboundLoadDetails;
import com.flowzati.archone.outbound.loading.domain.valueobject.OutboundLoadRecord;
import com.flowzati.archone.outbound.shipment.domain.enums.DeliveryMethod;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * 一班車：由誰載、停在哪個門口、預計幾點離開、載走哪些出貨單，以及最後交給誰。
 *
 * <p>停止加箱之後只能移出有問題的單，不能再加單、換門口或上車；交接或取消之後不能再改。
 */
public class OutboundLoad {

    private static final int MAX_RECEIVER_NAME_LENGTH = 64;

    private final UUID id;
    private final UUID facilityId;
    private final DeliveryMethod deliveryMethod;
    private final UUID carrierId;
    private final Instant openedAt;
    private final UUID openedBy;
    private final Set<UUID> shipmentIds;
    private OutboundLoadDetails details;
    private OutboundLoadStatus status;
    private Instant loadingClosedAt;
    private Instant handedOverAt;
    private String receiverName;

    /**
     * @param carrierId 哪一家物流商；自己的車與貨主自取為 {@code null}
     * @param openedBy 開這班車的人；沒有登入功能的部署為 {@code null}
     */
    public OutboundLoad(
            UUID id,
            UUID facilityId,
            DeliveryMethod deliveryMethod,
            UUID carrierId,
            OutboundLoadDetails details,
            Collection<UUID> shipmentIds,
            Instant openedAt,
            UUID openedBy) {
        if (id == null || facilityId == null || deliveryMethod == null || details == null || openedAt == null) {
            throw new IllegalArgumentException("Outbound load requires IDs, a delivery method, details and a time");
        }
        if ((deliveryMethod == DeliveryMethod.CARRIER) != (carrierId != null)) {
            throw new IllegalArgumentException("Only a carrier's load names a carrier");
        }
        this.id = id;
        this.facilityId = facilityId;
        this.deliveryMethod = deliveryMethod;
        this.carrierId = carrierId;
        this.details = details;
        this.shipmentIds = new LinkedHashSet<>(shipmentIds);
        this.openedAt = openedAt;
        this.openedBy = openedBy;
        status = OutboundLoadStatus.OPEN;
    }

    public static OutboundLoad rehydrate(
            UUID id,
            UUID facilityId,
            DeliveryMethod deliveryMethod,
            UUID carrierId,
            OutboundLoadDetails details,
            Collection<UUID> shipmentIds,
            Instant openedAt,
            UUID openedBy,
            OutboundLoadStatus status,
            Instant loadingClosedAt,
            Instant handedOverAt,
            String receiverName) {
        OutboundLoad load =
                new OutboundLoad(id, facilityId, deliveryMethod, carrierId, details, shipmentIds, openedAt, openedBy);
        load.status = Objects.requireNonNull(status, "Persisted load status is required");
        load.loadingClosedAt = loadingClosedAt;
        load.handedOverAt = handedOverAt;
        load.receiverName = receiverName;
        return load;
    }

    /** 這班車載不載這種單：怎麼送要相同，交給物流商時還要是同一家。 */
    public boolean carries(DeliveryMethod deliveryMethod, UUID carrierId) {
        return this.deliveryMethod == deliveryMethod && Objects.equals(this.carrierId, carrierId);
    }

    /** @return 是否真的改了；送來的內容與現在相同時為 {@code false} */
    public boolean change(OutboundLoadDetails details) {
        if (details == null) {
            throw new IllegalArgumentException("Outbound load details are required");
        }
        if (this.details.equals(details)) {
            return false;
        }
        requireOpen();
        this.details = details;
        return true;
    }

    /** @return 是否由這次呼叫加入；已經在這班車上時為 {@code false} */
    public boolean addShipment(UUID shipmentId) {
        if (shipmentIds.contains(Objects.requireNonNull(shipmentId, "Shipment is required"))) {
            return false;
        }
        requireOpen();
        return shipmentIds.add(shipmentId);
    }

    /** @return 是否由這次呼叫移出；本來就不在這班車上時為 {@code false} */
    public boolean removeShipment(UUID shipmentId) {
        requireNotFinished();
        return shipmentIds.remove(shipmentId);
    }

    /** 加單、換門口與上車只能在停止加箱之前做。 */
    public void requireOpen() {
        requireNotFinished();
        if (status == OutboundLoadStatus.LOADING_CLOSED) {
            throw new DomainConflictException(OutboundLoadErrorCode.LOADING_CLOSED, "Loading is already closed: " + id);
        }
    }

    /**
     * 停止加箱，之後才能列印交接清單。
     *
     * @return 是否由這次呼叫停止；已經停止或交接時為 {@code false}
     */
    public boolean closeLoading(Instant closedAt) {
        if (status == OutboundLoadStatus.LOADING_CLOSED || status == OutboundLoadStatus.HANDED_OVER) {
            return false;
        }
        requireOpen();
        loadingClosedAt = Objects.requireNonNull(closedAt, "Closing time is required");
        status = OutboundLoadStatus.LOADING_CLOSED;
        return true;
    }

    /**
     * 確認交接。
     *
     * @param receiverName 簽收的司機或取貨人；物流商的車可以不填
     * @return 是否由這次呼叫交接；已經交接時為 {@code false}，原本的簽收人不變
     */
    public boolean handOver(String receiverName, Instant handedOverAt) {
        if (status == OutboundLoadStatus.HANDED_OVER) {
            return false;
        }
        requireNotFinished();
        if (status != OutboundLoadStatus.LOADING_CLOSED) {
            throw new DomainConflictException(
                    OutboundLoadErrorCode.LOADING_NOT_CLOSED, "Loading must be closed before handover: " + id);
        }
        String receiver = receiverName == null || receiverName.isBlank() ? null : receiverName.strip();
        if (receiver == null && deliveryMethod != DeliveryMethod.CARRIER) {
            throw new DomainRuleViolationException(
                    OutboundLoadErrorCode.RECEIVER_REQUIRED, "Name the driver or the person picking up: " + id);
        }
        if (receiver != null && receiver.length() > MAX_RECEIVER_NAME_LENGTH) {
            throw new IllegalArgumentException(
                    "Receiver name must not exceed " + MAX_RECEIVER_NAME_LENGTH + " characters");
        }
        this.receiverName = receiver;
        this.handedOverAt = Objects.requireNonNull(handedOverAt, "Handover time is required");
        status = OutboundLoadStatus.HANDED_OVER;
        return true;
    }

    /**
     * 取消沒有用到的班車；上面的出貨單要先移出。
     *
     * @return 是否由這次呼叫取消；已經取消時為 {@code false}
     */
    public boolean cancel() {
        if (status == OutboundLoadStatus.CANCELLED) {
            return false;
        }
        requireNotFinished();
        if (!shipmentIds.isEmpty()) {
            throw new IllegalStateException("Shipments must leave the load before it is cancelled: " + id);
        }
        status = OutboundLoadStatus.CANCELLED;
        return true;
    }

    private void requireNotFinished() {
        if (status == OutboundLoadStatus.HANDED_OVER || status == OutboundLoadStatus.CANCELLED) {
            throw new DomainConflictException(
                    OutboundLoadErrorCode.FINISHED, "Outbound load is already " + status + ": " + id);
        }
    }

    public OutboundLoadRecord openedRecord() {
        return new OutboundLoadRecord(id, OutboundLoadRecordType.OPENED, null, details, null, null, openedAt, openedBy);
    }

    /** 改了門口或時間之後的紀錄，帶著改之前的內容。 */
    public OutboundLoadRecord changedRecord(OutboundLoadDetails before, String reason, Instant at, UUID userId) {
        return new OutboundLoadRecord(
                id, OutboundLoadRecordType.CHANGED, before, details, null, stripped(reason), at, userId);
    }

    public OutboundLoadRecord shipmentAddedRecord(UUID shipmentId, Instant at, UUID userId) {
        return new OutboundLoadRecord(
                id, OutboundLoadRecordType.SHIPMENT_ADDED, null, details, shipmentId, null, at, userId);
    }

    public OutboundLoadRecord shipmentRemovedRecord(UUID shipmentId, String reason, Instant at, UUID userId) {
        return new OutboundLoadRecord(
                id, OutboundLoadRecordType.SHIPMENT_REMOVED, null, details, shipmentId, stripped(reason), at, userId);
    }

    /** 停止加箱與交接的紀錄。 */
    public OutboundLoadRecord progressRecord(OutboundLoadRecordType type, Instant at, UUID userId) {
        return new OutboundLoadRecord(id, type, null, details, null, null, at, userId);
    }

    public OutboundLoadRecord cancelledRecord(String reason, Instant at, UUID userId) {
        return new OutboundLoadRecord(
                id, OutboundLoadRecordType.CANCELLED, null, details, null, stripped(reason), at, userId);
    }

    private static String stripped(String reason) {
        return reason == null ? null : reason.strip();
    }

    public UUID id() {
        return id;
    }

    public UUID facilityId() {
        return facilityId;
    }

    public DeliveryMethod deliveryMethod() {
        return deliveryMethod;
    }

    /** 自己的車與貨主自取為 {@code null}。 */
    public UUID carrierId() {
        return carrierId;
    }

    public OutboundLoadDetails details() {
        return details;
    }

    public Set<UUID> shipmentIds() {
        return Set.copyOf(shipmentIds);
    }

    public Instant openedAt() {
        return openedAt;
    }

    /** 沒有登入功能的部署為 {@code null}。 */
    public UUID openedBy() {
        return openedBy;
    }

    public OutboundLoadStatus status() {
        return status;
    }

    /** 還沒停止加箱為 {@code null}。 */
    public Instant loadingClosedAt() {
        return loadingClosedAt;
    }

    /** 還沒交接為 {@code null}。 */
    public Instant handedOverAt() {
        return handedOverAt;
    }

    /** 簽收的司機或取貨人；還沒交接，或物流商的車沒有填，為 {@code null}。 */
    public String receiverName() {
        return receiverName;
    }
}
