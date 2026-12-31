package com.flowzati.archone.outbound.packing.application.store;

import com.flowzati.archone.outbound.packing.domain.aggregate.Carton;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CartonStore {

    /** 取得還沒用過的箱號，整個系統不重複。 */
    List<String> nextCartonNos(int count);

    Optional<Carton> findById(UUID cartonId);

    /** 這個箱號屬於哪張出貨單。 */
    Optional<UUID> findShipmentIdByCartonNo(String cartonNo);

    /** 這張出貨單的所有箱子，含已移除與已取消的，依箱號排序。 */
    List<Carton> findByShipmentId(UUID shipmentId);

    /** 這一次「建箱」是不是已經處理過；重送時用來避免再建一次。 */
    boolean existsByPackRequest(UUID shipmentId, UUID packRequestId);

    /**
     * 這張出貨單要用這家物流商的這個物流單號。
     *
     * <p>同一時間另一張出貨單也要用同一個號碼時，後到的會等先到的那筆交易結束再判斷，所以兩邊看到的結果一致。
     *
     * @return 已經用在另一張出貨單還在的箱子上時為 {@code false}
     */
    boolean claimTrackingNo(UUID carrierId, String trackingNo, UUID shipmentId);

    /** 這張出貨單還在的箱子用到的物流單號裡，另一張出貨單也用了哪些。 */
    List<String> findTrackingNosUsedByOtherShipments(UUID shipmentId);

    void saveAll(List<Carton> cartons);
}
