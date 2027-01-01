package com.flowzati.archone.logisticsdata.domain.aggregate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.logisticsdata.domain.enums.RecordedField;
import com.flowzati.archone.logisticsdata.domain.enums.TemperatureZoneType;
import com.flowzati.archone.logisticsdata.domain.valueobject.ProductRecord;
import com.flowzati.archone.logisticsdata.domain.valueobject.RecordedChange;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("商品的改前與改後")
class ProductRecordTest {

    private static final Instant NOW = Instant.parse("2026-12-27T00:00:00Z");

    private final Product cup = new Product(
            IdGenerator.nextId(), IdGenerator.nextId(), "P-CUP", "馬克杯", TemperatureZoneType.AMBIENT, false, null, 0);
    private final Sku red = new Sku(IdGenerator.nextId(), cup.getOwnerId(), "CUP-RED", "P-CUP", "紅色", 350);

    @Test
    @DisplayName("只列出真的改變的內容")
    void listsOnlyRealChanges() {
        assertThat(cup.withDetails("馬克杯", TemperatureZoneType.AMBIENT, false, null, 0)
                        .changesFrom(cup))
                .isEmpty();
        assertThat(cup.withDetails("陶瓷杯", TemperatureZoneType.CHILLED, true, null, 30)
                        .changesFrom(cup))
                .containsExactly(
                        new RecordedChange(RecordedField.NAME, "馬克杯", "陶瓷杯"),
                        new RecordedChange(RecordedField.TEMPERATURE_ZONE, "AMBIENT", "CHILLED"),
                        new RecordedChange(RecordedField.HAS_EXPIRY_DATE, "false", "true"),
                        new RecordedChange(RecordedField.MIN_REMAINING_DAYS, "0", "30"));
        assertThat(red.withDetails("紅色", 350, null).changesFrom(red)).isEmpty();
        assertThat(red.withDetails("深紅色", 360, null).changesFrom(red))
                .containsExactly(
                        new RecordedChange(RecordedField.SPEC_NAME, "紅色", "深紅色"),
                        new RecordedChange(RecordedField.WEIGHT_GRAM, "350", "360"));
    }

    @Test
    @DisplayName("條碼的加上、更換與清除都記下改前與改後")
    void recordsBarcodeChanges() {
        Sku labelled = red.withDetails("紅色", 350, "4710001000017");

        assertThat(red.allContent()).extracting(RecordedChange::field).doesNotContain(RecordedField.BARCODE);
        assertThat(labelled.allContent()).contains(new RecordedChange(RecordedField.BARCODE, null, "4710001000017"));
        assertThat(labelled.changesFrom(red))
                .containsExactly(new RecordedChange(RecordedField.BARCODE, null, "4710001000017"));
        assertThat(labelled.withDetails("紅色", 350, "4710001000024").changesFrom(labelled))
                .containsExactly(new RecordedChange(RecordedField.BARCODE, "4710001000017", "4710001000024"));
        assertThat(labelled.withDetails("紅色", 350, null).changesFrom(labelled))
                .containsExactly(new RecordedChange(RecordedField.BARCODE, "4710001000017", null));
    }

    @Test
    @DisplayName("修改必須有原因，而且真的有改變")
    void updatesRequireReasonAndChange() {
        assertThatThrownBy(() -> ProductRecord.productUpdated(cup.allContent(), " ", NOW, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ProductRecord.productUpdated(List.of(), "原因", NOW, null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(ProductRecord.skuAdded("CUP-RED", red.allContent(), NOW, null)
                        .reason())
                .isNull();
    }
}
