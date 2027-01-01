package com.flowzati.archone.outbound.picking.domain.entity;

import com.flowzati.archone.foundation.error.DomainRuleViolationException;
import com.flowzati.archone.outbound.picking.domain.enums.PickShortageStatus;
import com.flowzati.archone.outbound.picking.domain.enums.PickTaskStatus;
import com.flowzati.archone.outbound.picking.domain.enums.PickingErrorCode;
import com.flowzati.archone.outbound.picking.domain.valueobject.PickConfirmation;
import com.flowzati.archone.outbound.picking.domain.valueobject.PickShortage;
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
    private PickShortage shortage;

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
            String unscannableReason,
            PickShortage shortage) {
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
        if ((status == PickTaskStatus.SHORT_PICKED) != (shortage != null)) {
            throw new IllegalArgumentException("Only a short-picked task has a shortage");
        }
        if (!confirmed && (pickedQuantity != 0 || pickedBy != null || unscannableReason != null)) {
            throw new IllegalArgumentException("Unconfirmed PickTask cannot contain a confirmation");
        }
        task.pickedQuantity = pickedQuantity;
        task.status = status;
        task.confirmedAt = confirmedAt;
        task.pickedBy = pickedBy;
        task.unscannableReason = unscannableReason;
        task.shortage = shortage;
        return task;
    }

    /**
     * 確認這一筆拿到的貨。有掃描時儲位與商品必須相符；這一格有好幾種效期時，必須確認拿的是要求的那一種。
     * 拿到的比較少時要說是找不到還是壞了；一件都沒拿到就不用掃商品、也不用確認效期。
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
        boolean isShort = actualQuantity < requestedQuantity;
        if (isShort && confirmation.shortageReason() == null) {
            throw new DomainRuleViolationException(
                    PickingErrorCode.SHORTAGE_REASON_REQUIRED,
                    "State whether the missing goods were not found or damaged: " + id);
        }
        if (!isShort && confirmation.shortageReason() != null) {
            throw new DomainRuleViolationException(
                    PickingErrorCode.NOTHING_SHORT, "The complete quantity was picked, nothing is short: " + id);
        }
        if (!confirmation.manual()
                && (confirmation.scannedLocationId() == null
                        || (actualQuantity > 0 && confirmation.scannedSkuCode() == null))) {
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
                && actualQuantity > 0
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
        status = isShort ? PickTaskStatus.SHORT_PICKED : PickTaskStatus.PICKED;
        shortage = isShort ? PickShortage.reported(confirmation.shortageReason()) : null;
        return status;
    }

    /** 缺的數量還沒有著落：正在找別格的貨，或在等補貨。 */
    public boolean hasOpenShortage() {
        return shortage != null && shortage.isOpen();
    }

    public int shortQuantity() {
        return shortage == null ? 0 : requestedQuantity - pickedQuantity;
    }

    /** @return 是否由這次呼叫改變；已經改派過時為 {@code false} */
    public boolean markShortageReassigned() {
        if (!hasOpenShortage()) {
            return false;
        }
        shortage = shortage.reassigned();
        return true;
    }

    /** @return 是否由這次呼叫改變；已經改派或已經在等補貨時為 {@code false} */
    public boolean markWaitingForStock() {
        if (!hasOpenShortage() || shortage.status() == PickShortageStatus.WAITING_FOR_STOCK) {
            return false;
        }
        shortage = shortage.waitingForStock();
        return true;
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

    /** 拿到的比要拿的少時才有；其他為 {@code null}。 */
    public PickShortage shortage() {
        return shortage;
    }
}
