-- 取消流程：一張訂單的取消要經過出貨與訂單兩個模組，這裡記錄目前在等誰、各自的結果。

CREATE TABLE cancellation_processes (
    request_id UUID NOT NULL,
    order_id UUID NOT NULL,
    requested_at TIMESTAMPTZ NOT NULL,
    reason VARCHAR(512) NOT NULL,
    state VARCHAR(32) NOT NULL,
    created_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP NOT NULL,
    outbound_outcome VARCHAR(32),
    ordering_outcome VARCHAR(32),
    CONSTRAINT ck_cancellation_ordering_outcome CHECK (
        ordering_outcome IS NULL OR ordering_outcome IN ('SUCCEEDED', 'REJECTED')),
    CONSTRAINT ck_cancellation_outbound_outcome CHECK (
        outbound_outcome IS NULL OR outbound_outcome IN ('SHIPMENT_CANCELLED', 'NO_SHIPMENT', 'REJECTED', 'MULTIPLE_SHIPMENTS')),
    CONSTRAINT ck_cancellation_process_state CHECK (
        state IN ('WAITING_OUTBOUND', 'WAITING_ORDERING', 'COMPLETED', 'REJECTED', 'CONFLICT')),
    CONSTRAINT cancellation_processes_pkey PRIMARY KEY (request_id)
);

CREATE UNIQUE INDEX ux_cancellation_process_active_order
    ON cancellation_processes (order_id)
    WHERE state IN ('WAITING_OUTBOUND', 'WAITING_ORDERING');
