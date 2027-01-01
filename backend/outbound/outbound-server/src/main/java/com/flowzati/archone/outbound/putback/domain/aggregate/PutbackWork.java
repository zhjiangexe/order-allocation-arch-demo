package com.flowzati.archone.outbound.putback.domain.aggregate;

import com.flowzati.archone.foundation.error.DomainConflictException;
import com.flowzati.archone.foundation.error.DomainRuleViolationException;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.outbound.putback.domain.entity.PutbackLine;
import com.flowzati.archone.outbound.putback.domain.enums.PutbackErrorCode;
import com.flowzati.archone.outbound.putback.domain.enums.PutbackRecordType;
import com.flowzati.archone.outbound.putback.domain.enums.PutbackWorkStatus;
import com.flowzati.archone.outbound.putback.domain.valueobject.FoundGoods;
import com.flowzati.archone.outbound.putback.domain.valueobject.PutbackRecord;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * 一張取消的出貨單已經拿了貨：先找到貨，再一筆一筆放回儲位。
 *
 * <p>找到的比揀走的少、或有貨放不回去時，差額留在紀錄裡等複查，不擋住其他貨放回去。
 */
public class PutbackWork {

    private final UUID id;
    private final UUID shipmentId;
    private final Instant createdAt;
    private final List<PutbackLine> lines;
    private PutbackWorkStatus status;

    private PutbackWork(
            UUID id, UUID shipmentId, Instant createdAt, List<PutbackLine> lines, PutbackWorkStatus status) {
        if (id == null || shipmentId == null || createdAt == null || status == null) {
            throw new IllegalArgumentException("Putback work requires an ID, a shipment, a time and a status");
        }
        if (lines == null || lines.isEmpty()) {
            throw new IllegalArgumentException("Putback work requires picked goods");
        }
        this.id = id;
        this.shipmentId = shipmentId;
        this.createdAt = createdAt;
        this.lines = List.copyOf(lines);
        this.status = status;
    }

    public static PutbackWork start(UUID id, UUID shipmentId, List<PutbackLine> lines, Instant createdAt) {
        return new PutbackWork(id, shipmentId, createdAt, lines, PutbackWorkStatus.FINDING);
    }

    public static PutbackWork rehydrate(
            UUID id, UUID shipmentId, Instant createdAt, List<PutbackLine> lines, PutbackWorkStatus status) {
        return new PutbackWork(id, shipmentId, createdAt, lines, status);
    }

    /**
     * 回報每一筆各找到幾件；必須一次說完整張單。
     *
     * @return 每一筆一個紀錄；同樣的數量重送時是空的
     */
    public List<PutbackRecord> confirmFound(List<FoundGoods> foundGoods, UUID userId, Instant foundAt) {
        Map<UUID, FoundGoods> foundByPickTask = new HashMap<>();
        for (FoundGoods found : foundGoods) {
            if (foundByPickTask.put(found.pickTaskId(), found) != null) {
                throw new IllegalArgumentException("Each pick task can be reported only once");
            }
        }
        if (foundByPickTask.size() != lines.size()
                || lines.stream().anyMatch(line -> !foundByPickTask.containsKey(line.pickTaskId()))) {
            throw new IllegalArgumentException("Report what was found for every picked line of the work: " + id);
        }
        if (status != PutbackWorkStatus.FINDING) {
            boolean sameQuantities = lines.stream()
                    .allMatch(line -> Objects.equals(
                            line.foundQuantity(),
                            foundByPickTask.get(line.pickTaskId()).quantity()));
            if (!sameQuantities) {
                throw new DomainConflictException(
                        PutbackErrorCode.ALREADY_FOUND, "The goods were already reported as found: " + id);
            }
            return List.of();
        }
        List<PutbackRecord> records = new ArrayList<>();
        for (PutbackLine line : lines) {
            FoundGoods found = foundByPickTask.get(line.pickTaskId());
            line.find(found.quantity(), found.reason());
            records.add(new PutbackRecord(
                    IdGenerator.nextId(),
                    line.pickTaskId(),
                    PutbackRecordType.FOUND,
                    found.quantity(),
                    null,
                    found.reason(),
                    null,
                    foundAt,
                    userId));
        }
        status = PutbackWorkStatus.PUTTING_BACK;
        completeWhenNothingRemains();
        return records;
    }

    /**
     * 把一部分貨放回儲位；可以分好幾次、放到不同的儲位。
     *
     * @param scannedSkuCode 掃到的商品；掃不了時為 {@code null}，並在紀錄裡寫原因
     */
    public void putBack(PutbackRecord putback, String scannedSkuCode) {
        PutbackLine line = requirePuttingBack(putback.pickTaskId());
        if (scannedSkuCode == null && putback.unscannableReason() == null) {
            throw new DomainRuleViolationException(
                    PutbackErrorCode.SCAN_REQUIRED,
                    "Scan the SKU, or state why it cannot be scanned: " + putback.pickTaskId());
        }
        if (scannedSkuCode != null && !scannedSkuCode.equals(line.skuCode())) {
            throw new DomainRuleViolationException(
                    PutbackErrorCode.WRONG_SKU,
                    "Scanned SKU is not the one waiting for putback: " + putback.pickTaskId());
        }
        line.putBack(putback.quantity());
        completeWhenNothingRemains();
    }

    /** 回報放不回去的數量，例如搬回來才發現壞了。 */
    public void leaveUnreturned(PutbackRecord unreturned) {
        if (unreturned.reason() == null) {
            throw new DomainRuleViolationException(
                    PutbackErrorCode.REASON_REQUIRED,
                    "State why the goods cannot be put back: " + unreturned.pickTaskId());
        }
        requirePuttingBack(unreturned.pickTaskId()).leaveUnreturned(unreturned.quantity());
        completeWhenNothingRemains();
    }

    private PutbackLine requirePuttingBack(UUID pickTaskId) {
        PutbackLine line = findLine(pickTaskId)
                .orElseThrow(() ->
                        new IllegalArgumentException("Pick task does not belong to the putback work: " + pickTaskId));
        if (status == PutbackWorkStatus.FINDING) {
            throw new DomainConflictException(
                    PutbackErrorCode.GOODS_NOT_FOUND_YET, "Report the goods as found before putting them back: " + id);
        }
        return line;
    }

    private void completeWhenNothingRemains() {
        if (lines.stream().allMatch(line -> line.remainingQuantity() == 0)) {
            status = PutbackWorkStatus.COMPLETED;
        }
    }

    public Optional<PutbackLine> findLine(UUID pickTaskId) {
        return lines.stream()
                .filter(line -> line.pickTaskId().equals(pickTaskId))
                .findFirst();
    }

    public boolean isCompleted() {
        return status == PutbackWorkStatus.COMPLETED;
    }

    public UUID id() {
        return id;
    }

    public UUID shipmentId() {
        return shipmentId;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public List<PutbackLine> lines() {
        return lines;
    }

    public PutbackWorkStatus status() {
        return status;
    }
}
