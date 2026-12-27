package com.flowzati.archone.logisticsdata.application.store;

import com.flowzati.archone.logisticsdata.domain.aggregate.Owner;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OwnerStore {

    void save(Owner owner);

    Optional<Owner> findById(UUID ownerId);

    /** 鎖住這個貨主，直到交易結束。 */
    Optional<Owner> findByIdForUpdate(UUID ownerId);

    Optional<Owner> findByCode(String code);

    /** 以代號遞增排序，讓下拉選單與列表的順序在重複查詢之間保持一致。 */
    List<Owner> findAll();
}
