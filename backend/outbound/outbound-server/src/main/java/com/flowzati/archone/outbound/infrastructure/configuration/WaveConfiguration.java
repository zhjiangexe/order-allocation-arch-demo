package com.flowzati.archone.outbound.infrastructure.configuration;

import com.flowzati.archone.outbound.wave.domain.service.PriorityCapacityWavePlanner;
import com.flowzati.archone.outbound.wave.domain.service.WavePlanner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Selects the Wave planning policy used by this Outbound deployment. */
@Configuration(proxyBeanMethods = false)
public class WaveConfiguration {

    @Bean
    WavePlanner wavePlanner() {
        return new PriorityCapacityWavePlanner();
    }
}
