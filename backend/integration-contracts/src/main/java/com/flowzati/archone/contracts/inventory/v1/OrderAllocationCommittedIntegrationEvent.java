package com.flowzati.archone.contracts.inventory.v1;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.flowzati.archone.messaging.events.IntegrationEvent;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** 整張訂單已決定從哪些儲位拿哪幾批，可以產生揀貨工作。 */
public final class OrderAllocationCommittedIntegrationEvent extends IntegrationEvent {

    public static final String EVENT_TYPE = "OrderAllocationCommittedIntegrationEvent";
    public static final int CONTRACT_VERSION = 1;

    private final UUID stockOperationId;
    private final UUID orderId;
    private final UUID ownerId;
    private final UUID facilityId;
    private final UUID stockOperationTypeId;
    private final UUID sourceLocationId;
    private final UUID destinationLocationId;
    private final List<AssignedMove> moves;
    private final Instant dispatchBy;
    private final int releasePriority;
    private final Instant assignedAt;
    private final UUID releaseId;

    @JsonCreator
    public OrderAllocationCommittedIntegrationEvent(
            @JsonProperty("eventId") UUID eventId,
            @JsonProperty("stockOperationId") UUID stockOperationId,
            @JsonProperty("orderId") UUID orderId,
            @JsonProperty("ownerId") UUID ownerId,
            @JsonProperty("facilityId") UUID facilityId,
            @JsonProperty("stockOperationTypeId") UUID stockOperationTypeId,
            @JsonProperty("sourceLocationId") UUID sourceLocationId,
            @JsonProperty("destinationLocationId") UUID destinationLocationId,
            @JsonProperty("moves") List<AssignedMove> moves,
            @JsonProperty("dispatchBy") Instant dispatchBy,
            @JsonProperty("releasePriority") int releasePriority,
            @JsonProperty("assignedAt") Instant assignedAt,
            @JsonProperty("releaseId") UUID releaseId) {
        super(eventId);
        if (stockOperationId == null
                || orderId == null
                || ownerId == null
                || facilityId == null
                || stockOperationTypeId == null
                || sourceLocationId == null
                || destinationLocationId == null
                || dispatchBy == null
                || assignedAt == null
                || moves == null
                || moves.isEmpty()) {
            throw new IllegalArgumentException("Order assignment requires operation, route and moves");
        }
        if (releasePriority < 0 || releasePriority > 100) {
            throw new IllegalArgumentException("Release priority must be between 0 and 100");
        }
        moves = List.copyOf(moves);
        HashSet<UUID> moveIds = new HashSet<>();
        if (moves.stream().anyMatch(move -> move == null || !moveIds.add(move.moveId()))) {
            throw new IllegalArgumentException("Order assignment requires unique non-null moves");
        }
        this.stockOperationId = stockOperationId;
        this.orderId = orderId;
        this.ownerId = ownerId;
        this.facilityId = facilityId;
        this.stockOperationTypeId = stockOperationTypeId;
        this.sourceLocationId = sourceLocationId;
        this.destinationLocationId = destinationLocationId;
        this.moves = moves;
        this.dispatchBy = dispatchBy;
        this.releasePriority = releasePriority;
        this.assignedAt = assignedAt;
        this.releaseId = releaseId;
    }

    public UUID getStockOperationId() {
        return stockOperationId;
    }

