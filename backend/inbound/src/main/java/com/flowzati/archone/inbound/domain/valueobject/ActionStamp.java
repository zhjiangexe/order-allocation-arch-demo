package com.flowzati.archone.inbound.domain.valueobject;

import java.time.Instant;
import java.util.UUID;

/**
 * 一個動作由誰在何時完成。
 *
 * @param userId 登入的使用者；微服務部署沒有登入，因此可以是 {@code null}
 */
public record ActionStamp(Instant at, UUID userId) {

    public ActionStamp {
        if (at == null) {
            throw new IllegalArgumentException("Action time is required");
        }
    }
}
