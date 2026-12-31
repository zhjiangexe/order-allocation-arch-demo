package com.flowzati.archone.outbound.packing.domain.aggregate;

import com.flowzati.archone.foundation.error.DomainConflictException;
import com.flowzati.archone.foundation.error.DomainRuleViolationException;
import com.flowzati.archone.outbound.packing.domain.enums.CartonRecordType;
import com.flowzati.archone.outbound.packing.domain.enums.CartonStatus;
import com.flowzati.archone.outbound.packing.domain.enums.PackingErrorCode;
import com.flowzati.archone.outbound.packing.domain.valueobject.CartonLine;
import com.flowzati.archone.outbound.packing.domain.valueobject.CartonRecord;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * 一個箱子：裝了什麼、物流單號、重量，以及集貨後放在哪個門口。
 *
 * <p>內容建立後不能改，裝錯就移除再建一箱；移除與取消只改狀態，資料留著。
 */
public class Carton {

    private static final int MAX_TRACKING_NO_LENGTH = 64;

    private final UUID id;
    private final UUID shipmentId;
    private final String cartonNo;
    private final UUID carrierId;
    private final List<CartonLine> lines;
    private final UUID packRequestId;
    private final Instant packedAt;
    private final UUID packedBy;
    private CartonStatus status;
    private String trackingNo;
    private Integer weightGrams;
    private UUID dockDoorId;

    private Carton(
            UUID id,
            UUID shipmentId,
            String cartonNo,
            UUID carrierId,
            List<CartonLine> lines,
            UUID packRequestId,
            Instant packedAt,
            UUID packedBy) {
        if (id == null || shipmentId == null || packRequestId == null || packedAt == null) {
            throw new IllegalArgumentException("Carton requires IDs, a pack request and a packing time");
        }
        if (cartonNo == null || cartonNo.isBlank()) {
            throw new IllegalArgumentException("Carton number is required");
        }
        if (lines == null || lines.isEmpty()) {
            throw new IllegalArgumentException("Carton requires contents");
        }
        Set<String> skuCodes = new HashSet<>();
        for (CartonLine line : lines) {
            if (!skuCodes.add(line.skuCode())) {
                throw new IllegalArgumentException("Carton lists the same SKU twice: " + line.skuCode());
            }
        }
        this.id = id;
        this.shipmentId = shipmentId;
        this.cartonNo = cartonNo;
        this.carrierId = carrierId;
        this.lines = List.copyOf(lines);
        this.packRequestId = packRequestId;
        this.packedAt = packedAt;
        this.packedBy = packedBy;
        status = CartonStatus.PACKED;
    }

    /**
     * @param carrierId 出貨單的物流商；自己的車與貨主自取為 {@code null}
     * @param packedBy 裝箱的人；系統或沒有登入功能的部署為 {@code null}
     */
    public static Carton pack(
            UUID id,
            UUID shipmentId,
            String cartonNo,
            UUID carrierId,
            List<CartonLine> lines,
            String trackingNo,
            Integer weightGrams,
            UUID packRequestId,
            UUID packedBy,
            Instant packedAt) {
        Carton carton = new Carton(id, shipmentId, cartonNo, carrierId, lines, packRequestId, packedAt, packedBy);
        carton.trackingNo = carton.normalizedTrackingNo(trackingNo);
        carton.weightGrams = validWeight(weightGrams);
        return carton;
    }

    public static Carton rehydrate(
            UUID id,
            UUID shipmentId,
            String cartonNo,
            UUID carrierId,
            List<CartonLine> lines,
            String trackingNo,
            Integer weightGrams,
            UUID dockDoorId,
            CartonStatus status,
            UUID packRequestId,
            UUID packedBy,
            Instant packedAt) {
        Carton carton = new Carton(id, shipmentId, cartonNo, carrierId, lines, packRequestId, packedAt, packedBy);
        if (status == null) {
            throw new IllegalArgumentException("Persisted Carton status is required");
        }
        carton.status = status;
        carton.trackingNo = trackingNo;
        carton.weightGrams = weightGrams;
        carton.dockDoorId = dockDoorId;
        return carton;
    }

    /**
     * 改物流單號或重量；空白代表清掉。
     *
     * @return 是否真的改了；送來的值與現在相同時為 {@code false}
     */
    public boolean changeShippingDetails(String trackingNo, Integer weightGrams) {
        requirePacked();
        String newTrackingNo = normalizedTrackingNo(trackingNo);
        Integer newWeightGrams = validWeight(weightGrams);
        if (Objects.equals(this.trackingNo, newTrackingNo) && Objects.equals(this.weightGrams, newWeightGrams)) {
            return false;
        }
        this.trackingNo = newTrackingNo;
        this.weightGrams = newWeightGrams;
        return true;
    }

