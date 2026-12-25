package com.flowzati.archone.bootstrap.security.passwordlogin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** 長度上限避免超長輸入消耗雜湊運算。 */
record LoginRequest(
        @NotBlank @Size(max = 64) String username,
        @NotBlank @Size(max = 200) String password) {

    /** Record 預設的 toString 會把密碼印進 log。 */
    @Override
    public String toString() {
        return "LoginRequest[username=" + username + "]";
    }
}
