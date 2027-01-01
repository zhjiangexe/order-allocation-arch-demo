package com.flowzati.archone.inventory.movement.application.store;

import com.flowzati.archone.inventory.movement.application.result.CommittableStockView;
import com.flowzati.archone.inventory.movement.domain.valueobject.CommittableStock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 某貨主的商品在一座倉庫裡，還能答應給訂單的數量。
 *
 * <p>還能答應 = 沒過期的現貨 − 已指定儲位的數量 − 已保留、還沒指定儲位的數量。最後一項直接加總搬運，不另外存一份總數，
 * 因此不會對不起來。每張單能接受的最早效期不同，算法見 {@link CommittableStock}。
 */
public interface CommittableStockStore {

    /**
     * 先依全域寫入順序鎖住這些商品在這座倉庫的全部庫存列，再計算。保留、指定，以及會讓數量變少的更正都要先經過這裡，
     * 否則兩個交易會各自以為還有貨。每個要求的商品都會出現在結果中。
     */
    Map<String, CommittableStock> lockAndFind(
            UUID ownerId, UUID facilityId, Collection<String> skuCodes, LocalDate today);

    /** 不鎖定，只用來找出哪些商品要處理；要改動之前必須用 {@link #lockAndFind} 重算。 */
    Map<String, CommittableStock> findAll(UUID ownerId, UUID facilityId, LocalDate today);

    /**
     * 鎖住和這一列同貨主、同倉庫、同商品的全部庫存列。更正要在鎖單一列之前先呼叫，鎖定順序才會和保留、指定一致。
     */
    void lockSameSkuInFacility(UUID stockQuantId);

    /** 供畫面顯示，不鎖定；只列出有庫存或有保留的商品。 */
    List<CommittableStockView> findInFacility(UUID ownerId, UUID facilityId, LocalDate today);
}
