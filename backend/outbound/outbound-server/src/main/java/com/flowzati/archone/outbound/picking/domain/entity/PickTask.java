package com.flowzati.archone.outbound.picking.domain.entity;

import com.flowzati.archone.foundation.error.DomainRuleViolationException;
import com.flowzati.archone.outbound.picking.domain.enums.PickTaskStatus;
import com.flowzati.archone.outbound.picking.domain.enums.PickingErrorCode;
import com.flowzati.archone.outbound.picking.domain.valueobject.PickConfirmation;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/** 現場實揀任務；不修改庫存，貨物完成 custody handover 後才由 inventory 正式完成 StockMove。 */
public class PickTask {

    private final UUID id;
    private final UUID orderLineId;
    private final UUID moveId;
    private final String skuCode;
    private final UUID sourceLocationId;
    private final int requestedQuantity;
    /** 要拿的效期；沒有效期的商品是 {@code null}。 */
    private final LocalDate expiryDate;
    /** 這個儲位同一個商品還有別的效期，拿的時候要確認效期。 */
    private final boolean mixedExpiry;

    private int pickedQuantity;
    private PickTaskStatus status;
    private Instant confirmedAt;
    private UUID pickedBy;
    private String unscannableReason;

    public PickTask(
            UUID id,
            UUID orderLineId,
            UUID moveId,
            String skuCode,
            UUID sourceLocationId,
            int requestedQuantity,
            LocalDate expiryDate,
            boolean mixedExpiry) {
        if (id == null || orderLineId == null || moveId == null || sourceLocationId == null) {
            throw new IllegalArgumentException("Pick task requires task, order line, move and location IDs");
        }
        if (skuCode == null || skuCode.isBlank()) {
            throw new IllegalArgumentException("Pick task SKU is required");
        }
        if (requestedQuantity <= 0) {
            throw new IllegalArgumentException("Requested pick quantity must be positive");
        }
        this.id = id;
        this.orderLineId = orderLineId;
        this.moveId = moveId;
        this.skuCode = skuCode;
        this.sourceLocationId = sourceLocationId;
        this.requestedQuantity = requestedQuantity;
        this.expiryDate = expiryDate;
        this.mixedExpiry = mixedExpiry;
        this.status = PickTaskStatus.PENDING;
    }

    public static PickTask rehydrate(
            UUID id,
            UUID orderLineId,
            UUID moveId,
            String skuCode,
            UUID sourceLocationId,
            int requestedQuantity,
            LocalDate expiryDate,
            boolean mixedExpiry,
            int pickedQuantity,
            PickTaskStatus status,
            Instant confirmedAt,
            UUID pickedBy,
            String unscannableReason) {
        PickTask task = new PickTask(
                id, orderLineId, moveId, skuCode, sourceLocationId, requestedQuantity, expiryDate, mixedExpiry);
        if (status == null || pickedQuantity < 0 || pickedQuantity > requestedQuantity) {
            throw new IllegalArgumentException("Persisted PickTask state is invalid");
        }
        boolean confirmed = status == PickTaskStatus.PICKED || status == PickTaskStatus.SHORT_PICKED;
        if (confirmed != (confirmedAt != null)) {
            throw new IllegalArgumentException("Persisted PickTask status and confirmation time disagree");
        }
        if (status == PickTaskStatus.PICKED && pickedQuantity != requestedQuantity) {
            throw new IllegalArgumentException("Picked task must contain its complete quantity");
        }
        if (status == PickTaskStatus.SHORT_PICKED && pickedQuantity >= requestedQuantity) {
            throw new IllegalArgumentException("Short-picked task must be below requested quantity");
        }
        if (!confirmed && (pickedQuantity != 0 || pickedBy != null || unscannableReason != null)) {
            throw new IllegalArgumentException("Unconfirmed PickTask cannot contain a confirmation");
        }
        task.pickedQuantity = pickedQuantity;
        task.status = status;
        task.confirmedAt = confirmedAt;
        task.pickedBy = pickedBy;
        task.unscannableReason = unscannableReason;
        return task;
    }

