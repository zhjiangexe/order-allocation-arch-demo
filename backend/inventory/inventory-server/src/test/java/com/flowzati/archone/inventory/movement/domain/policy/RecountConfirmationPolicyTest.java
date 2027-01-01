package com.flowzati.archone.inventory.movement.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("複查門檻")
class RecountConfirmationPolicyTest {

    private final RecountConfirmationPolicy policy = new RecountConfirmationPolicy(5, 20, Duration.ofDays(7));

    @ParameterizedTest(name = "差 {0} 件、商品門檻 {1}、已自己確認 {2} 件 → 要別人確認：{3}")
    @CsvSource(textBlock = """
            5,   , 0,  false
            6,   , 0,  true
            6,  10, 0,  false
            1,  0, 0,  true
            0,  0, 20, false
            5,   , 15, false
            5,   , 16, true
            """)
    @DisplayName("剛好等於門檻可以自己確認，超過就不行；完全相符永遠不用")
    void asksAnotherPersonOnlyAboveTheLimits(
            int difference, Integer productLimit, int alreadySelfConfirmed, boolean expected) {
        assertThat(policy.needsAnotherPerson(difference, productLimit, alreadySelfConfirmed))
                .isEqualTo(expected);
    }
}
