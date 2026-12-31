package com.flowzati.archone.logisticsdata.application.usecase;

import com.flowzati.archone.logisticsdata.application.store.CarrierStore;
import com.flowzati.archone.logisticsdata.domain.aggregate.Carrier;
import java.util.List;
import org.springframework.stereotype.Service;

/** 全部物流商，包含已停用的；下單畫面自己濾掉停用的，管理畫面全部顯示。 */
@Service
public class ListCarriersUsecase {

    private final CarrierStore carrierStore;

    public ListCarriersUsecase(CarrierStore carrierStore) {
        this.carrierStore = carrierStore;
    }

    public List<Carrier> list() {
        return carrierStore.findAll();
    }
}
