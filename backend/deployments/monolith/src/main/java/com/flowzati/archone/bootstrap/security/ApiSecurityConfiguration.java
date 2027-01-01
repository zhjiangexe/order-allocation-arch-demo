package com.flowzati.archone.bootstrap.security;

import com.flowzati.archone.identity.domain.enums.Role;
import jakarta.servlet.DispatcherType;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * 每個 HTTP 請求的進入條件：沒有列出的路徑一律拒絕，新增 API 時要在這裡加上允許的角色。
 *
 * <p>這裡只看角色；能存取哪些貨主由各模組以 {@code CurrentUserAccess} 檢查。
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class ApiSecurityConfiguration {

    @Bean
    SecurityFilterChain apiSecurityFilterChain(
            HttpSecurity http, AccessTokenAuthenticationConverter accessTokenAuthenticationConverter) {
        return http.authorizeHttpRequests(requests -> requests
                        // 錯誤頁是原請求的第二次分派，再擋一次會把真正的錯誤蓋成 401。
                        .dispatcherTypeMatchers(DispatcherType.ERROR)
                        .permitAll()
                        .requestMatchers(EndpointRequest.to("health", "prometheus"))
                        .permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/login")
                        .permitAll()
                        // 模組之間的查詢，Monolith 直接注入 bean 呼叫，不經過 HTTP。
                        .requestMatchers("/internal/**")
                        .denyAll()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/stock-receipts",
                                "/stock-quants/*/recount-requests",
                                "/recounts/*/counts",
                                "/stock-quants/*/location-correction",
                                "/stock-quants/*/expiry-correction",
                                "/inbound-orders/*/receiving-closure",
                                "/inbound-orders/*/arrivals/**",
                                "/owners",
                                "/facilities",
                                "/facilities/*/locations",
                                "/facilities/*/dock-doors",
                                "/facilities/*/outbound-loads/**",
                                "/facilities/*/cartons/*/staging",
                                "/carriers",
                                "/waves",
                                "/shipments/*/unrelease",
                                "/shipments/*/expedite",
                                "/picking-works/start",
                                "/picking-works/*/pause",
                                "/picking-works/*/takeover",
                                "/pick-tasks/*/confirm",
                                "/putback-works/**",
                                "/shipments/*/packing/start",
                                "/shipments/*/packing/cartons",
                                "/shipments/*/packing/carton-removals",
                                "/shipments/*/packing/complete")
                        .hasRole(Role.WAREHOUSE_STAFF.name())
                        .requestMatchers(
                                HttpMethod.GET,
                                "/picking-works/current",
                                "/shipments/*/packing",
                                "/facilities/*/cartons/*/staging",
                                "/facilities/*/putback-works")
                        .hasRole(Role.WAREHOUSE_STAFF.name())
                        .requestMatchers(
                                HttpMethod.PUT,
                                "/inbound-orders/*/note",
                                "/owners/*",
                                "/facilities/*",
                                "/facilities/*/locations/*",
                                "/facilities/*/dock-doors/*",
                                "/facilities/*/outbound-settings",
                                "/facilities/*/outbound-loads/*",
                                "/carriers/*",
                                "/shipments/*/packing/cartons/*/shipping-details")
                        .hasRole(Role.WAREHOUSE_STAFF.name())
                        .requestMatchers(
                                HttpMethod.POST,
                                "/orders",
                                "/orders/*/cancellation-requests",
                                "/recounts/*/counts/*/confirmation",
                                "/recounts/*/counts/*/rejection",
                                "/inbound-orders",
                                "/inbound-orders/*/cancellation",
                                "/owners/*/products/**")
                        .hasAnyRole(Role.WAREHOUSE_STAFF.name(), Role.OWNER_STAFF.name())
                        // 貨主要求的天數，只有貨主能同意放寬。
                        .requestMatchers(HttpMethod.POST, "/shipments/*/short-dated-acceptances")
                        .hasRole(Role.OWNER_STAFF.name())
                        .requestMatchers(HttpMethod.PUT, "/owners/*/products/**")
                        .hasAnyRole(Role.WAREHOUSE_STAFF.name(), Role.OWNER_STAFF.name())
                        .requestMatchers(
                                HttpMethod.GET,
                                "/owners/*/records",
                                "/facilities",
                                "/facilities/*/records",
                                "/facilities/*/locations/*/records",
                                "/facilities/*/dock-doors/**",
                                "/facilities/*/outbound-settings/**",
                                "/facilities/*/outbound-loads/**",
                                "/carriers/*/records",
                                "/cartons/*/records")
                        .hasAnyRole(Role.WAREHOUSE_STAFF.name(), Role.SYSTEM_SUPPORT.name())
                        .requestMatchers(HttpMethod.GET, "/demo/dead-letters/**")
                        .hasRole(Role.SYSTEM_SUPPORT.name())
                        .requestMatchers(
                                HttpMethod.GET,
                                "/auth/me",
                                "/user-names",
                                "/orders/**",
                                "/inbound-orders/**",
                                "/demo/orders/*/fulfillment",
                                "/stock-operations",
                                "/stock-quants",
                                "/committable-stock",
                                "/stock-records",
                                "/short-dated-stock",
                                "/short-dated-shipments",
                                "/recounts",
                                "/shipments",
                                "/owners/**",
                                "/facilities/*/locations",
                                "/carriers")
                        .authenticated()
                        .anyRequest()
                        .denyAll())
                .oauth2ResourceServer(resourceServer ->
                        resourceServer.jwt(jwt -> jwt.jwtAuthenticationConverter(accessTokenAuthenticationConverter)))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // CSRF 只影響瀏覽器會自動附上的憑證（cookie）；Access Token 由前端明確放進 header。
                .csrf(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .build();
    }
}