    /**
     * 確認這一筆拿到的貨。有掃描時儲位與商品必須相符；這一格有好幾種效期時，必須確認拿的是要求的那一種。
     *
     * <p>已經確認過的任務不會再改，重送時回傳原本的結果。
     */
    public PickTaskStatus confirm(PickConfirmation confirmation) {
        if (status == PickTaskStatus.PICKED || status == PickTaskStatus.SHORT_PICKED) {
            return status;
        }
        if (status != PickTaskStatus.PENDING) {
            throw new IllegalStateException("Only a pending pick task can be confirmed, was " + status);
        }
        int actualQuantity = confirmation.quantity();
        if (actualQuantity < 0 || actualQuantity > requestedQuantity) {
            throw new IllegalArgumentException("Actual quantity must be between zero and requested quantity");
        }
        if (!confirmation.manual()
                && (confirmation.scannedLocationId() == null || confirmation.scannedSkuCode() == null)) {
            throw new DomainRuleViolationException(
                    PickingErrorCode.SCAN_REQUIRED,
                    "Scan the location and the SKU, or state why they cannot be scanned: " + id);
        }
        if (confirmation.scannedLocationId() != null
                && !confirmation.scannedLocationId().equals(sourceLocationId)) {
            throw new DomainRuleViolationException(
                    PickingErrorCode.WRONG_LOCATION, "Scanned location is not the one this pick takes from: " + id);
        }
        if (confirmation.scannedSkuCode() != null
                && !confirmation.scannedSkuCode().equals(skuCode)) {
            throw new DomainRuleViolationException(
                    PickingErrorCode.WRONG_SKU, "Scanned SKU is not the one this pick takes: " + id);
        }
        if (mixedExpiry
                && !(confirmation.expiryConfirmed()
                        && Objects.equals(confirmation.confirmedExpiryDate(), expiryDate))) {
            throw new DomainRuleViolationException(
                    PickingErrorCode.EXPIRY_NOT_CONFIRMED,
                    "This location holds several expiry dates; confirm the one this pick takes: " + id);
        }
        pickedQuantity = actualQuantity;
        confirmedAt = confirmation.confirmedAt();
        pickedBy = confirmation.pickedBy();
        unscannableReason = confirmation.unscannableReason();
        status = actualQuantity == requestedQuantity ? PickTaskStatus.PICKED : PickTaskStatus.SHORT_PICKED;
        return status;
    }

    public boolean cancel() {
        if (status == PickTaskStatus.CANCELLED) {
            return false;
        }
        if (status != PickTaskStatus.PENDING) {
            throw new IllegalStateException("A started pick task requires physical putback");
        }
        status = PickTaskStatus.CANCELLED;
        return true;
    }

    public UUID id() {
        return id;
    }

    public UUID orderLineId() {
        return orderLineId;
    }

    public UUID moveId() {
        return moveId;
    }

    public String skuCode() {
        return skuCode;
    }

    public UUID sourceLocationId() {
        return sourceLocationId;
    }

    public int requestedQuantity() {
        return requestedQuantity;
    }

    public LocalDate expiryDate() {
        return expiryDate;
    }

    public boolean mixedExpiry() {
        return mixedExpiry;
    }

    public int pickedQuantity() {
        return pickedQuantity;
    }

    public PickTaskStatus status() {
        return status;
    }

    public Instant confirmedAt() {
        return confirmedAt;
    }

    /** 確認這一筆的人；系統確認、沒有登入功能的部署或還沒確認時為 {@code null}。 */
    public UUID pickedBy() {
        return pickedBy;
    }

    /** 掃不了改用手動確認的原因；有掃描時為 {@code null}。 */
    public String unscannableReason() {
        return unscannableReason;
    }
}