    public UUID getOrderId() {
        return orderId;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public UUID getFacilityId() {
        return facilityId;
    }

    public UUID getStockOperationTypeId() {
        return stockOperationTypeId;
    }

    public UUID getSourceLocationId() {
        return sourceLocationId;
    }

    public UUID getDestinationLocationId() {
        return destinationLocationId;
    }

    public List<AssignedMove> getMoves() {
        return moves;
    }

    public Instant getDispatchBy() {
        return dispatchBy;
    }

    public int getReleasePriority() {
        return releasePriority;
    }

    /**
     * 這份結果是為哪一次放行決定的，由要求指定儲位的一方提供，Inventory 原樣帶回。出貨單在這之後被收回或重新放行時，
     * 收到的一方可以用它認出過期的結果。升級前送出的事件沒有這一項。
     */
    public UUID getReleaseId() {
        return releaseId;
    }

    public Instant getAssignedAt() {
        return assignedAt;
    }

    /** 揀貨要去的儲位、要拿的效期與數量；同一筆搬運分散在多個儲位或多個效期時各一筆。 */
    public List<LocationPick> picksByLocation() {
        return moves.stream()
                .flatMap(move -> {
                    Map<List<Object>, LocationPick> picks = new LinkedHashMap<>();
                    move.batchPicks().forEach(pick -> {
                        UUID locationId = pick.locationId() == null ? sourceLocationId : pick.locationId();
                        picks.merge(
                                Arrays.asList(locationId, pick.expiryDate()),
                                new LocationPick(
                                        move.orderLineId(),
                                        move.moveId(),
                                        move.skuCode(),
                                        locationId,
                                        pick.quantity(),
                                        pick.expiryDate(),
                                        pick.mixedExpiry()),
                                LocationPick::plus);
                    });
                    return picks.values().stream();
                })
                .toList();
    }

    @Override
    public String eventType() {
        return EVENT_TYPE;
    }

    public record AssignedMove(
            UUID orderLineId, UUID moveId, String skuCode, int quantity, List<BatchPick> batchPicks) {

        @JsonCreator
        public AssignedMove(
                @JsonProperty("orderLineId") UUID orderLineId,
                @JsonProperty("moveId") UUID moveId,
                @JsonProperty("skuCode") String skuCode,
                @JsonProperty("quantity") int quantity,
                @JsonProperty("batchPicks") List<BatchPick> batchPicks) {
            if (orderLineId == null
                    || moveId == null
                    || skuCode == null
                    || skuCode.isBlank()
                    || quantity <= 0
                    || batchPicks == null
                    || batchPicks.isEmpty()) {
                throw new IllegalArgumentException("Assigned move requires source line, move, SKU and batch picks");
            }
            batchPicks = List.copyOf(batchPicks);
            int covered;
            try {
                covered = batchPicks.stream().mapToInt(BatchPick::quantity).reduce(0, Math::addExact);
            } catch (ArithmeticException overflow) {
                throw new IllegalArgumentException("Assigned batch-pick quantity exceeds integer range", overflow);
            }
            if (covered != quantity) {
                throw new IllegalArgumentException("Assigned batch picks must exactly cover the move");
            }
            this.orderLineId = orderLineId;
            this.moveId = moveId;
            this.skuCode = skuCode;
            this.quantity = quantity;
            this.batchPicks = batchPicks;
        }
    }

    /**
     * 到一個儲位拿一種效期的數量。
     *
     * @param expiryDate 沒有效期的商品為 {@code null}
     * @param mixedExpiry 這個儲位同一個商品還有別的效期，拿的時候要分辨
     */
    public record LocationPick(
            UUID orderLineId,
            UUID moveId,
            String skuCode,
            UUID locationId,
            int quantity,
            LocalDate expiryDate,
            boolean mixedExpiry) {

        private LocationPick plus(LocationPick other) {
            return new LocationPick(
                    orderLineId,
                    moveId,
                    skuCode,
                    locationId,
                    Math.addExact(quantity, other.quantity),
                    expiryDate,
                    mixedExpiry || other.mixedExpiry);
        }
    }

    /**
     * 從一批庫存取走的數量。
     *
     * @param locationId 該批所在的儲位；配貨還只看單一儲位時發布的事件沒有這個欄位，讀到 {@code null} 時改用
     *     事件的 {@code sourceLocationId}
     * @param expiryDate 該批的效期；沒有效期的商品為 {@code null}。揀貨帶上效期之前發布的事件沒有這個欄位
     * @param mixedExpiry 決定儲位的當下，這個儲位同一個商品還有別的效期，拿的時候要分辨。揀貨帶上效期之前發布的
     *     事件沒有這個欄位，視為 {@code false}
     */
    public record BatchPick(
            UUID stockQuantId, UUID locationId, int quantity, LocalDate expiryDate, boolean mixedExpiry) {

        public BatchPick {
            if (stockQuantId == null || quantity <= 0) {
                throw new IllegalArgumentException("Batch pick requires stock quant and positive quantity");
            }
        }

        /** 沒有效期的一批。 */
        public BatchPick(UUID stockQuantId, UUID locationId, int quantity) {
            this(stockQuantId, locationId, quantity, null, false);
        }

        @JsonCreator
        static BatchPick fromJson(
                @JsonProperty("stockQuantId") UUID stockQuantId,
                @JsonProperty("locationId") UUID locationId,
                @JsonProperty("quantity") int quantity,
                @JsonProperty("expiryDate") LocalDate expiryDate,
                @JsonProperty("mixedExpiry") Boolean mixedExpiry) {
            return new BatchPick(stockQuantId, locationId, quantity, expiryDate, Boolean.TRUE.equals(mixedExpiry));
        }
    }
}