    /**
     * 把箱子放到門口；換門後要搬到新的門口再放一次。
     *
     * @return 位置是否真的改了；已經在這個門口時為 {@code false}
     */
    public boolean stageAt(UUID dockDoorId) {
        if (dockDoorId == null) {
            throw new IllegalArgumentException("Dock door is required");
        }
        requirePacked();
        if (dockDoorId.equals(this.dockDoorId)) {
            return false;
        }
        this.dockDoorId = dockDoorId;
        return true;
    }

    /** @return 是否由這次呼叫移除；已經移除時為 {@code false} */
    public boolean remove() {
        if (status == CartonStatus.REMOVED) {
            return false;
        }
        requirePacked();
        status = CartonStatus.REMOVED;
        return true;
    }

    /** 訂單取消；已經移除的箱子維持移除。 */
    public boolean cancel() {
        if (status != CartonStatus.PACKED) {
            return false;
        }
        status = CartonStatus.CANCELLED;
        return true;
    }

    /** 建箱的紀錄。 */
    public CartonRecord packedRecord() {
        return new CartonRecord(
                id, CartonRecordType.PACKED, null, null, trackingNo, weightGrams, null, dockDoorId, packedBy, null);
    }

    /** 改了物流單號或重量之後的紀錄，帶著改之前的值。 */
    public CartonRecord shippingDetailsChangedRecord(String trackingNoBefore, Integer weightGramsBefore, UUID userId) {
        return new CartonRecord(
                id,
                CartonRecordType.SHIPPING_DETAILS_CHANGED,
                trackingNoBefore,
                weightGramsBefore,
                trackingNo,
                weightGrams,
                null,
                dockDoorId,
                userId,
                null);
    }

    /** 放到門口之後的紀錄，帶著原本在哪個門口。 */
    public CartonRecord stagedRecord(UUID dockDoorIdBefore, UUID userId) {
        return new CartonRecord(
                id,
                CartonRecordType.STAGED,
                null,
                null,
                trackingNo,
                weightGrams,
                dockDoorIdBefore,
                dockDoorId,
                userId,
                null);
    }

    public CartonRecord removedRecord(UUID userId, String reason) {
        return new CartonRecord(
                id,
                CartonRecordType.REMOVED,
                null,
                null,
                trackingNo,
                weightGrams,
                null,
                dockDoorId,
                userId,
                reason == null ? null : reason.strip());
    }

    /** 訂單取消由系統完成，沒有操作的人。 */
    public CartonRecord cancelledRecord() {
        return new CartonRecord(
                id, CartonRecordType.CANCELLED, null, null, trackingNo, weightGrams, null, dockDoorId, null, null);
    }

    private void requirePacked() {
        if (status != CartonStatus.PACKED) {
            throw new DomainConflictException(
                    PackingErrorCode.CARTON_NOT_PACKED, "Carton was removed or cancelled: " + cartonNo);
        }
    }

    private String normalizedTrackingNo(String trackingNo) {
        if (trackingNo == null || trackingNo.isBlank()) {
            return null;
        }
        if (carrierId == null) {
            throw new DomainRuleViolationException(
                    PackingErrorCode.TRACKING_NO_NOT_APPLICABLE,
                    "A shipment without a carrier has no tracking number: " + cartonNo);
        }
        String stripped = trackingNo.strip();
        if (stripped.length() > MAX_TRACKING_NO_LENGTH) {
            throw new IllegalArgumentException(
                    "Tracking number must not exceed " + MAX_TRACKING_NO_LENGTH + " characters");
        }
        return stripped;
    }

    private static Integer validWeight(Integer weightGrams) {
        if (weightGrams != null && weightGrams <= 0) {
            throw new IllegalArgumentException("Carton weight must be positive");
        }
        return weightGrams;
    }

    public boolean isPacked() {
        return status == CartonStatus.PACKED;
    }

    public UUID id() {
        return id;
    }

    public UUID shipmentId() {
        return shipmentId;
    }

    public String cartonNo() {
        return cartonNo;
    }

    /** 出貨單的物流商；自己的車與貨主自取為 {@code null}。 */
    public UUID carrierId() {
        return carrierId;
    }

    public List<CartonLine> lines() {
        return lines;
    }

    public UUID packRequestId() {
        return packRequestId;
    }

    public Instant packedAt() {
        return packedAt;
    }

    /** 裝箱的人；系統或沒有登入功能的部署為 {@code null}。 */
    public UUID packedBy() {
        return packedBy;
    }

    public CartonStatus status() {
        return status;
    }

    /** 還沒填為 {@code null}。 */
    public String trackingNo() {
        return trackingNo;
    }

    /** 還沒填為 {@code null}。 */
    public Integer weightGrams() {
        return weightGrams;
    }

    /** 目前放在哪個門口；還沒集貨為 {@code null}。 */
    public UUID dockDoorId() {
        return dockDoorId;
    }
}
