package com.flowzati.archone.ordering.domain.valueobject;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.ordering.domain.enums.DeliveryMethod;
import com.flowzati.archone.ordering.testsupport.OrderingFixtures;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DeliveryTermsTest {

    @Test
    @DisplayName("交給物流商時要指定哪一家")
    void carrierDeliveryNeedsACarrier() {
        UUID carrierId = IdGenerator.nextId();

        assertThat(terms(DeliveryMethod.CARRIER, carrierId).carrierId()).isEqualTo(carrierId);
        assertThatThrownBy(() -> terms(DeliveryMethod.CARRIER, null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("自己的車與貨主自取不能帶物流商")
    void otherMethodsHaveNoCarrier() {
        assertThat(terms(DeliveryMethod.OWN_FLEET, null).carrierId()).isNull();
        assertThat(terms(DeliveryMethod.OWNER_PICKUP, null).carrierId()).isNull();
        assertThatThrownBy(() -> terms(DeliveryMethod.OWN_FLEET, IdGenerator.nextId()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> terms(DeliveryMethod.OWNER_PICKUP, IdGenerator.nextId()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("一定要說怎麼送")
    void deliveryMethodIsRequired() {
        assertThatThrownBy(() -> terms(null, null)).isInstanceOf(IllegalArgumentException.class);
    }

    private static DeliveryTerms terms(DeliveryMethod deliveryMethod, UUID carrierId) {
        return new DeliveryTerms(
                OrderingFixtures.FACILITY_ID,
                "100",
                "台北市中正區重慶南路一段 122 號",
                LocalDate.of(2026, 8, 1),
                OrderingFixtures.DISPATCH_BY,
                OrderingFixtures.RELEASE_PRIORITY,
                deliveryMethod,
                carrierId);
    }
}
