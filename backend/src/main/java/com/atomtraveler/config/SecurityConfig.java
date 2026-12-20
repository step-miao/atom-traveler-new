package com.atomtraveler.config;

import com.atomtraveler.security.ApiSecurityFilter;
import com.atomtraveler.logging.RequestIdFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static net.logstash.logback.argument.StructuredArguments.kv;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * ApiSecurityFilter 只在 Spring Security 过滤器链中执行，避免被 Spring Boot 作为普通 Servlet Filter 重复注册。
     */
    @Bean
    public FilterRegistrationBean<ApiSecurityFilter> apiSecurityFilterRegistration(ApiSecurityFilter filter) {
        FilterRegistrationBean<ApiSecurityFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   ObjectMapper objectMapper,
                                                   ApiSecurityFilter apiSecurityFilter) throws Exception {
        http
                // CSRF 已在 ApiSecurityFilter 中通过双提交 Cookie + Header 实现（登录接口除外）
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/error").permitAll()
                        .requestMatchers("/api/auth/login", "/api/auth/me", "/api/auth/logout", "/api/system/status")
                        .permitAll()
                        .requestMatchers("/api/admin/**").authenticated()
                        .anyRequest().authenticated())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, ex) -> {
                            log.warn("authentication required",
                                    kv("module", "auth"),
                                    kv("event", "authentication.required"),
                                    kv("result", "denied"),
                                    kv("error_code", "authentication_required"));
                            writeJson(objectMapper, response, HttpServletResponse.SC_UNAUTHORIZED,
                                    Map.of("error", "authentication_required",
                                            "message", "请先登录后使用此功能。"));
                        })
                        .accessDeniedHandler((request, response, ex) -> {
                            log.warn("access denied",
                                    kv("module", "security"),
                                    kv("event", "access.denied"),
                                    kv("result", "denied"),
                                    kv("error_code", "forbidden"));
                            writeJson(objectMapper, response, HttpServletResponse.SC_FORBIDDEN,
                                    Map.of("error", "forbidden", "message", "没有权限访问该资源。"));
                        }))
                .addFilterBefore(apiSecurityFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    private void writeJson(ObjectMapper objectMapper, HttpServletResponse response, int status,
                           Map<String, Object> body) throws java.io.IOException {
        Map<String, Object> payload = new LinkedHashMap<>(body);
        payload.put("request_id", RequestIdFilter.currentRequestId());
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(), payload);
    }
}
