package com.flowzati.archone.outbound.wave.application.port;

import com.flowzati.archone.outbound.wave.application.event.WaveReleased;

@FunctionalInterface
public interface WaveReleasedPublisher {

    void publish(WaveReleased event);
}
