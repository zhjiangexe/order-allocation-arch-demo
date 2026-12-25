package com.flowzati.archone.logisticsdata.application.usecase;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.logisticsdata.application.store.OwnerStore;
import com.flowzati.archone.logisticsdata.domain.aggregate.Owner;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class ListOwnersUsecase {

    private final OwnerStore ownerStore;

    public ListOwnersUsecase(OwnerStore ownerStore) {
        this.ownerStore = ownerStore;
    }

    public List<Owner> list(AccessibleOwners owners) {
        return ownerStore.findAll().stream()
                .filter(owner -> owners.includes(owner.getId()))
                .toList();
    }
}
