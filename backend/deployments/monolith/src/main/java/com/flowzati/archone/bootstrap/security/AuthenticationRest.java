package com.flowzati.archone.bootstrap.security;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
public class AuthenticationRest {

    @GetMapping("/me")
    CurrentUserResponse me(@AuthenticationPrincipal LoginUser loginUser) {
        return CurrentUserResponse.from(loginUser.user());
    }
}
