package com.atomtraveler.security;

import com.atomtraveler.config.AppProperties;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;

/**
 * Token Cookie（HttpOnly）与 CSRF 双提交 Cookie（非 HttpOnly）。
 */
@Component
public class CookieService {

    public static final String TOKEN_COOKIE = "atom_token";
    public static final String CSRF_COOKIE = "atom_csrf";
    public static final String CSRF_HEADER = "X-CSRF-Token";

    private final AppProperties properties;
    private final SecureRandom secureRandom = new SecureRandom();

    public CookieService(AppProperties properties) {
        this.properties = properties;
    }

    public String readCookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    public String readToken(HttpServletRequest request) {
        String token = readCookie(request, TOKEN_COOKIE);
        if (token != null && !token.isBlank()) {
            return token;
        }
        String authorization = request.getHeader("Authorization");
        if (authorization != null && authorization.startsWith("Bearer ")) {
            return authorization.substring("Bearer ".length()).trim();
        }
        return null;
    }

    public void writeTokenCookie(HttpServletRequest request, HttpServletResponse response,
                                 String token, Duration ttl) {
        ResponseCookie cookie = ResponseCookie.from(TOKEN_COOKIE, token)
                .httpOnly(true)
                .secure(isSecure(request))
                .sameSite(properties.getSecurity().getCookieSameSite())
                .path("/")
                .maxAge(ttl)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    public void clearTokenCookie(HttpServletRequest request, HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(TOKEN_COOKIE, "")
                .httpOnly(true)
                .secure(isSecure(request))
                .sameSite(properties.getSecurity().getCookieSameSite())
                .path("/")
                .maxAge(Duration.ZERO)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    public String ensureCsrfCookie(HttpServletRequest request, HttpServletResponse response) {
        String existing = readCookie(request, CSRF_COOKIE);
        if (existing != null && existing.length() >= 32) {
            return existing;
        }
        return rotateCsrfCookie(request, response);
    }

    public String rotateCsrfCookie(HttpServletRequest request, HttpServletResponse response) {
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String csrfToken = HexFormat.of().formatHex(bytes);
        ResponseCookie cookie = ResponseCookie.from(CSRF_COOKIE, csrfToken)
                .httpOnly(false)
                .secure(isSecure(request))
                .sameSite(properties.getSecurity().getCookieSameSite())
                .path("/")
                .maxAge(properties.getSecurity().getTokenTtlHours() > 0
                        ? Duration.ofHours(properties.getSecurity().getTokenTtlHours()) : Duration.ofHours(12))
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        return csrfToken;
    }

    public void clearCsrfCookie(HttpServletRequest request, HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(CSRF_COOKIE, "")
                .httpOnly(false)
                .secure(isSecure(request))
                .sameSite(properties.getSecurity().getCookieSameSite())
                .path("/")
                .maxAge(Duration.ZERO)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    public void clearAuthCookies(HttpServletRequest request, HttpServletResponse response) {
        clearTokenCookie(request, response);
        clearCsrfCookie(request, response);
    }

    private boolean isSecure(HttpServletRequest request) {
        return properties.getSecurity().isCookieSecure() || request.isSecure();
    }
}
