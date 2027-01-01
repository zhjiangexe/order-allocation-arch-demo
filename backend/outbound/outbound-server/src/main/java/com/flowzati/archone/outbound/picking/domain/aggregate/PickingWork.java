package com.flowzati.archone.outbound.picking.domain.aggregate;

import com.flowzati.archone.foundation.error.DomainConflictException;
import com.flowzati.archone.foundation.error.DomainRuleViolationException;
import com.flowzati.archone.outbound.picking.domain.entity.PickTask;
import com.flowzati.archone.outbound.picking.domain.enums.PickTaskStatus;
import com.flowzati.archone.outbound.picking.domain.enums.PickingErrorCode;
import com.flowzati.archone.outbound.picking.domain.enums.PickingWorkStatus;
import com.flowzati.archone.outbound.picking.domain.valueobject.PickConfirmation;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** 儲位決定後交給現場執行的 picking aggregate；第一版一張 Shipment 對一個 PickingWork。 */
public class PickingWork {

    private static final int MAX_HOLDING_PLACE_LENGTH = 128;

    private final UUID id;
    private final UUID shipmentId;
    private final List<PickTask> pickTasks;
    private PickingWorkStatus status;
    private UUID pickerId;
    private Instant startedAt;
    private String holdingPlace;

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
        this.pickTasks = new ArrayList<>(pickTasks);
        status = PickingWorkStatus.OPEN;
    }

    public static PickingWork rehydrate(
            UUID id,
            UUID shipmentId,
            List<PickTask> pickTasks,
            PickingWorkStatus status,
            UUID pickerId,
            Instant startedAt,
            String holdingPlace) {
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
        work.holdingPlace = holdingPlace;
        return work;
    }

    /**
     * 由一個人（或系統）開始揀這張工作，或接著揀補到貨的工作。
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
        if (isReadyToResume()) {
            this.pickerId = pickerId;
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

    /**
     * 缺的數量改從別的儲位拿。停下來的工作仍然停著，等下一個人領。
     *
     * @return 是否由這次呼叫改派；重送或已經取消時為 {@code false}
     */
    public boolean reassignShortage(UUID pickTaskId, List<PickTask> replacements) {
        PickTask shortTask = requiredTask(pickTaskId);
        int replaced =
                replacements.stream().mapToInt(PickTask::requestedQuantity).sum();
        if (replaced != shortTask.shortQuantity()) {
            throw new IllegalArgumentException("Replacement picks must cover the short quantity: " + pickTaskId);
        }
        if (isTerminal() || !shortTask.markShortageReassigned()) {
            return false;
        }
        pickTasks.addAll(replacements);
        requireUniqueTaskIds(pickTasks);
        return true;
    }

    /** @return 是否由這次呼叫改變；重送、已改派或已經取消時為 {@code false} */
    public boolean markWaitingForStock(UUID pickTaskId) {
        PickTask shortTask = requiredTask(pickTaskId);
        return !isTerminal() && shortTask.markWaitingForStock();
    }

    /**
     * 只剩缺的數量時停下來，讓揀貨的人去做下一張。
     *
     * @param holdingPlace 已揀的貨放在哪裡；一件都沒拿到時可以不填
     * @return 是否由這次呼叫停下；已經停下時為 {@code false}
     */
    public boolean pause(UUID pickerId, String holdingPlace) {
        if (status == PickingWorkStatus.PAUSED) {
            return false;
        }
        requireInProgress();
        requireHeldBy(pickerId);
        if (hasPendingTask()) {
            throw new DomainConflictException(
                    PickingErrorCode.PICKS_REMAINING, "PickingWork still has goods to pick: " + id);
        }
        String place = holdingPlace == null || holdingPlace.isBlank() ? null : holdingPlace.strip();
        if (place == null && pickTasks.stream().anyMatch(task -> task.pickedQuantity() > 0)) {
            throw new DomainRuleViolationException(
                    PickingErrorCode.HOLDING_PLACE_REQUIRED, "State where the picked goods are held: " + id);
        }
        if (place != null && place.length() > MAX_HOLDING_PLACE_LENGTH) {
            throw new IllegalArgumentException(
                    "The holding place must not exceed " + MAX_HOLDING_PLACE_LENGTH + " characters");
        }
        this.holdingPlace = place;
        this.pickerId = null;
        status = PickingWorkStatus.PAUSED;
        return true;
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

    /** 訂單取消，現場停下：還沒拿的不用再拿，已經拿的留著紀錄，之後要放回儲位。 */
    public void stopForCancellation() {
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

    /** 停下來的工作補到貨了，可以再領。 */
    private boolean isReadyToResume() {
        return status == PickingWorkStatus.PAUSED && hasPendingTask();
    }

    private boolean hasPendingTask() {
        return pickTasks.stream().anyMatch(task -> task.status() == PickTaskStatus.PENDING);
    }

    private void requireInProgress() {
        if (status == PickingWorkStatus.OPEN) {
            throw new DomainConflictException(PickingErrorCode.NOT_STARTED, "PickingWork has not been started: " + id);
        }
        if (status == PickingWorkStatus.PAUSED) {
            throw new DomainConflictException(
                    PickingErrorCode.PAUSED, "PickingWork is paused until the missing goods arrive: " + id);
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
        if (!hasPendingTask() && pickTasks.stream().noneMatch(PickTask::hasOpenShortage)) {
            status = PickingWorkStatus.COMPLETED;
            holdingPlace = null;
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
        return List.copyOf(pickTasks);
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

    /** 缺貨停下來時，已揀的貨放在哪裡；沒有停過、沒有拿到貨或已經揀完為 {@code null}。 */
    public String holdingPlace() {
        return holdingPlace;
    }
}
