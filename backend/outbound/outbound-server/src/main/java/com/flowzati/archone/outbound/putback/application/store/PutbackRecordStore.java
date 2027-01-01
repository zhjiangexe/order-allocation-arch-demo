package com.flowzati.archone.outbound.putback.application.store;

import com.flowzati.archone.outbound.putback.domain.valueobject.PutbackRecord;
import java.util.Optional;
import java.util.UUID;

public interface PutbackRecordStore {

    void save(PutbackRecord putbackRecord);

    Optional<PutbackRecord> findById(UUID recordId);
}
