package com.flowzati.archone.architecture.fixture.violation.consumerwithoutcondition.entrypoint.messaging;

/** 少了 @ConditionalOnIntegrationEventConsumption：不消費訊息的部署也會建立訂閱。 */
@org.springframework.context.annotation.Configuration(proxyBeanMethods = false)
public class ShipmentEventConsumer {}
