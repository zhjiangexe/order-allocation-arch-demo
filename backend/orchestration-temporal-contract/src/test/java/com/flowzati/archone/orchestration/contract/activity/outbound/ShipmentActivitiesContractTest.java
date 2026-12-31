package com.flowzati.archone.orchestration.contract.activity.outbound;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowzati.archone.orchestration.contract.activity.inventory.AssignedStockMove;
import com.flowzati.archone.orchestration.contract.workflow.order.invocation.ReservedStockMove;
import com.flowzati.archone.orchestration.contract.workflow.order.invocation.StockReservedInput;
import com.google.protobuf.ByteString;
import io.temporal.activity.ActivityMethod;
import io.temporal.api.common.v1.Payload;
import io.temporal.common.converter.DefaultDataConverter;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ShipmentActivitiesContractTest {

    @Test
    void keepsCancellationActivityTypeAndReadsAnAbsentLegacyVoidResult() throws Exception {
        var method =
                ShipmentActivities.class.getMethod("requestShipmentCancellation", CancelShipmentActivityInput.class);
        assertThat(method.getAnnotation(ActivityMethod.class).name()).isEqualTo("CancelWmsShipment");
        assertThat(DefaultDataConverter.STANDARD_INSTANCE.fromPayloads(
                        0, Optional.empty(), CancelShipmentActivityStatus.class, CancelShipmentActivityStatus.class))
                .isNull();
    }

    private static final UUID ID = UUID.fromString("00000000-0000-7000-8000-000000000001");
    private static final String INPUT_JSON = """
            {
              "processId": "process-1",
              "reservation": {
                "stockOperationId": "%1$s",
                "orderId": "%1$s",
                "ownerId": "%1$s",
                "facilityId": "%1$s",
                "moves": [{
                  "orderLineId": "%1$s",
                  "moveId": "%1$s",
                  "skuCode": "SKU-1",
                  "quantity": 3
                }],
                "dispatchBy": "2026-08-24T12:00:00Z",
                "releasePriority": 80,
                "reservedAt": "2026-08-24T10:00:00Z"
              }
            }
            """.formatted(ID);

    @Test
    void keepsTheExistingActivityTypeAfterRenamingTheJavaMethod() throws Exception {
        var method = ShipmentActivities.class.getMethod("releaseToWarehouse", ReleaseToWarehouseActivityInput.class);

        assertThat(method.getAnnotation(ActivityMethod.class).name()).isEqualTo("CreateWmsShipment");
        assertThat(method.getReturnType()).isEqualTo(ReleaseToWarehouseActivityResult.class);
    }

    @Test
    void readsAndWritesTheShipmentCreationInputPayload() throws Exception {
        ReleaseToWarehouseActivityInput input = DefaultDataConverter.STANDARD_INSTANCE.fromPayload(
                jsonPayload(INPUT_JSON), ReleaseToWarehouseActivityInput.class, ReleaseToWarehouseActivityInput.class);

        assertThat(input)
                .isEqualTo(new ReleaseToWarehouseActivityInput(
                        "process-1",
                        new StockReservedInput(
                                ID,
                                ID,
                                ID,
                                ID,
                                List.of(new ReservedStockMove(ID, ID, "SKU-1", 3)),
                                Instant.parse("2026-08-24T12:00:00Z"),
                                80,
                                Instant.parse("2026-08-24T10:00:00Z"))));
        assertSerializedJson(input, INPUT_JSON);
    }

    @Test
    void readsAndWritesTheExistingShipmentCreationResultPayload() throws Exception {
        String legacyJson = "{\"shipmentId\":\"" + ID + "\"}";
        ReleaseToWarehouseActivityResult result = DefaultDataConverter.STANDARD_INSTANCE.fromPayload(
                jsonPayload(legacyJson),
                ReleaseToWarehouseActivityResult.class,
                ReleaseToWarehouseActivityResult.class);

        assertThat(result).isEqualTo(new ReleaseToWarehouseActivityResult(ID));
        assertSerializedJson(result, legacyJson);
    }

    @Test
    void readsPickingWorkInputRecordedBeforePicksCarriedExpiryDates() throws Exception {
        String legacyJson = """
                {
                  "processId": "process-1",
                  "stockOperationId": "%1$s",
                  "waveId": "%1$s",
                  "moves": [{
                    "orderLineId": "%1$s",
                    "moveId": "%1$s",
                    "skuCode": "SKU-1",
                    "sourceLocationId": "%1$s",
                    "quantity": 3
                  }]
                }
                """.formatted(ID);

        CreatePickingWorkActivityInput input = DefaultDataConverter.STANDARD_INSTANCE.fromPayload(
                jsonPayload(legacyJson), CreatePickingWorkActivityInput.class, CreatePickingWorkActivityInput.class);

        assertThat(input)
                .isEqualTo(new CreatePickingWorkActivityInput(
                        "process-1", ID, ID, List.of(new AssignedStockMove(ID, ID, "SKU-1", ID, 3, null, false))));
    }

    @Test
    void readsAndWritesExpiryDatesOnPickingWorkInput() throws Exception {
        String json = """
                {
                  "processId": "process-1",
                  "stockOperationId": "%1$s",
                  "waveId": "%1$s",
                  "moves": [{
                    "orderLineId": "%1$s",
                    "moveId": "%1$s",
                    "skuCode": "SKU-1",
                    "sourceLocationId": "%1$s",
                    "quantity": 3,
                    "expiryDate": "2027-03-01",
                    "mixedExpiry": true
                  }]
                }
                """.formatted(ID);

        CreatePickingWorkActivityInput input = DefaultDataConverter.STANDARD_INSTANCE.fromPayload(
                jsonPayload(json), CreatePickingWorkActivityInput.class, CreatePickingWorkActivityInput.class);

        assertThat(input.moves())
                .containsExactly(new AssignedStockMove(ID, ID, "SKU-1", ID, 3, LocalDate.of(2027, 3, 1), true));
        assertSerializedJson(input, json);
    }

    private static Payload jsonPayload(String json) {
        return Payload.newBuilder()
                .putMetadata("encoding", ByteString.copyFromUtf8("json/plain"))
                .setData(ByteString.copyFromUtf8(json))
                .build();
    }

    private static void assertSerializedJson(Object value, String expectedJson) throws Exception {
        Payload payload =
                DefaultDataConverter.STANDARD_INSTANCE.toPayload(value).orElseThrow();
        ObjectMapper mapper = new ObjectMapper();

        assertThat(payload.getMetadataMap()).containsEntry("encoding", ByteString.copyFromUtf8("json/plain"));
        assertThat(mapper.readTree(payload.getData().toStringUtf8())).isEqualTo(mapper.readTree(expectedJson));
    }
}
