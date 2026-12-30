package com.flowzati.archone.outbound.infrastructure.configuration;

import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

/** Outbound module composition root. */
@Configuration(proxyBeanMethods = false)
@ComponentScan("com.flowzati.archone.outbound")
public class OutboundApplicationConfiguration {}
