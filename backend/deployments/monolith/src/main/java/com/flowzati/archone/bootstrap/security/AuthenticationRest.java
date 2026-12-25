package com.flowzati.archone.bootstrap.security;

import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.authentication.AccountStatusException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InternalAuthenticationServiceException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
public class AuthenticationRest {

    private final AuthenticationManager authenticationManager;
    private final AccessTokenIssuer accessTokenIssuer;

    AuthenticationRest(AuthenticationManager authenticationManager, AccessTokenIssuer accessTokenIssuer) {
        this.authenticationManager = authenticationManager;
        this.accessTokenIssuer = accessTokenIssuer;
    }

    @PostMapping("/login")
    LoginResponse login(@Valid @RequestBody LoginRequest request) {
        LoginUser loginUser = (LoginUser) authenticate(request).getPrincipal();
        return LoginResponse.from(accessTokenIssuer.issue(loginUser.user()));
    }

    @GetMapping("/me")
    CurrentUserResponse me(@AuthenticationPrincipal LoginUser loginUser) {
        return CurrentUserResponse.from(loginUser.user());
    }

    /** 帳號不存在、密碼錯誤與已停用回傳相同內容，不透露帳號是否存在。 */
    @ExceptionHandler({BadCredentialsException.class, AccountStatusException.class})
    ProblemDetail handleLoginFailure() {
        ProblemDetail problem =
                ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "The username or password is incorrect");
        problem.setType(URI.create("urn:archone:problem:login-failed"));
        problem.setTitle("Login failed");
        problem.setProperty("code", "LOGIN_FAILED");
        return problem;
    }

    private Authentication authenticate(LoginRequest request) {
        try {
            return authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(request.username(), request.password()));
        } catch (InternalAuthenticationServiceException exception) {
            // 例如資料庫中斷；不轉換的話 Spring Security 會把它當成帳密錯誤回 401。
            throw new IllegalStateException("Login could not be processed", exception);
        }
    }
}
