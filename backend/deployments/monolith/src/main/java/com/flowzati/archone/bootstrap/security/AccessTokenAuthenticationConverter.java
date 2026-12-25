package com.flowzati.archone.bootstrap.security;

import com.flowzati.archone.identity.application.usecase.GetUserUsecase;
import java.util.Optional;
import java.util.UUID;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;

/** 通行證驗證通過後，再從資料庫讀取使用者；使用者不存在或已停用時一律視為通行證無效。 */
@Component
class AccessTokenAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final GetUserUsecase getUserUsecase;

    AccessTokenAuthenticationConverter(GetUserUsecase getUserUsecase) {
        this.getUserUsecase = getUserUsecase;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt accessToken) {
        LoginUser loginUser = userId(accessToken)
                .flatMap(getUserUsecase::get)
                .map(LoginUser::new)
                .filter(LoginUser::isEnabled)
                .orElseThrow(() -> new InvalidBearerTokenException("Access token user is not available"));
        return UsernamePasswordAuthenticationToken.authenticated(loginUser, null, loginUser.getAuthorities());
    }

    private static Optional<UUID> userId(Jwt accessToken) {
        try {
            return Optional.ofNullable(accessToken.getSubject()).map(UUID::fromString);
        } catch (IllegalArgumentException malformedSubject) {
            return Optional.empty();
        }
    }
}
