package com.workspaceba.service;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Set;

@Service
public class AuthCookieService {

    public static final String REFRESH_COOKIE = "workspaceba_refresh";

    private final boolean secure;
    private final String sameSite;
    private final long maxAgeDays;

    public AuthCookieService(
            @Value("${app.auth.cookie-secure}") boolean secure,
            @Value("${app.auth.cookie-same-site}") String sameSite,
            @Value("${app.auth.refresh-cookie-max-age-days}") long maxAgeDays) {
        if (!Set.of("Strict", "Lax", "None").contains(sameSite)
                || ("None".equals(sameSite) && !secure) || maxAgeDays < 1) {
            throw new IllegalArgumentException("Invalid authentication cookie configuration.");
        }
        this.secure = secure;
        this.sameSite = sameSite;
        this.maxAgeDays = maxAgeDays;
    }

    public void writeRefreshCookie(HttpServletResponse response, String refreshToken) {
        writeCookie(response, refreshToken, Duration.ofDays(maxAgeDays));
    }

    public void clearRefreshCookie(HttpServletResponse response) {
        writeCookie(response, "", Duration.ZERO);
    }

    private void writeCookie(HttpServletResponse response, String value, Duration maxAge) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path("/api/auth")
                .maxAge(maxAge)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
