package com.flowzati.archone.inbound.infrastructure.persistence.jpa.store;

import com.flowzati.archone.foundation.access.AccessibleOwners;
import com.flowzati.archone.foundation.error.ApplicationRuleViolationException;
import com.flowzati.archone.inbound.application.enums.InboundApplicationErrorCode;
import com.flowzati.archone.inbound.application.enums.InboundOrderFilter;
import com.flowzati.archone.inbound.application.store.InboundOrderStore;
import com.flowzati.archone.inbound.domain.aggregate.InboundOrder;
import com.flowzati.archone.inbound.domain.enums.PutawayStatus;
import com.flowzati.archone.inbound.domain.valueobject.InboundOrderRecord;
import com.flowzati.archone.inbound.infrastructure.persistence.jpa.mapper.InboundOrderMapper;
import com.flowzati.archone.inbound.infrastructure.persistence.jpa.repository.JpaInboundOrderRecordRepository;
import com.flowzati.archone.inbound.infrastructure.persistence.jpa.repository.JpaInboundOrderRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class InboundOrderStoreAdapter implements InboundOrderStore {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt", "id");
    private static final Sort EARLIEST_ARRIVAL_FIRST = Sort.by("expectedArrivalDate", "createdAt", "id");

    /** 任何單號都包含空字串；不用 null，因為資料庫無法判斷它的型別。 */
    private static final String ANY_ORDER_NO = "";

    /** 商品是否有效期由商品主檔決定，資料庫在寫入上架時檢查。 */
    private static final String EXPIRY_DATE_CONSTRAINT = "ck_expiry_date_matches_product";

    private final JpaInboundOrderRepository repository;
    private final JpaInboundOrderRecordRepository recordRepository;

    public InboundOrderStoreAdapter(
            JpaInboundOrderRepository repository, JpaInboundOrderRecordRepository recordRepository) {
        this.repository = repository;
        this.recordRepository = recordRepository;
    }

    @Override
    @Transactional
    public void save(InboundOrder order) {
        // 紀錄的編號由資料庫產生，會立刻寫入；入庫單必須先寫入，外鍵才成立。
        try {
            repository.saveAndFlush(InboundOrderMapper.toEntity(order));
        } catch (DataIntegrityViolationException exception) {
            if (String.valueOf(exception.getMostSpecificCause().getMessage()).contains(EXPIRY_DATE_CONSTRAINT)) {
                throw new ApplicationRuleViolationException(
                        InboundApplicationErrorCode.EXPIRY_DATE_MISMATCH,
                        "An expiry date is required only for products that have one");
            }
            throw exception;
        }
        recordRepository.saveAll(order.takeNewRecords().stream()
                .map(record -> InboundOrderMapper.toEntity(order.id(), record))
                .toList());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<InboundOrder> findById(UUID inboundOrderId) {
        return repository.findById(inboundOrderId).map(InboundOrderMapper::toDomain);
    }

    @Override
    @Transactional
    public Optional<InboundOrder> findByIdForUpdate(UUID inboundOrderId) {
        return repository.findLockedById(inboundOrderId).map(InboundOrderMapper::toDomain);
    }

    @Override
    public boolean existsArrival(UUID arrivalId) {
        return repository.existsArrival(arrivalId);
    }

    @Override
    public boolean existsPutaway(UUID putawayId) {
        return repository.existsPutaway(putawayId);
    }

    @Override
    public Optional<UUID> findIdByPutawayId(UUID putawayId) {
        return repository.findIdByPutawayId(putawayId);
    }

    @Override
    public List<UUID> findPutawayIdsUpdatingStockSince(Instant startedAtOrBefore) {
        return repository.findPutawayIds(PutawayStatus.STOCK_UPDATING, startedAtOrBefore);
    }

    @Override
    public boolean existsByExternalOrderNo(UUID ownerId, String externalOrderNo) {
        return repository.existsByOwnerIdAndExternalOrderNo(ownerId, externalOrderNo);
    }

    @Override
    @Transactional(readOnly = true)
    public List<InboundOrder> findMatching(
            AccessibleOwners owners, String externalOrderNo, InboundOrderFilter filter, LocalDate today, int limit) {
        boolean finishedOrAny = filter == null || filter == InboundOrderFilter.FINISHED;
        return repository
                .findMatching(
                        owners.unrestricted(),
                        owners.ownerIds(),
                        externalOrderNo == null ? ANY_ORDER_NO : externalOrderNo,
                        filter == null ? null : filter.name(),
                        today,
                        finishedOrAny ? NEWEST_FIRST : EARLIEST_ARRIVAL_FIRST,
                        Limit.of(limit))
                .stream()
                .map(InboundOrderMapper::toDomain)
                .toList();
    }

    @Override
    public long findCount(AccessibleOwners owners, InboundOrderFilter filter, LocalDate today) {
        return repository.countMatching(owners.unrestricted(), owners.ownerIds(), ANY_ORDER_NO, filter.name(), today);
    }

    @Override
    @Transactional(readOnly = true)
    public List<InboundOrderRecord> findRecords(UUID inboundOrderId) {
        return recordRepository.findByInboundOrderIdOrderById(inboundOrderId).stream()
                .map(InboundOrderMapper::toDomain)
                .toList();
    }
}
