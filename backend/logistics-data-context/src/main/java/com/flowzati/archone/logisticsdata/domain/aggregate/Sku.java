package com.flowzati.archone.logisticsdata.domain.aggregate;

import com.flowzati.archone.logisticsdata.domain.enums.RecordedField;
import com.flowzati.archone.logisticsdata.domain.valueobject.RecordedChange;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * 款之下的具體規格，例如「500ml」「XL」。這就是訂單行上那個 {@code skuCode} 所指的東西。
 *
 * <p>以代理鍵識別，而 {@code (ownerId, skuCode)} 是它的自然鍵：規格編碼由貨主自訂，兩個
 * 貨主都可以有「SKU-A」，而那是兩批不同的貨、不可互換。這件事由資料庫的 unique constraint
 * 保證；訂單行的外鍵也刻意走這組自然鍵，因此每一次參照都必須帶上貨主。
 *
 * <p>刻意不持有溫層：溫層屬款層級（見 {@link Product}）。重量則屬這一層，因為同款的
 * 500ml 與 1L 重量不同，而重量是 R6 成本函數的運費基準。
 */
public class Sku {

    private final UUID id;
    private final UUID ownerId;
    private final String skuCode;
    private final String productCode;
    private final String specName;
    private final int weightGram;
    private final String barcode;

    /** 沒有條碼的規格。 */
    public Sku(UUID id, UUID ownerId, String skuCode, String productCode, String specName, int weightGram) {
        this(id, ownerId, skuCode, productCode, specName, weightGram, null);
    }

    /**
     * @param barcode 貼在貨上、現場用來掃描的條碼；沒有條碼時為 {@code null}，現場改掃規格編碼
     */
    public Sku(
            UUID id,
            UUID ownerId,
            String skuCode,
            String productCode,
            String specName,
            int weightGram,
            String barcode) {
        if (id == null) {
            throw new IllegalArgumentException("SKU ID is required");
        }
        if (ownerId == null) {
            throw new IllegalArgumentException("Owner ID is required");
        }
        if (skuCode == null || skuCode.isBlank()) {
            throw new IllegalArgumentException("SKU code is required");
        }
        if (productCode == null || productCode.isBlank()) {
            throw new IllegalArgumentException("Product code is required");
        }
        if (specName == null || specName.isBlank()) {
            throw new IllegalArgumentException("Specification name is required");
        }
        if (weightGram <= 0) {
            throw new IllegalArgumentException("Weight in grams must be positive");
        }
        if (barcode != null && (barcode.isBlank() || !barcode.equals(barcode.strip()))) {
            throw new IllegalArgumentException("Barcode must not be blank or padded with spaces");
        }
        this.id = id;
        this.ownerId = ownerId;
        this.skuCode = skuCode;
        this.productCode = productCode;
        this.specName = specName;
        this.weightGram = weightGram;
        this.barcode = barcode;
    }

    /** 規格編碼被庫存與訂單引用，建立後不能改。 */
    public Sku withDetails(String newSpecName, int newWeightGram, String newBarcode) {
        return new Sku(id, ownerId, skuCode, productCode, newSpecName, newWeightGram, newBarcode);
    }

    /** 新增時記下的全部內容。 */
    public List<RecordedChange> allContent() {
        List<RecordedChange> content = new ArrayList<>();
        content.add(new RecordedChange(RecordedField.SPEC_NAME, null, specName));
        content.add(new RecordedChange(RecordedField.WEIGHT_GRAM, null, String.valueOf(weightGram)));
        if (barcode != null) {
            content.add(new RecordedChange(RecordedField.BARCODE, null, barcode));
        }
        return List.copyOf(content);
    }

    public List<RecordedChange> changesFrom(Sku before) {
        List<RecordedChange> changes = new ArrayList<>();
        if (!specName.equals(before.specName)) {
            changes.add(new RecordedChange(RecordedField.SPEC_NAME, before.specName, specName));
        }
        if (weightGram != before.weightGram) {
            changes.add(new RecordedChange(
                    RecordedField.WEIGHT_GRAM, String.valueOf(before.weightGram), String.valueOf(weightGram)));
        }
        if (!Objects.equals(barcode, before.barcode)) {
            changes.add(new RecordedChange(RecordedField.BARCODE, before.barcode, barcode));
        }
        return changes;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public String getSkuCode() {
        return skuCode;
    }

    public String getProductCode() {
        return productCode;
    }

    public String getSpecName() {
        return specName;
    }

    public int getWeightGram() {
        return weightGram;
    }

    /** 沒有條碼時為 {@code null}。 */
    public String getBarcode() {
        return barcode;
    }
}
