package com.flowzati.archone.orchestration.runtime.workflow.order;

import com.flowzati.archone.orchestration.contract.workflow.order.result.ShipmentTerminalStatus;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Workflow 已觀察到的 Shipment 身分與終態，用於關聯 Activity 回應與 Signal。
 *
 * <p>{@code createdShipmentId} 是 CreateShipment Activity 回傳的權威身分；terminal outcome 是稍後由
 * Outbound Integration Event 映射而來的業務事實。Signal 可能在 Activity response 前抵達，因此 outcome
 * 可以先暫存，但 Activity 回傳後必須屬於同一個 Shipment。
 *
 * <p>在同一物件內累積事實；更新前完成身分與衝突檢查，不覆寫已接受的 terminal outcome。
 */
final class ShipmentState {

    private UUID createdShipmentId;
    private ShipmentTerminalOutcome terminalOutcome;
    private final List<Release> releases = new ArrayList<>();
    private final List<Unrelease> unreleases = new ArrayList<>();
    private int handledReleases;
    private Instant ignoredReleasesBefore = Instant.MIN;

    /** @param waveId 這一次放行的識別碼；升級前送出的 Signal 沒有，是 {@code null} */
    record Release(UUID waveId, Instant releasedAt) {}

    private record Unrelease(UUID waveId, Instant unreleasedAt) {}

    ShipmentTerminalOutcome terminalOutcome() {
        return terminalOutcome;
    }

    void recordCreated(UUID shipmentId) {
        if (terminalOutcome != null && !terminalOutcome.shipmentId().equals(shipmentId)) {
            throw WorkflowFailures.invariantViolation(
                    "Shipment terminal fact arrived for a different Shipment before creation completed");
        }
        createdShipmentId = shipmentId;
    }

    /** 重送的放行 Signal 不算新的放行：波次相同，或沒有波次而時間沒有比上一次晚。 */
    void recordReleased(UUID shipmentId, UUID waveId, Instant occurredAt) {
        if (!canAcceptTerminalFor(shipmentId)) {
            return;
        }
        boolean repeated = waveId != null
                ? releases.stream().anyMatch(release -> waveId.equals(release.waveId()))
                : !releases.isEmpty() && !occurredAt.isAfter(releases.getLast().releasedAt());
        if (!repeated) {
            releases.add(new Release(waveId, occurredAt));
        }
    }

    void recordUnreleased(UUID shipmentId, UUID waveId, Instant occurredAt) {
        if (canAcceptTerminalFor(shipmentId)
                && unreleases.stream().noneMatch(unrelease -> unrelease.waveId().equals(waveId))) {
            unreleases.add(new Unrelease(waveId, occurredAt));
        }
    }

    /** 貨不夠而停下來的出貨單，重新保留以後才能再放行；更早的放行 Signal 晚到時不算。 */
    void ignoreReleasesBefore(Instant reservedAt) {
        ignoredReleasesBefore = reservedAt;
    }

    /** 有一次放行還沒處理，而且沒有在處理前就被收回。 */
    boolean hasPendingRelease() {
        return createdShipmentId != null && pendingReleaseIndex() >= 0;
    }

    /** 取出下一次要處理的放行；在這之前就被收回的放行一併略過。 */
    Release takePendingRelease() {
        int index = pendingReleaseIndex();
        if (index < 0) {
            throw WorkflowFailures.invariantViolation("No Shipment release is waiting to be handled");
        }
        handledReleases = index + 1;
        return releases.get(index);
    }

    /** 這一次放行是否已被收回。升級前的放行沒有波次，改用時間判斷。 */
    boolean isUnreleased(Release release) {
        return unreleases.stream()
                .anyMatch(unrelease -> release.waveId() != null
                        ? release.waveId().equals(unrelease.waveId())
                        : unrelease.unreleasedAt().isAfter(release.releasedAt()));
    }

    private int pendingReleaseIndex() {
        for (int index = handledReleases; index < releases.size(); index++) {
            Release release = releases.get(index);
            if (!release.releasedAt().isBefore(ignoredReleasesBefore) && !isUnreleased(release)) {
                return index;
            }
        }
        return -1;
    }

    void recordCancelled(UUID shipmentId, Instant cancelledAt) {
        if (!canAcceptTerminalFor(shipmentId)) {
            return;
        }
        recordTerminal(new ShipmentTerminalOutcome(shipmentId, ShipmentTerminalStatus.CANCELLED, cancelledAt));
    }

    void recordHandover(UUID shipmentId, Instant handedOverAt) {
        if (!canAcceptTerminalFor(shipmentId)) {
            return;
        }
        recordTerminal(new ShipmentTerminalOutcome(shipmentId, ShipmentTerminalStatus.HANDED_OVER, handedOverAt));
    }

    /** 已知權威身分後忽略其他 Shipment；身分尚未回傳時允許先暫存同 Order 的 terminal Signal。 */
    boolean canAcceptTerminalFor(UUID shipmentId) {
        return createdShipmentId == null || createdShipmentId.equals(shipmentId);
    }

    /** 終態已與 Activity 回傳的 Shipment 身分完成關聯；只有提前暫存的 terminal outcome 時仍為 false。 */
    private boolean hasTerminal() {
        return createdShipmentId != null && terminalOutcome != null;
    }

    boolean hasHandover() {
        return hasTerminal() && terminalOutcome.status() == ShipmentTerminalStatus.HANDED_OVER;
    }

    boolean hasCancellation() {
        return hasTerminal() && terminalOutcome.status() == ShipmentTerminalStatus.CANCELLED;
    }

    UUID shipmentIdOrNull() {
        return createdShipmentId;
    }

    ShipmentTerminalStatus terminalStatusOrNull() {
        return hasTerminal() ? terminalOutcome.status() : null;
    }

    Instant terminalAtOrNull() {
        return hasTerminal() ? terminalOutcome.occurredAt() : null;
    }

    private void recordTerminal(ShipmentTerminalOutcome reportedOutcome) {
        if (terminalOutcome != null) {
            if (terminalOutcome.equals(reportedOutcome)) {
                return;
            }
            throw WorkflowFailures.invariantViolation("Shipment emitted conflicting terminal facts");
        }
        terminalOutcome = reportedOutcome;
    }
}
