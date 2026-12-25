package com.flowzati.archone.bootstrap.security.passwordlogin;

import com.flowzati.archone.foundation.time.BusinessClock;
import com.flowzati.archone.identity.domain.aggregate.User;
import java.time.Instant;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/** 簽發 Access Token。只放使用者 ID；角色每次請求都從資料庫讀取，調整後立即生效。 */
@Component
class AccessTokenIssuer {

    private final JwtEncoder jwtEncoder;
    private final AccessTokenProperties properties;
    private final BusinessClock businessClock;

    AccessTokenIssuer(JwtEncoder jwtEncoder, AccessTokenProperties properties, BusinessClock businessClock) {
        this.jwtEncoder = jwtEncoder;
        this.properties = properties;
        this.businessClock = businessClock;
    }

    Jwt issue(User user) {
        Instant issuedAt = businessClock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .subject(user.getId().toString())
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plus(properties.timeToLive()))
                .build();
        return jwtEncoder.encode(
                JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims));
    }
}
