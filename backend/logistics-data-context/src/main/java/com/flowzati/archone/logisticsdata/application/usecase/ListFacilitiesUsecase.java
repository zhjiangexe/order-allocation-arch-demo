package com.flowzati.archone.logisticsdata.application.usecase;

import com.flowzati.archone.logisticsdata.application.store.FacilityStore;
import com.flowzati.archone.logisticsdata.domain.aggregate.Facility;
import java.util.List;
import org.springframework.stereotype.Service;

/** 全部倉庫，包含還沒有分配給任何貨主的；供倉庫人員維護，下單仍以 {@link ListFacilitiesForOwnerUsecase} 為準。 */
@Service
public class ListFacilitiesUsecase {

    private final FacilityStore facilityStore;

    public ListFacilitiesUsecase(FacilityStore facilityStore) {
        this.facilityStore = facilityStore;
    }

    public List<Facility> list() {
        return facilityStore.findAll();
    }
}
