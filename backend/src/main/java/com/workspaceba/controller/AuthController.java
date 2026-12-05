package com.workspaceba.controller;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.workspaceba.dto.request.LoginRequest;
import com.workspaceba.dto.request.RegisterRequest;
import com.workspaceba.dto.response.AuthResponse;
import com.workspaceba.dto.response.RegisterResponse;
import com.workspaceba.exception.AuthException;
import com.workspaceba.service.AuthCookieService;
import com.workspaceba.service.AuthService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Tag(name = "Authentication", description = "Register, login, refresh and logout through Supabase Auth.")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final AuthCookieService authCookieService;

    @GetMapping("/csrf")
    public CsrfResponse csrf(@Parameter(hidden = true) CsrfToken csrfToken) {
        return new CsrfResponse(csrfToken.getHeaderName(), csrfToken.getToken());
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public RegisterResponse register(@Valid @RequestBody RegisterRequest request) {
        return authService.register(request);
    }

    @PostMapping("/login")
    public AuthResponse login(
            @Valid @RequestBody LoginRequest request, HttpServletResponse response) {
        AuthService.AuthSession session = authService.login(request);
        authCookieService.writeRefreshCookie(response, session.refreshToken());
        return session.response();
    }

    @PostMapping("/refresh")
    public AuthResponse refresh(
            @Parameter(hidden = true)
            @CookieValue(name = AuthCookieService.REFRESH_COOKIE, required = false) String refreshToken,
            HttpServletResponse response) {
        try {
            AuthService.AuthSession session = authService.refresh(refreshToken);
            authCookieService.writeRefreshCookie(response, session.refreshToken());
            return session.response();
        } catch (AuthException exception) {
            if (exception.getStatus().is4xxClientError()) {
                authCookieService.clearRefreshCookie(response);
            }
            throw exception;
        } catch (ResponseStatusException exception) {
            if (exception.getStatusCode().is4xxClientError()) {
                authCookieService.clearRefreshCookie(response);
            }
            throw exception;
        }
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(
            @Parameter(hidden = true)
            @CookieValue(name = AuthCookieService.REFRESH_COOKIE, required = false) String refreshToken,
            HttpServletResponse response) {
        try {
            authService.logout(refreshToken);
        } finally {
            authCookieService.clearRefreshCookie(response);
        }
    }

    public record CsrfResponse(String headerName, String token) {
    }
}
