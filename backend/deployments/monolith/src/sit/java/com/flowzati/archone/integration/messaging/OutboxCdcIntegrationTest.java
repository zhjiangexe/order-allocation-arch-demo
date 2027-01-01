package com.flowzati.archone.integration.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import com.flowzati.archone.contracts.ordering.v1.OrderingAggregateTypes;
import com.flowzati.archone.contracts.ordering.v1.OrderingEventDestinations;
import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.messaging.api.Message;
import com.flowzati.archone.messaging.api.MessageHeaders;
import com.flowzati.archone.messaging.kafka.KafkaMessageMapper;
import com.flowzati.archone.messaging.producer.jdbc.JacksonMessageHeadersCodec;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class OutboxCdcIntegrationTest {

    private static final String ORDER_EVENTS_TOPIC = OrderingEventDestinations.ORDER_EVENTS;
    private static final String PRIMARY_CONNECTOR = "order-promising-outbox";
    private static final String GENERIC_HEADERS_CONNECTOR = "gate-a-generic-headers-outbox";
    private static final String GENERIC_HEADERS_TOPIC = "gate-a." + ORDER_EVENTS_TOPIC;
    private static final String DEBEZIUM_IMAGE = "quay.io/debezium/connect:3.5.2.Final";
    private static final Network NETWORK = Network.newNetwork();
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("order_promising_cdc")
            .withUsername("order_promising")
            .withPassword("order_promising")
            .withCommand("postgres", "-c", "wal_level=logical")
            .withNetwork(NETWORK)
            .withNetworkAliases("postgres");
    private static final KafkaContainer KAFKA = new KafkaContainer(DockerImageName.parse("apache/kafka-native:4.1.2"))
            .withListener("kafka:19092")
            .withNetwork(NETWORK)
            .withNetworkAliases("kafka");
    private static final GenericContainer<?> DEBEZIUM = debeziumConnectContainer();

    @BeforeAll
    static void startInfrastructure() {
        POSTGRES.start();
        KAFKA.start();
        migrateSchema();
        DEBEZIUM.start();
        registerConnector(DEBEZIUM, PRIMARY_CONNECTOR, "order_promising_outbox_slot");
        awaitConnectorRunning(DEBEZIUM, PRIMARY_CONNECTOR);
    }

    @AfterAll
    static void stopInfrastructure() {
        DEBEZIUM.stop();
        KAFKA.stop();
        POSTGRES.stop();
        NETWORK.close();
    }

    @Test
    @DisplayName("已提交 Outbox row 應路由至 Kafka、重啟後續傳並可由 snapshot 回放")
    void shouldRouteCommittedOutboxRowsResumeAfterRestartAndReplaySnapshot() throws Exception {
        try (KafkaConsumer<String, String> consumer = consumer()) {
            consumer.subscribe(List.of(ORDER_EVENTS_TOPIC));

            UUID firstEventId = appendOutboxEvent(
                    "OrderPlacedIntegrationEvent",
                    ORDER_EVENTS_TOPIC,
                    "{\"eventId\":\"first\",\"orderId\":\"order-1\"}");
            ConsumerRecord<String, String> firstRecord = awaitEvent(consumer, firstEventId);
            assertThat(firstRecord.key()).isEqualTo("order-1");
            assertThat(JSON.readTree(firstRecord.value()).path("eventId").asText())
                    .isEqualTo("first");
            assertThat(header(firstRecord, "id")).isEqualTo(firstEventId.toString());
            assertThat(header(firstRecord, "eventType")).isEqualTo("OrderPlacedIntegrationEvent");
            assertThat(JSON.readTree(header(firstRecord, "messageHeaders"))).isEqualTo(JSON.createObjectNode());
            assertThat(new KafkaMessageMapper(new JacksonMessageHeadersCodec())
                            .map(firstRecord)
                            .id())
                    .isEqualTo(firstEventId);

            DEBEZIUM.stop();
            DEBEZIUM.start();
            awaitConnectorRunning(DEBEZIUM, PRIMARY_CONNECTOR);

            UUID secondEventId = appendOutboxEvent(
                    "OrderCancelledIntegrationEvent",
                    ORDER_EVENTS_TOPIC,
                    "{\"eventId\":\"second\",\"orderId\":\"order-2\"}");
            ConsumerRecord<String, String> secondRecord = awaitEvent(consumer, secondEventId);
            assertThat(secondRecord.key()).isEqualTo("order-2");
            assertThat(header(secondRecord, "id")).isEqualTo(secondEventId.toString());

            GenericContainer<?> replayConnector = debeziumConnectContainer();
            try {
                replayConnector.start();
                String replayConnectorName = "order-promising-outbox-replay";
                registerConnector(replayConnector, replayConnectorName, "order_promising_outbox_replay_slot");
                awaitConnectorRunning(replayConnector, replayConnectorName);

                ConsumerRecord<String, String> replayedFirstRecord = awaitEvent(consumer, firstEventId);
                assertThat(header(replayedFirstRecord, "id")).isEqualTo(firstEventId.toString());
                assertThat(JSON.readTree(replayedFirstRecord.value())
                                .path("eventId")
                                .asText())
                        .isEqualTo("first");
            } finally {
                replayConnector.stop();
            }
        }
    }

    @Test
    @DisplayName("事件內容原樣送到 Kafka：空清單還在，同一份清單裡一筆是 null 時其他筆的值也還在")
    void shouldRelayThePayloadUnchanged() throws Exception {
        try (KafkaConsumer<String, String> consumer = consumer()) {
            consumer.subscribe(List.of(ORDER_EVENTS_TOPIC));
            String payload = """
                    {"orderId":"order-raw","empty":[],
                     "lines":[{"sku":"DATED","expiryDate":"2099-12-31"},{"sku":"PLAIN","expiryDate":null}]}
                    """;

            UUID eventId = appendOutboxEvent("OrderPlacedIntegrationEvent", ORDER_EVENTS_TOPIC, payload);

            assertThat(JSON.readTree(awaitEvent(consumer, eventId).value())).isEqualTo(JSON.readTree(payload));
        }
    }

    @Test
    @DisplayName("Kafka record key 取自 partition_key 而非 aggregateid")
    void shouldDeriveRecordKeyFromPartitionKeyRatherThanAggregateId() {
        try (KafkaConsumer<String, String> consumer = consumer()) {
            consumer.subscribe(List.of(ORDER_EVENTS_TOPIC));

            // 兩欄刻意給不同值，模擬 partition-key-strategy=stock：aggregate 仍是那張訂單，
            // 但 message key 必須是 SKU。兩欄同值時這個行為無法被觀察，所以必須分岔。
            UUID eventId = appendOutboxEvent(
                    "OrderPlacedIntegrationEvent",
                    ORDER_EVENTS_TOPIC,
                    "order-keyed-by-sku",
                    "HOT-SKU",
                    "{\"eventId\":\"keyed\",\"orderId\":\"order-keyed-by-sku\"}");

            ConsumerRecord<String, String> record = awaitEvent(consumer, eventId);
            assertThat(record.key()).isEqualTo("HOT-SKU");
            assertThat(record.topic()).isEqualTo(ORDER_EVENTS_TOPIC);
        }
    }

    @Test
    @DisplayName("Gate C: Debezium 應將 serialized generic headers relay 成單一 Kafka header")
    void shouldRelaySerializedGenericHeadersWithoutACustomSmt() throws Exception {
        registerConnector(
                DEBEZIUM,
                GENERIC_HEADERS_CONNECTOR,
                "gate_a_generic_headers_outbox_slot",
                "gate-a-generic-headers",
                "gate-a.${routedByValue}",
                "type:header:eventType,headers:header:messageHeaders");
        awaitConnectorRunning(DEBEZIUM, GENERIC_HEADERS_CONNECTOR);

        try (KafkaConsumer<String, String> consumer = consumer()) {
            consumer.subscribe(List.of(GENERIC_HEADERS_TOPIC));

            String customHeaders = JSON.writeValueAsString(new LinkedHashMap<>(Map.of(
                    "correlation-id", "conversation-123",
                    "traceparent", "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01")));
            UUID customEventId = appendOutboxEventWithHeaders(customHeaders);
            ConsumerRecord<String, String> customRecord =
                    awaitEvent(consumer, customEventId, GENERIC_HEADERS_CONNECTOR);
            assertThat(JSON.readTree(header(customRecord, "messageHeaders"))).isEqualTo(JSON.readTree(customHeaders));
            assertThat(header(customRecord, "eventType")).isEqualTo("GateAGenericHeadersEvent");
            Message restored = new KafkaMessageMapper(new JacksonMessageHeadersCodec()).map(customRecord);
            assertThat(restored.headers())
                    .containsEntry(MessageHeaders.CORRELATION_ID, "conversation-123")
                    .containsEntry(
                            MessageHeaders.TRACEPARENT, "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01");

            UUID emptyEventId = appendOutboxEventWithHeaders("{}");
            ConsumerRecord<String, String> emptyRecord = awaitEvent(consumer, emptyEventId, GENERIC_HEADERS_CONNECTOR);
            assertThat(JSON.readTree(header(emptyRecord, "messageHeaders"))).isEqualTo(JSON.createObjectNode());

            String reservedCollision = "{\"message-id\":\"caller-forged-id\"}";
            UUID collisionEventId = appendOutboxEventWithHeaders(reservedCollision);
            ConsumerRecord<String, String> collisionRecord =
                    awaitEvent(consumer, collisionEventId, GENERIC_HEADERS_CONNECTOR);
            assertThat(header(collisionRecord, "id")).isEqualTo(collisionEventId.toString());
            assertThat(JSON.readTree(header(collisionRecord, "messageHeaders")))
                    .isEqualTo(JSON.readTree(reservedCollision));
        }
    }

    private static GenericContainer<?> debeziumConnectContainer() {
        return new GenericContainer<>(DockerImageName.parse(DEBEZIUM_IMAGE))
                .withNetwork(NETWORK)
                .withEnv("BOOTSTRAP_SERVERS", "kafka:19092")
                .withEnv("GROUP_ID", "order-promising-connect")
                .withEnv("CONFIG_STORAGE_TOPIC", "order_promising_connect_config")
                .withEnv("OFFSET_STORAGE_TOPIC", "order_promising_connect_offsets")
                .withEnv("STATUS_STORAGE_TOPIC", "order_promising_connect_status")
                .withExposedPorts(8083)
                .waitingFor(Wait.forHttp("/connectors").forPort(8083));
    }

    private static void registerConnector(GenericContainer<?> connect, String name, String slotName) {
        registerConnector(
                connect,
                name,
                slotName,
                "order-promising",
                "${routedByValue}",
                "type:header:eventType,headers:header:messageHeaders");
    }

    private static void registerConnector(
            GenericContainer<?> connect,
            String name,
            String slotName,
            String topicPrefix,
            String topicReplacement,
            String additionalPlacement) {
        Map<String, Object> configuration = new LinkedHashMap<>();
        configuration.put("connector.class", "io.debezium.connector.postgresql.PostgresConnector");
        configuration.put("database.hostname", "postgres");
        configuration.put("database.port", 5432);
        configuration.put("database.user", POSTGRES.getUsername());
        configuration.put("database.password", POSTGRES.getPassword());
        configuration.put("database.dbname", POSTGRES.getDatabaseName());
        configuration.put("plugin.name", "pgoutput");
        configuration.put("topic.prefix", topicPrefix);
        configuration.put("table.include.list", "public.event_outbox");
        configuration.put("slot.name", slotName);
        configuration.put("publication.autocreate.mode", "filtered");
        configuration.put("transforms", "outbox");
        configuration.put("transforms.outbox.type", "io.debezium.transforms.outbox.EventRouter");
        configuration.put("transforms.outbox.route.by.field", "route");
        configuration.put("transforms.outbox.route.topic.replacement", topicReplacement);
        configuration.put("transforms.outbox.table.field.event.key", "partition_key");
        configuration.put("transforms.outbox.table.expand.json.payload", false);
        configuration.put("transforms.outbox.table.fields.additional.placement", additionalPlacement);
        configuration.put("key.converter", "org.apache.kafka.connect.storage.StringConverter");
        configuration.put("value.converter", "org.apache.kafka.connect.storage.StringConverter");
        post(connect, "/connectors", Map.of("name", name, "config", configuration));
    }

    private static void awaitConnectorRunning(GenericContainer<?> connect, String name) {
        long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (System.nanoTime() < deadline) {
            JsonNode status = get(connect, "/connectors/" + name + "/status");
            if ("RUNNING".equals(status.path("connector").path("state").asText())
                    && "RUNNING"
                            .equals(status.path("tasks").path(0).path("state").asText())) {
                return;
            }
            try {
                Thread.sleep(250);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while waiting for connector", exception);
            }
        }
        throw new AssertionError("Timed out waiting for connector " + name + " to run");
    }

    private static void post(GenericContainer<?> connect, String path, Object body) {
        try {
            HttpResponse<String> response = HTTP.send(
                    HttpRequest.newBuilder(connectUri(connect, path))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)))
                            .build(),
                    HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("Kafka Connect request failed: " + response.body());
            }
        } catch (Exception exception) {
            throw new IllegalStateException("Cannot register Debezium connector", exception);
        }
    }

    private static JsonNode get(GenericContainer<?> connect, String path) {
        try {
            HttpResponse<String> response = HTTP.send(
                    HttpRequest.newBuilder(connectUri(connect, path)).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            return response.statusCode() == 200 ? JSON.readTree(response.body()) : JSON.nullNode();
        } catch (Exception exception) {
            return JSON.nullNode();
        }
    }

    private static URI connectUri(GenericContainer<?> connect, String path) {
        return URI.create("http://" + connect.getHost() + ":" + connect.getMappedPort(8083) + path);
    }

    private static void migrateSchema() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();
    }

    private static UUID appendOutboxEvent(String eventType, String route, String payload) {
        String aggregateId = eventType.equals("OrderPlacedIntegrationEvent") ? "order-1" : "order-2";
        return appendOutboxEvent(eventType, route, aggregateId, aggregateId, payload);
    }

    private static UUID appendOutboxEvent(
            String eventType, String route, String aggregateId, String partitionKey, String payload) {
        UUID eventId = IdGenerator.nextId();
        try (Connection connection = DriverManager.getConnection(
                        POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
                PreparedStatement statement = connection.prepareStatement("""
            INSERT INTO event_outbox
                (id, aggregatetype, aggregateid, type, route, partition_key, payload, timestamp)
            VALUES (?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?)
            """)) {
            statement.setObject(1, eventId);
            statement.setString(2, OrderingAggregateTypes.ORDER);
            statement.setString(3, aggregateId);
            statement.setString(4, eventType);
            statement.setString(5, route);
            statement.setString(6, partitionKey);
            statement.setString(7, payload);
            statement.setTimestamp(8, Timestamp.from(Instant.now()));
            statement.executeUpdate();
            return eventId;
        } catch (Exception exception) {
            throw new IllegalStateException("Cannot append outbox event", exception);
        }
    }

    private static UUID appendOutboxEventWithHeaders(String headers) {
        UUID eventId = IdGenerator.nextId();
        try (Connection connection = DriverManager.getConnection(
                        POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
                PreparedStatement statement = connection.prepareStatement("""
            INSERT INTO event_outbox (
                id, aggregatetype, aggregateid, type, route, partition_key,
                payload, timestamp, headers)
            VALUES (?, ?, ?, ?, ?, ?, CAST(? AS jsonb), ?, ?)
            """)) {
            statement.setObject(1, eventId);
            statement.setString(2, OrderingAggregateTypes.ORDER);
            statement.setString(3, "gate-a-order");
            statement.setString(4, "GateAGenericHeadersEvent");
            statement.setString(5, ORDER_EVENTS_TOPIC);
            statement.setString(6, "gate-a-order");
            statement.setString(7, "{\"eventId\":\"" + eventId + "\"}");
            statement.setTimestamp(8, Timestamp.from(Instant.now()));
            statement.setString(9, headers);
            statement.executeUpdate();
            return eventId;
        } catch (Exception exception) {
            throw new IllegalStateException("Cannot append Outbox event with generic headers", exception);
        }
    }

    private static KafkaConsumer<String, String> consumer() {
        Properties properties = new Properties();
        properties.putAll(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG,
                KAFKA.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG,
                "outbox-cdc-" + IdGenerator.nextId(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG,
                "earliest",
                ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG,
                false));
        return new KafkaConsumer<>(properties, new StringDeserializer(), new StringDeserializer());
    }

    private static ConsumerRecord<String, String> awaitEvent(KafkaConsumer<String, String> consumer, UUID eventId) {
        return awaitEvent(consumer, eventId, PRIMARY_CONNECTOR);
    }

    private static ConsumerRecord<String, String> awaitEvent(
            KafkaConsumer<String, String> consumer, UUID eventId, String connectorName) {
        List<ConsumerRecord<String, String>> records = new ArrayList<>();
        long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
        while (System.nanoTime() < deadline) {
            ConsumerRecords<String, String> polled = consumer.poll(Duration.ofMillis(500));
            polled.forEach(records::add);
            for (ConsumerRecord<String, String> record : records) {
                if (eventId.toString().equals(header(record, "id"))) {
                    return record;
                }
            }
        }
        throw new AssertionError("Timed out waiting for Outbox event " + eventId
                + "; connector status=" + get(DEBEZIUM, "/connectors/" + connectorName + "/status")
                + "\n" + DEBEZIUM.getLogs());
    }

    private static String header(ConsumerRecord<String, String> record, String name) {
        var header = record.headers().lastHeader(name);
        return header == null ? null : new String(header.value(), StandardCharsets.UTF_8);
    }
}
