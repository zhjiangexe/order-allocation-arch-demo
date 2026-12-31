package com.flowzati.archone.outbound.picking.domain.aggregate;

import com.flowzati.archone.foundation.error.DomainConflictException;
import com.flowzati.archone.outbound.picking.domain.entity.PickTask;
import com.flowzati.archone.outbound.picking.domain.enums.PickTaskStatus;
import com.flowzati.archone.outbound.picking.domain.enums.PickingErrorCode;
import com.flowzati.archone.outbound.picking.domain.enums.PickingWorkStatus;
import com.flowzati.archone.outbound.picking.domain.valueobject.PickConfirmation;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** 儲位決定後交給現場執行的 picking aggregate；第一版一張 Shipment 對一個 PickingWork。 */
public class PickingWork {

    private final UUID id;
    private final UUID shipmentId;
    private final List<PickTask> pickTasks;
    private PickingWorkStatus status;
    private UUID pickerId;
    private Instant startedAt;

    public PickingWork(UUID id, UUID shipmentId, List<PickTask> pickTasks) {
        if (id == null || shipmentId == null) {
            throw new IllegalArgumentException("Picking work requires work and Shipment IDs");
        }
        if (pickTasks == null || pickTasks.isEmpty()) {
            throw new IllegalArgumentException("Picking work requires PickTasks");
        }
        requireUniqueTaskIds(pickTasks);
        this.id = id;
        this.shipmentId = shipmentId;
        this.pickTasks = List.copyOf(pickTasks);
        status = PickingWorkStatus.OPEN;
    }

    public static PickingWork rehydrate(
            UUID id,
            UUID shipmentId,
            List<PickTask> pickTasks,
            PickingWorkStatus status,
            UUID pickerId,
            Instant startedAt) {
        PickingWork work = new PickingWork(id, shipmentId, pickTasks);
        if (status == null) {
            throw new IllegalArgumentException("Persisted PickingWork status is required");
        }
        if (status == PickingWorkStatus.OPEN && startedAt != null) {
            throw new IllegalArgumentException("An unstarted PickingWork cannot have a start time");
        }
        if (pickerId != null && startedAt == null) {
            throw new IllegalArgumentException("A PickingWork held by a picker must have a start time");
        }
        work.status = status;
        work.pickerId = pickerId;
        work.startedAt = startedAt;
        return work;
    }

    /**
     * 由一個人（或系統）開始揀這張工作。
     *
     * @param pickerId 開始的人；系統或沒有登入功能的部署為 {@code null}
     * @return 是否由這次呼叫開始；同一個人重送時為 {@code false}
     */
    public boolean start(UUID pickerId, Instant startedAt) {
        if (startedAt == null) {
            throw new IllegalArgumentException("Picking start time is required");
        }
        if (status == PickingWorkStatus.OPEN) {
            this.pickerId = pickerId;
            this.startedAt = startedAt;
            status = PickingWorkStatus.IN_PROGRESS;
            return true;
        }
        requireInProgress();
        requireHeldBy(pickerId);
        return false;
    }

    /**
     * 換人接手還沒揀完的工作；已確認的任務留著原本確認的人。
     *
     * @return 是否由這次呼叫換人；本來就在這個人手上時為 {@code false}
     */
    public boolean takeOver(UUID pickerId) {
        requireInProgress();
        if (isHeldBy(pickerId)) {
            return false;
        }
        this.pickerId = pickerId;
        return true;
    }

    public PickTask confirmPick(UUID pickTaskId, PickConfirmation confirmation) {
        PickTask task = requiredTask(pickTaskId);
        if (task.status() == PickTaskStatus.PICKED || task.status() == PickTaskStatus.SHORT_PICKED) {
            return task;
        }
        requireInProgress();
        requireHeldBy(confirmation.pickedBy());
        task.confirm(confirmation);
        refreshStatus();
        return task;
    }

    public void cancel() {
        if (status == PickingWorkStatus.CANCELLED) {
            return;
        }
        if (status != PickingWorkStatus.OPEN) {
            throw new IllegalStateException("Started PickingWork requires physical recovery");
        }
        pickTasks.forEach(PickTask::cancel);
        status = PickingWorkStatus.CANCELLED;
    }

    /** 實體 putback／recovery 已由現場完成；保留已確認 task 的歷史，只取消尚未開始的 task。 */
    public void completeCancellationRecovery() {
        if (status == PickingWorkStatus.CANCELLED) {
            return;
        }
        pickTasks.stream()
                .filter(task -> task.status() == PickTaskStatus.PENDING)
                .forEach(PickTask::cancel);
        status = PickingWorkStatus.CANCELLED;
    }

    /** 儲位已決定、還沒有人開始揀。 */
    public boolean isUnstarted() {
        return status == PickingWorkStatus.OPEN;
    }

    public boolean isTerminal() {
        return status == PickingWorkStatus.COMPLETED || status == PickingWorkStatus.CANCELLED;
    }

    public boolean isHeldBy(UUID pickerId) {
        return Objects.equals(this.pickerId, pickerId);
    }

    private void requireInProgress() {
        if (status == PickingWorkStatus.OPEN) {
            throw new DomainConflictException(PickingErrorCode.NOT_STARTED, "PickingWork has not been started: " + id);
        }
        if (isTerminal()) {
            throw new DomainConflictException(
                    PickingErrorCode.CLOSED, "PickingWork no longer accepts picks, was " + status + ": " + id);
        }
    }

    private void requireHeldBy(UUID pickerId) {
        if (!isHeldBy(pickerId)) {
            throw new DomainConflictException(
                    PickingErrorCode.HELD_BY_ANOTHER_PICKER, "PickingWork is held by another picker: " + id);
        }
    }

    private PickTask requiredTask(UUID pickTaskId) {
        return pickTasks.stream()
                .filter(candidate -> candidate.id().equals(pickTaskId))
                .findFirst()
                .orElseThrow(
                        () -> new IllegalArgumentException("Pick task does not belong to PickingWork: " + pickTaskId));
    }

    private void refreshStatus() {
        if (pickTasks.stream().allMatch(task -> task.status() == PickTaskStatus.PICKED)) {
            status = PickingWorkStatus.COMPLETED;
        } else if (pickTasks.stream().anyMatch(task -> task.status() == PickTaskStatus.SHORT_PICKED)) {
            status = PickingWorkStatus.EXCEPTION;
        } else {
            status = PickingWorkStatus.IN_PROGRESS;
        }
    }

    private static void requireUniqueTaskIds(List<PickTask> pickTasks) {
        Set<UUID> taskIds = new HashSet<>();
        if (pickTasks.stream().anyMatch(task -> task == null || !taskIds.add(task.id()))) {
            throw new IllegalArgumentException("PickingWork cannot contain null or duplicate PickTasks");
        }
    }

    public UUID id() {
        return id;
    }

    public UUID shipmentId() {
        return shipmentId;
    }

    public List<PickTask> pickTasks() {
        return pickTasks;
    }

    public PickingWorkStatus status() {
        return status;
    }

    /** 現在由誰揀；還沒開始、系統揀的或沒有登入功能的部署為 {@code null}。 */
    public UUID pickerId() {
        return pickerId;
    }

    /** 開始揀的時間；還沒開始為 {@code null}。 */
    public Instant startedAt() {
        return startedAt;
    }
}
