package com.flowzati.archone.outbound.testsupport;

import com.flowzati.archone.outbound.packing.application.result.CartonRecordView;
import com.flowzati.archone.outbound.packing.application.store.CartonRecordStore;
import com.flowzati.archone.outbound.packing.application.store.CartonStore;
import com.flowzati.archone.outbound.packing.application.store.PackingWorkStore;
import com.flowzati.archone.outbound.packing.domain.aggregate.Carton;
import com.flowzati.archone.outbound.packing.domain.aggregate.PackingWork;
import com.flowzati.archone.outbound.packing.domain.valueobject.CartonRecord;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/** 包裝工作、箱子與箱子紀錄的記憶體版本；流程測試共用同一組，才看得到彼此寫入的資料。 */
public class InMemoryPackingStores {

    private final Map<UUID, PackingWork> works = new LinkedHashMap<>();
    private final Map<UUID, Carton> cartons = new LinkedHashMap<>();
    private final List<CartonRecord> records = new ArrayList<>();
    private final AtomicLong cartonSequence = new AtomicLong();

    public PackingWorkStore works() {
        return new PackingWorkStore() {
            @Override
            public Optional<PackingWork> findByShipmentId(UUID shipmentId) {
                return works.values().stream()
                        .filter(work -> work.shipmentId().equals(shipmentId))
                        .findFirst();
            }

            @Override
            public Optional<PackingWork> lockByShipmentId(UUID shipmentId) {
                return findByShipmentId(shipmentId);
            }

            @Override
            public void save(PackingWork packingWork) {
                works.put(packingWork.id(), packingWork);
            }
        };
    }

    public CartonStore cartons() {
        return new CartonStore() {
            @Override
            public List<String> nextCartonNos(int count) {
                List<String> cartonNos = new ArrayList<>();
                for (int index = 0; index < count; index++) {
                    cartonNos.add("CTN%010d".formatted(cartonSequence.incrementAndGet()));
                }
                return cartonNos;
            }

            @Override
            public Optional<Carton> findById(UUID cartonId) {
                return Optional.ofNullable(cartons.get(cartonId));
            }

            @Override
            public Optional<UUID> findShipmentIdByCartonNo(String cartonNo) {
                return cartons.values().stream()
                        .filter(carton -> carton.cartonNo().equals(cartonNo))
                        .map(Carton::shipmentId)
                        .findFirst();
            }

            @Override
            public List<Carton> findByShipmentId(UUID shipmentId) {
                return cartonsOf(shipmentId);
            }

            @Override
            public boolean existsByPackRequest(UUID shipmentId, UUID packRequestId) {
                return cartonsOf(shipmentId).stream()
                        .anyMatch(carton -> carton.packRequestId().equals(packRequestId));
            }

            @Override
            public boolean claimTrackingNo(UUID carrierId, String trackingNo, UUID shipmentId) {
                return cartons.values().stream()
                        .noneMatch(carton -> carton.isPacked()
                                && !carton.shipmentId().equals(shipmentId)
                                && carrierId.equals(carton.carrierId())
                                && trackingNo.equals(carton.trackingNo()));
            }

            @Override
            public List<String> findTrackingNosUsedByOtherShipments(UUID shipmentId) {
                return List.of();
            }

            @Override
            public void saveAll(List<Carton> saved) {
                saved.forEach(carton -> cartons.put(carton.id(), carton));
            }
        };
    }

    public CartonRecordStore records() {
        return new CartonRecordStore() {
            @Override
            public void saveAll(List<CartonRecord> cartonRecords) {
                records.addAll(cartonRecords);
            }

            @Override
            public List<CartonRecordView> findByCartonId(UUID cartonId) {
                throw new UnsupportedOperationException("Flow tests read the saved records directly");
            }
        };
    }

    /** 這張出貨單的所有箱子，含已移除與已取消的，依箱號排序。 */
    public List<Carton> cartonsOf(UUID shipmentId) {
        return cartons.values().stream()
                .filter(carton -> carton.shipmentId().equals(shipmentId))
                .sorted(Comparator.comparing(Carton::cartonNo))
                .toList();
    }

    public List<CartonRecord> recordsOf(UUID cartonId) {
        return records.stream()
                .filter(record -> record.cartonId().equals(cartonId))
                .toList();
    }
}
