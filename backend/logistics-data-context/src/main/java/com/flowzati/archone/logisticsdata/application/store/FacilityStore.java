package com.flowzati.archone.logisticsdata.application.store;

import com.flowzati.archone.logisticsdata.domain.aggregate.Facility;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FacilityStore {

    void save(Facility facility);

    /**
     * 把物流設施指派給貨主。
     *
     * <p>指派沒有自己的身分也沒有屬性，因此不是一個 aggregate，也不值得一個獨立的
     * repository——它是設施主檔的一部分，放在這裡。可否換批號之類的設定日後掛上來時，
     * 這個判斷要重新評估：帶設定的配對就有了自己的身分。
     */
    void assign(UUID ownerId, UUID facilityId);

    /** 取消指派；貨主在這座倉庫已有訂單或入庫單時拒絕。 */
    void unassign(UUID ownerId, UUID facilityId);

    Optional<Facility> findById(UUID facilityId);

    /** 鎖住這座倉庫，直到交易結束。 */
    Optional<Facility> findByIdForUpdate(UUID facilityId);

    Optional<Facility> findByCode(String code);

    /**
     * 列出某貨主已指派的設施，以設施編碼遞增排序。下單與入庫只能從這裡選。
     */
    List<Facility> findByOwner(UUID ownerId);

    /** 全部設施，包含沒有指派給任何貨主的，以設施編碼遞增排序；只供維護倉庫使用。 */
    List<Facility> findAll();
}
