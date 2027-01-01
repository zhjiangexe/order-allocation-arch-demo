package com.flowzati.archone.outbound.testsupport;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.outbound.process.application.result.PutbackWorkView;
import com.flowzati.archone.outbound.process.application.store.PutbackWorkViewStore;
import com.flowzati.archone.outbound.putback.application.store.PutbackRecordStore;
import com.flowzati.archone.outbound.putback.application.store.PutbackWorkStore;
import com.flowzati.archone.outbound.putback.domain.aggregate.PutbackWork;
import com.flowzati.archone.outbound.putback.domain.valueobject.PutbackRecord;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** 放回工作與放回紀錄的記憶體版本。 */
public class InMemoryPutbackStores {

    private final Map<UUID, PutbackWork> works = new LinkedHashMap<>();
    private final List<PutbackRecord> records = new ArrayList<>();

    public PutbackWorkStore works() {
        return new PutbackWorkStore() {
            @Override
            public void create(PutbackWork work) {
                works.put(work.id(), work);
            }

            @Override
            public void save(PutbackWork work) {
                works.put(work.id(), work);
            }

            @Override
            public Optional<PutbackWork> findByIdForUpdate(UUID putbackWorkId) {
                return Optional.ofNullable(works.get(putbackWorkId));
            }

            @Override
            public Optional<UUID> findIdByShipmentId(UUID shipmentId) {
                return workOf(shipmentId).map(PutbackWork::id);
            }
        };
    }

    public PutbackRecordStore recordStore() {
        return new PutbackRecordStore() {
            @Override
            public void save(PutbackRecord putbackRecord) {
                records.add(putbackRecord);
            }

            @Override
            public Optional<PutbackRecord> findById(UUID recordId) {
                return records.stream()
                        .filter(saved -> saved.id().equals(recordId))
                        .findFirst();
            }
        };
    }

    /** 畫面用的查詢由資料庫測試涵蓋；這裡只讓 use case 走得完。 */
    public PutbackWorkViewStore views() {
        return new PutbackWorkViewStore() {
            @Override
            public List<PutbackWorkView> findUnfinished(UUID facilityId, AccessibleOwners owners, int limit) {
                throw new UnsupportedOperationException("Covered by the persistence tests");
            }

            @Override
            public PutbackWorkView get(UUID putbackWorkId) {
                PutbackWork work = works.get(putbackWorkId);
                return new PutbackWorkView(
                        work.id(),
                        work.shipmentId(),
                        null,
                        null,
                        null,
                        null,
                        work.status(),
                        null,
                        null,
                        null,
                        List.of(),
                        List.of());
            }
        };
    }

    public Optional<PutbackWork> workOf(UUID shipmentId) {
        return works.values().stream()
                .filter(work -> work.shipmentId().equals(shipmentId))
                .findFirst();
    }

    public List<PutbackRecord> records() {
        return List.copyOf(records);
    }
}
