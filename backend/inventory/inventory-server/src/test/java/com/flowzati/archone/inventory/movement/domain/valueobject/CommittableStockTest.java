package com.flowzati.archone.inventory.movement.domain.valueobject;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("要求不同效期的單共用庫存時，還能答應多少")
class CommittableStockTest {

    private static final LocalDate TODAY = LocalDate.parse("2026-09-01");
    private static final LocalDate IN_5_DAYS = TODAY.plusDays(5);
    private static final LocalDate IN_30_DAYS = TODAY.plusDays(30);
    private static final LocalDate IN_90_DAYS = TODAY.plusDays(90);

    /** 10 件剩 5 天、10 件剩 90 天。 */
    private final CommittableStock stock =
            CommittableStock.none(TODAY).withUnassigned(IN_5_DAYS, 10).withUnassigned(IN_90_DAYS, 10);

    @Test
    @DisplayName("不夠新鮮的貨不算；剛好那一天到期的算")
    void countsOnlyAcceptableStock() {
        assertThat(stock.quantityFor(TODAY)).isEqualTo(20);
        assertThat(stock.quantityFor(IN_5_DAYS)).isEqualTo(20);
        assertThat(stock.quantityFor(IN_5_DAYS.plusDays(1))).isEqualTo(10);
        assertThat(stock.quantityFor(IN_90_DAYS.plusDays(1))).isZero();
    }

    @Test
    @DisplayName("沒有效期的貨永遠夠新鮮")
    void stockWithoutExpiryIsAlwaysAcceptable() {
        assertThat(CommittableStock.none(TODAY).withUnassigned(null, 3).quantityFor(IN_90_DAYS))
                .isEqualTo(3);
    }

    @Test
    @DisplayName("要求鬆的單已經要用到新鮮的貨時，不能再把那些答應給要求嚴的單")
    void looserPromisesSpillOverToFresherStock() {
        CommittableStock promised = stock.withPromised(TODAY, 14);

        assertThat(promised.quantityFor(IN_30_DAYS)).isEqualTo(6);
        assertThat(promised.quantityFor(TODAY)).isEqualTo(6);
    }

    @Test
    @DisplayName("要求嚴的單只占住新鮮的貨，舊貨還能答應給別人")
    void stricterPromisesLeaveOlderStock() {
        CommittableStock promised = stock.withPromised(IN_30_DAYS, 10);

        assertThat(promised.quantityFor(TODAY)).isEqualTo(10);
        assertThat(promised.quantityFor(IN_30_DAYS)).isZero();
    }

    @Test
    @DisplayName("保留之後貨不夠新鮮了，是負的")
    void becomesNegativeWhenPromisedStockAges() {
        assertThat(CommittableStock.none(TODAY)
                        .withUnassigned(IN_5_DAYS, 10)
                        .withPromised(IN_30_DAYS, 4)
                        .quantityFor(IN_30_DAYS))
                .isEqualTo(-4);
    }

    @Test
    @DisplayName("找出貨不夠的單：要求嚴的先不夠；鬆的單還拿得到舊貨就不算；等補貨的本來就沒有貨，也不算")
    void findsWhichPromisesAreShort() {
        assertThat(stock.withPromised(TODAY, 20).withWaitingShortage(TODAY, 5).shortFrom())
                .isEmpty();
        assertThat(CommittableStock.none(TODAY)
                        .withUnassigned(IN_5_DAYS, 10)
                        .withPromised(IN_30_DAYS, 4)
                        .withPromised(TODAY, 6)
                        .shortFrom())
                .contains(IN_30_DAYS);
        assertThat(CommittableStock.none(TODAY)
                        .withUnassigned(IN_30_DAYS, 4)
                        .withPromised(IN_30_DAYS, 4)
                        .withPromised(TODAY, 6)
                        .shortFrom())
                .contains(TODAY);
    }

    @Test
    @DisplayName("只看比較舊的貨時，不能害已經答應的單改去拿新鮮的")
    void olderStockAlreadyPromisedIsNotAvailable() {
        CommittableStock older = stock.withPromised(TODAY, 7).olderThan(IN_30_DAYS);

        assertThat(older.quantityFor(TODAY)).isEqualTo(3);
        assertThat(older.quantityFor(IN_30_DAYS)).isZero();
    }

    @Test
    @DisplayName("等補貨的占住貨；排第一的那一筆自己可以用")
    void waitingShortagesAreServedInOrder() {
        CommittableStock waiting = stock.withPromised(TODAY, 5).withWaitingShortage(TODAY, 15);

        assertThat(waiting.quantityFor(TODAY)).isZero();
        assertThat(waiting.quantityForFirstWaitingShortage(TODAY)).isEqualTo(15);
        assertThat(waiting.promisedQuantity()).isEqualTo(20);
    }

    @Test
    @DisplayName("效期改早時，不能少掉已經答應給要求嚴的單的貨")
    void movingToAnEarlierExpiryKeepsPromises() {
        CommittableStock promised = stock.withPromised(IN_30_DAYS, 7);

        assertThat(promised.quantityMovableToEarlierExpiry(IN_90_DAYS, IN_5_DAYS))
                .isEqualTo(3);
        assertThat(promised.quantityMovableToEarlierExpiry(IN_90_DAYS, IN_30_DAYS))
                .isEqualTo(Integer.MAX_VALUE);
        assertThat(promised.quantityMovableToEarlierExpiry(IN_5_DAYS, TODAY.minusDays(1)))
                .isEqualTo(13);
    }

    @Test
    @DisplayName("過了出貨期限才出的單，從今天往後算")
    void requirementMovesWithTheDayOnceOverdue() {
        ExpiryRequirement requirement = ExpiryRequirement.of(30, TODAY);

        assertThat(requirement.earliestAcceptableOn(TODAY.minusDays(3))).isEqualTo(IN_30_DAYS);
        assertThat(requirement.earliestAcceptableOn(TODAY.plusDays(3))).isEqualTo(IN_30_DAYS.plusDays(3));
    }
}
