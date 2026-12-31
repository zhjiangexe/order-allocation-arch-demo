package com.flowzati.archone.outbound.loading.domain.aggregate;

import com.flowzati.archone.outbound.loading.domain.enums.OutboundLoadRecordType;
import com.flowzati.archone.outbound.loading.domain.valueobject.OutboundLoadDetails;
import com.flowzati.archone.outbound.loading.domain.valueobject.OutboundLoadRecord;
import com.flowzati.archone.outbound.shipment.domain.enums.DeliveryMethod;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** 一班車：由誰載、停在哪個門口、預計幾點離開，以及載走哪些出貨單。 */
public class OutboundLoad {

    private final UUID id;
    private final UUID facilityId;
    private final DeliveryMethod deliveryMethod;
    private final UUID carrierId;
    private final Instant openedAt;
    private final UUID openedBy;
    private final Set<UUID> shipmentIds;
    private OutboundLoadDetails details;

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
        this.details = details;
        return true;
    }

    /** @return 是否由這次呼叫加入；已經在這班車上時為 {@code false} */
    public boolean addShipment(UUID shipmentId) {
        return shipmentIds.add(Objects.requireNonNull(shipmentId, "Shipment is required"));
    }

    /** @return 是否由這次呼叫移出；本來就不在這班車上時為 {@code false} */
    public boolean removeShipment(UUID shipmentId) {
        return shipmentIds.remove(shipmentId);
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
}
