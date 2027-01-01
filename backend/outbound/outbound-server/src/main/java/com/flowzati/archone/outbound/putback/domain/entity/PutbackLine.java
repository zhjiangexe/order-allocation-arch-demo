package com.flowzati.archone.outbound.putback.domain.entity;

import com.flowzati.archone.foundation.error.DomainRuleViolationException;
import com.flowzati.archone.outbound.putback.domain.enums.PutbackErrorCode;
import java.time.LocalDate;
import java.util.UUID;

/** 一筆已揀的貨：揀走幾件、找到幾件、放回幾件、幾件放不回去。 */
public class PutbackLine {

    private final UUID pickTaskId;
    private final String skuCode;
    private final UUID sourceLocationId;
    /** 沒有效期的商品是 {@code null}。 */
    private final LocalDate expiryDate;

    private final int pickedQuantity;
    /** 還沒回報找到貨時是 {@code null}。 */
    private Integer foundQuantity;

    private int putBackQuantity;
    private int unreturnedQuantity;

    public PutbackLine(
            UUID pickTaskId, String skuCode, UUID sourceLocationId, LocalDate expiryDate, int pickedQuantity) {
        if (pickTaskId == null || skuCode == null || skuCode.isBlank() || sourceLocationId == null) {
            throw new IllegalArgumentException("Putback line requires a pick task, a SKU and a source location");
        }
        if (pickedQuantity <= 0) {
            throw new IllegalArgumentException("Putback line requires picked goods");
        }
        this.pickTaskId = pickTaskId;
        this.skuCode = skuCode;
        this.sourceLocationId = sourceLocationId;
        this.expiryDate = expiryDate;
        this.pickedQuantity = pickedQuantity;
    }

    public static PutbackLine rehydrate(
            UUID pickTaskId,
            String skuCode,
            UUID sourceLocationId,
            LocalDate expiryDate,
            int pickedQuantity,
            Integer foundQuantity,
            int putBackQuantity,
            int unreturnedQuantity) {
        PutbackLine line = new PutbackLine(pickTaskId, skuCode, sourceLocationId, expiryDate, pickedQuantity);
        line.foundQuantity = foundQuantity;
        line.putBackQuantity = putBackQuantity;
        line.unreturnedQuantity = unreturnedQuantity;
        return line;
    }

    public void find(int quantity, String reason) {
        if (quantity < 0 || quantity > pickedQuantity) {
            throw new DomainRuleViolationException(
                    PutbackErrorCode.QUANTITY_EXCEEDED,
                    "Found quantity must be between zero and the picked quantity: " + pickTaskId);
        }
        if (quantity < pickedQuantity && (reason == null || reason.isBlank())) {
            throw new DomainRuleViolationException(
                    PutbackErrorCode.REASON_REQUIRED, "State why fewer goods were found: " + pickTaskId);
        }
        foundQuantity = quantity;
    }

    public void putBack(int quantity) {
        requireRemaining(quantity);
        putBackQuantity += quantity;
    }

    public void leaveUnreturned(int quantity) {
        requireRemaining(quantity);
        unreturnedQuantity += quantity;
    }

    private void requireRemaining(int quantity) {
        if (quantity <= 0 || quantity > remainingQuantity()) {
            throw new DomainRuleViolationException(
                    PutbackErrorCode.QUANTITY_EXCEEDED,
                    "Only " + remainingQuantity() + " units are still waiting for putback: " + pickTaskId);
        }
    }

    /** 揀走了但沒找到的數量；還沒回報找到貨時是 0。 */
    public int missingQuantity() {
        return foundQuantity == null ? 0 : pickedQuantity - foundQuantity;
    }

    /** 找到了、還沒放回也還沒回報放不回去的數量。 */
    public int remainingQuantity() {
        return foundQuantity == null ? 0 : foundQuantity - putBackQuantity - unreturnedQuantity;
    }

    public UUID pickTaskId() {
        return pickTaskId;
    }

    public String skuCode() {
        return skuCode;
    }

    public UUID sourceLocationId() {
        return sourceLocationId;
    }

    public LocalDate expiryDate() {
        return expiryDate;
    }

    public int pickedQuantity() {
        return pickedQuantity;
    }

    public Integer foundQuantity() {
        return foundQuantity;
    }

    public int putBackQuantity() {
        return putBackQuantity;
    }

    public int unreturnedQuantity() {
        return unreturnedQuantity;
    }
}
