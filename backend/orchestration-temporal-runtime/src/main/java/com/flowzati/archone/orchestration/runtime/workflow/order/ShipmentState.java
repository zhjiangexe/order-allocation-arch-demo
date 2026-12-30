package com.flowzati.archone.orchestration.runtime.workflow.order;

import com.flowzati.archone.orchestration.contract.workflow.order.result.ShipmentTerminalStatus;
import java.time.Instant;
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
    private Instant releasedAt;
    private Instant handledReleaseAt;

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

    void recordReleased(UUID shipmentId, Instant occurredAt) {
        if (canAcceptTerminalFor(shipmentId) && (releasedAt == null || occurredAt.isAfter(releasedAt))) {
            releasedAt = occurredAt;
        }
    }

    /** 有一次放行還沒處理；重送的放行 Signal 不算新的放行。 */
    boolean hasPendingRelease() {
        return createdShipmentId != null
                && releasedAt != null
                && (handledReleaseAt == null || releasedAt.isAfter(handledReleaseAt));
    }

    void markReleaseHandled() {
        handledReleaseAt = releasedAt;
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
