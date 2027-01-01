package com.flowzati.archone.inventory.movement.domain.valueobject;

import java.time.LocalDate;
import java.util.Collections;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * 一個商品在一座倉庫裡，還能答應給訂單的數量。
 *
 * <p>每張單能接受的最早效期不同，卻共用同一批貨，所以不能只看總數：10 件剩 5 天的貨，不能答應給要求剩 30 天的單。
 * 要求比較鬆的單可以拿比較新鮮的貨，反過來不行；因此每一種效期往後的現貨，都要夠給要求那一天以後的全部單。
 *
 * <p>保留之後貨才過期或變得不夠新鮮時，結果會是負數。
 */
public final class CommittableStock {

    /** 沒有效期的貨永遠夠新鮮。 */
    private static final LocalDate NEVER_EXPIRES = LocalDate.MAX;

    private final LocalDate today;
    private final NavigableMap<LocalDate, Integer> unassigned = new TreeMap<>();
    private final NavigableMap<LocalDate, Integer> promised = new TreeMap<>();
    private final NavigableMap<LocalDate, Integer> waitingShortages = new TreeMap<>();

    private CommittableStock(LocalDate today) {
        this.today = today;
    }

    public static CommittableStock none(LocalDate today) {
        return new CommittableStock(today);
    }

    /** 還沒指定給任何單的現貨；{@code expiryDate} 為空表示沒有效期。 */
    public CommittableStock withUnassigned(LocalDate expiryDate, int quantity) {
        CommittableStock copy = copy();
        add(copy.unassigned, expiryDate == null ? NEVER_EXPIRES : expiryDate, quantity);
        return copy;
    }

    /** 已經答應、還沒指定儲位的數量，以及那張單能接受的最早效期。 */
    public CommittableStock withPromised(LocalDate earliestExpiry, int quantity) {
        CommittableStock copy = copy();
        add(copy.promised, earliestExpiry, quantity);
        return copy;
    }

    /** 揀到一半缺貨、在等補貨的數量；補到的貨先給它們，所以也算已經答應。 */
    public CommittableStock withWaitingShortage(LocalDate earliestExpiry, int quantity) {
        CommittableStock copy = copy();
        add(copy.waitingShortages, earliestExpiry, quantity);
        return copy;
    }

    /** 還能答應給新的單的數量，只算效期不早於 {@code earliestExpiry} 的貨。 */
    public int quantityFor(LocalDate earliestExpiry) {
        return Stream.concat(promised.keySet().stream(), waitingShortages.keySet().stream())
                .filter(threshold -> threshold.isBefore(earliestExpiry))
                .mapToInt(this::quantityLeftFrom)
                .reduce(quantityLeftFrom(earliestExpiry), Math::min);
    }

    /** 等補貨的裡面排第一的那一筆能用的數量：後面的還沒輪到，不扣掉。 */
    public int quantityForFirstWaitingShortage(LocalDate earliestExpiry) {
        CommittableStock firstInLine = copy();
        firstInLine.waitingShortages.clear();
        return firstInLine.quantityFor(earliestExpiry);
    }

    /**
     * 只看效期早於 {@code expiryDate} 的貨。排在前面的單要求比較新鮮、還在等貨時，後面的單只能用它不收的貨，
     * 而且不能因此讓已經答應的單改去拿它要的貨。
     */
    public CommittableStock olderThan(LocalDate expiryDate) {
        CommittableStock older = new CommittableStock(today);
        older.unassigned.putAll(unassigned.headMap(expiryDate, false));
        older.promised.putAll(promised.headMap(expiryDate, false));
        older.waitingShortages.putAll(waitingShortages.headMap(expiryDate, false));
        return older;
    }

    /** 可以從效期 {@code from} 改成比較早的 {@code to}、又不影響已答應的單的數量。 */
    public int quantityMovableToEarlierExpiry(LocalDate from, LocalDate to) {
        return Stream.of(Stream.of(today), promised.keySet().stream(), waitingShortages.keySet().stream())
                .flatMap(thresholds -> thresholds)
                .filter(threshold -> threshold.isAfter(to) && !threshold.isAfter(from))
                .mapToInt(this::quantityLeftFrom)
                .min()
                .orElse(Integer.MAX_VALUE);
    }

    /**
     * 貨過期或變得不夠新鮮以後，已經答應的單裡面哪些拿不到貨：要求效期不早於回傳日期的那些單，加起來比現貨多。
     * 有好幾個日期不夠時回傳最晚的；全部都夠時為空。等補貨的數量本來就還沒有貨，不算在內。
     */
    public Optional<LocalDate> shortFrom() {
        return promised.descendingKeySet().stream()
                .filter(threshold -> sum(unassigned.tailMap(threshold, true)) < sum(promised.tailMap(threshold, true)))
                .findFirst();
    }

    /** 已經答應、還沒指定儲位的總數量。 */
    public int promisedQuantity() {
        return sum(promised) + sum(waitingShortages);
    }

    private int quantityLeftFrom(LocalDate earliestExpiry) {
        return sum(unassigned.tailMap(earliestExpiry, true))
                - sum(promised.tailMap(earliestExpiry, true))
                - sum(waitingShortages.tailMap(earliestExpiry, true));
    }

    private static int sum(NavigableMap<LocalDate, Integer> quantities) {
        return quantities.values().stream().reduce(0, Math::addExact);
    }

    private static void add(NavigableMap<LocalDate, Integer> quantities, LocalDate expiryDate, int quantity) {
        if (expiryDate == null || quantity < 0) {
            throw new IllegalArgumentException("Committable stock requires an expiry and a non-negative quantity");
        }
        quantities.merge(expiryDate, quantity, Math::addExact);
    }

    private CommittableStock copy() {
        CommittableStock copy = new CommittableStock(today);
        copy.unassigned.putAll(unassigned);
        copy.promised.putAll(promised);
        copy.waitingShortages.putAll(waitingShortages);
        return copy;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof CommittableStock that
                && today.equals(that.today)
                && unassigned.equals(that.unassigned)
                && promised.equals(that.promised)
                && waitingShortages.equals(that.waitingShortages);
    }

    @Override
    public int hashCode() {
        return Objects.hash(today, unassigned, promised, waitingShortages);
    }

    @Override
    public String toString() {
        return "CommittableStock[unassigned=" + Collections.unmodifiableMap(unassigned) + ", promised=" + promised
                + ", waitingShortages=" + waitingShortages + "]";
    }
}
