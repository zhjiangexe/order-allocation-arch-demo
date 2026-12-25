/**
 * 自製的帳號密碼登入：核對密碼、簽發並驗證 Access Token。
 *
 * <p>改用 Keycloak 等外部 OIDC provider 時，整個 package 刪除，由 provider 的設定提供 {@code JwtDecoder}。
 * 上一層的存取規則與目前使用者不屬於登入方式，會繼續使用。
 */
package com.flowzati.archone.bootstrap.security.passwordlogin;
