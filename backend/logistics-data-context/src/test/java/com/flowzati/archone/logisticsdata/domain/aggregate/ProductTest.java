package com.flowzati.archone.logisticsdata.domain.aggregate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.logisticsdata.domain.enums.TemperatureZoneType;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

@DisplayName("Product")
class ProductTest {

    private static final UUID OWNER_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @Test
    @DisplayName("應以代理鍵識別，持有貨主與款號構成的自然鍵及溫層")
    void isIdentifiedByOwnerAndCodeAndCarriesTemperatureZone() {
        Product product =
                new Product(IdGenerator.nextId(), OWNER_ID, "P-1", "冷凍水餃", TemperatureZoneType.FROZEN, true, null, 0);

        assertThat(product.getOwnerId()).isEqualTo(OWNER_ID);
        assertThat(product.getProductCode()).isEqualTo("P-1");
        assertThat(product.getName()).isEqualTo("冷凍水餃");
        assertThat(product.getTemperatureZone()).isEqualTo(TemperatureZoneType.FROZEN);
    }

    @Test
    @DisplayName("兩個貨主的同一個款號應是相異的兩款")
    void treatsTheSameProductCodeUnderTwoOwnersAsDistinct() {
        UUID otherOwnerId = UUID.fromString("00000000-0000-0000-0000-000000000002");
        Product ambient =
                new Product(IdGenerator.nextId(), OWNER_ID, "P-1", "烏龍茶", TemperatureZoneType.AMBIENT, true, null, 0);
        Product frozen = new Product(
                IdGenerator.nextId(), otherOwnerId, "P-1", "冷凍水餃", TemperatureZoneType.FROZEN, true, null, 0);

        assertThat(ambient.getProductCode()).isEqualTo(frozen.getProductCode());
        assertThat(ambient.getOwnerId()).isNotEqualTo(frozen.getOwnerId());
        assertThat(ambient.getTemperatureZone()).isNotEqualTo(frozen.getTemperatureZone());
    }

    @Test
    @DisplayName("識別碼為必填")
    void rejectsMissingId() {
        assertThatThrownBy(() -> new Product(null, OWNER_ID, "P-1", "烏龍茶", TemperatureZoneType.AMBIENT, true, null, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Product ID");
    }

    @Test
    @DisplayName("貨主為必填——款號單獨存在時不指向任何東西")
    void rejectsMissingOwnerId() {
        assertThatThrownBy(() -> new Product(
                        IdGenerator.nextId(), null, "P-1", "烏龍茶", TemperatureZoneType.AMBIENT, true, null, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Owner ID");
    }

    @ParameterizedTest(name = "[{index}] productCode={0}")
    @NullAndEmptySource
    @ValueSource(strings = {"  "})
    @DisplayName("款號為必填")
    void rejectsBlankProductCode(String productCode) {
        assertThatThrownBy(() -> new Product(
                        IdGenerator.nextId(), OWNER_ID, productCode, "烏龍茶", TemperatureZoneType.AMBIENT, true, null, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Product code");
    }

    @ParameterizedTest(name = "[{index}] name={0}")
    @NullAndEmptySource
    @ValueSource(strings = {"  "})
    @DisplayName("品名為必填——畫面顯示「品名 · 規格」的前段")
    void rejectsBlankName(String name) {
        assertThatThrownBy(() -> new Product(
                        IdGenerator.nextId(), OWNER_ID, "P-1", name, TemperatureZoneType.AMBIENT, true, null, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Product name");
    }

    @Test
    @DisplayName("溫層為必填——R6 以它作為節點能力的硬約束")
    void rejectsMissingTemperatureZone() {
        assertThatThrownBy(() -> new Product(IdGenerator.nextId(), OWNER_ID, "P-1", "烏龍茶", null, true, null, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Temperature zone");
    }

    @Test
    @DisplayName("沒有效期的商品，不能要求出貨時至少剩幾天")
    void rejectsRemainingDaysWithoutExpiryDate() {
        assertThatThrownBy(() -> new Product(
                        IdGenerator.nextId(),
                        IdGenerator.nextId(),
                        "P-CUP",
                        "馬克杯",
                        TemperatureZoneType.AMBIENT,
                        false,
                        null,
                        30))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
