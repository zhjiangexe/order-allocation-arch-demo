package com.flowzati.archone.messaging.events;

import static org.assertj.core.api.Assertions.assertThat;

import com.flowzati.archone.foundation.identity.IdGenerator;
import com.flowzati.archone.messaging.api.Message;
import com.flowzati.archone.messaging.api.MessageBuilder;
import com.flowzati.archone.messaging.api.MessageProducer;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class DefaultIntegrationEventPublisherTest {

    @Test
    void convertsTheStableEventContractIntoAGenericMessage() {
        CapturingMessageProducer producer = new CapturingMessageProducer();
        IntegrationEventPublisher publisher = new DefaultIntegrationEventPublisher(
                producer,
                new JacksonIntegrationEventSerde(new ObjectMapper()),
                MapBasedIntegrationEventNameMapping.builder()
                        .map(InternallyRenamedEvent.class, "ordering.order-placed.v1", 1)
                        .build());
        UUID eventId = IdGenerator.nextId();
        Instant occurredAt = Instant.parse("2026-08-08T00:00:00Z");

        publisher.publish(
                new InternallyRenamedEvent(eventId, "order-1"),
                new AggregateReference("Order", "order-1"),
                new PublicationTarget("ordering.order-events", "order-1"),
                occurredAt);

        assertThat(producer.destination).isEqualTo("ordering.order-events");
        assertThat(producer.message)
                .isEqualTo(MessageBuilder.withPayload("{\"eventId\":\"" + eventId + "\",\"orderId\":\"order-1\"}")
                        .withId(eventId)
                        .withType("ordering.order-placed.v1")
                        .withPartitionId("order-1")
                        .withMessageDate(occurredAt)
                        .withHeader(EventMessageHeaders.EVENT_TYPE, "ordering.order-placed.v1")
                        .withHeader(EventMessageHeaders.EVENT_AGGREGATE_TYPE, "Order")
                        .withHeader(EventMessageHeaders.EVENT_AGGREGATE_ID, "order-1")
                        .withHeader(EventMessageHeaders.EVENT_CONTRACT_VERSION, "1")
                        .build());
        assertThat(EventMessageHeaders.contractVersion(producer.message)).isOne();
    }

    private static final class CapturingMessageProducer implements MessageProducer {
        private String destination;
        private Message message;

        @Override
        public void send(String destination, Message message) {
            this.destination = destination;
            this.message = message;
        }
    }

    private static final class InternallyRenamedEvent extends IntegrationEvent {
        private final String orderId;

        private InternallyRenamedEvent(UUID eventId, String orderId) {
            super(eventId);
            this.orderId = orderId;
        }

        public String getOrderId() {
            return orderId;
        }

        @Override
        public String eventType() {
            return "ordering.order-placed.v1";
        }
    }
}
