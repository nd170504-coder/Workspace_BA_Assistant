package com.workspaceba.controller;

import com.workspaceba.config.SecurityConfig;
import com.workspaceba.dto.response.AuthResponse;
import com.workspaceba.dto.response.RegisterResponse;
import com.workspaceba.exception.AuthException;
import com.workspaceba.service.AuthCookieService;
import com.workspaceba.service.AuthService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(value = AuthController.class, properties = {
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=https://example.supabase.co/auth/v1",
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=https://example.supabase.co/auth/v1/.well-known/jwks.json",
        "app.cors.allowed-origin=http://localhost:5173",
        "app.auth.cookie-secure=false",
        "app.auth.cookie-same-site=Lax",
        "app.auth.refresh-cookie-max-age-days=30"
})
@Import({SecurityConfig.class, AuthCookieService.class})
class AuthControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private Csrf csrf() throws Exception {
        var response = mvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(cookie().httpOnly("XSRF-TOKEN", true))
                .andReturn().getResponse();
        String token = JsonMapper.builder().build().readTree(response.getContentAsString())
                .get("token").asText();
        return new Csrf(response.getCookie("XSRF-TOKEN"), token);
    }

    private AuthService.AuthSession session(String refreshToken) {
        return new AuthService.AuthSession(
                new AuthResponse("access-token", "bearer", 3600, null), refreshToken);
    }

    @Test
    void authWritesRequireCsrfEvenWithoutAuthentication() throws Exception {
        for (String operation : new String[]{"register", "login", "refresh", "logout"}) {
            mvc.perform(post("/api/auth/" + operation)
                            .contentType("application/json").content("{}"))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(authService);
    }

    @Test
    void loginUsesRealCsrfExchangeAndKeepsRefreshTokenOutOfBody() throws Exception {
        Csrf csrf = csrf();
        when(authService.login(any())).thenReturn(session("private-refresh-token"));

        mvc.perform(post("/api/auth/login").cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType("application/json")
                        .content("{\"email\":\"member@example.com\",\"password\":\"password123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("access-token"))
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(cookie().value("workspaceba_refresh", "private-refresh-token"))
                .andExpect(cookie().httpOnly("workspaceba_refresh", true))
                .andExpect(cookie().path("workspaceba_refresh", "/api/auth"))
                .andExpect(header().string("Set-Cookie", containsString("SameSite=Lax")))
                .andExpect(header().string("Cache-Control", containsString("no-store")));
    }

    @Test
    void csrfHeaderWithoutMatchingCookieIsRejected() throws Exception {
        Csrf csrf = csrf();
        mvc.perform(post("/api/auth/login")
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType("application/json")
                        .content("{\"email\":\"member@example.com\",\"password\":\"password123\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(authService);
    }

    @Test
    void registrationAcceptsValidInputAndRejectsWeakPasswordWithoutEchoingIt() throws Exception {
        Csrf csrf = csrf();
        when(authService.register(any())).thenReturn(
                new RegisterResponse("Check your email.", true));

        mvc.perform(post("/api/auth/register").cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType("application/json")
                        .content("{\"email\":\"member@example.com\",\"password\":\"password123\",\"displayName\":\"Member\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.emailConfirmationRequired").value(true));

        clearInvocations(authService);
        var invalid = mvc.perform(post("/api/auth/register").cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType("application/json")
                        .content("{\"email\":\"member@example.com\",\"password\":\"abc\",\"displayName\":\"Member\"}"))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertFalse(invalid.getResponse().getContentAsString().contains("\"abc\""));
        verifyNoInteractions(authService);
    }

    @Test
    void refreshReadsCookieAndRotatesIt() throws Exception {
        Csrf csrf = csrf();
        when(authService.refresh("old-refresh")).thenReturn(session("new-refresh"));

        mvc.perform(post("/api/auth/refresh")
                        .cookie(csrf.cookie(), new Cookie("workspaceba_refresh", "old-refresh"))
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isOk())
                .andExpect(cookie().value("workspaceba_refresh", "new-refresh"))
                .andExpect(jsonPath("$.refreshToken").doesNotExist());
    }

    @Test
    void invalidRefreshClearsCookieAndReturnsSafeError() throws Exception {
        Csrf csrf = csrf();
        when(authService.refresh("expired")).thenThrow(new AuthException(
                HttpStatus.UNAUTHORIZED, "SESSION_EXPIRED", "Please sign in again."));

        mvc.perform(post("/api/auth/refresh")
                        .cookie(csrf.cookie(), new Cookie("workspaceba_refresh", "expired"))
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isUnauthorized())
                .andExpect(cookie().maxAge("workspaceba_refresh", 0))
                .andExpect(jsonPath("$.code").value("SESSION_EXPIRED"));
    }

    @Test
    void logoutClearsCookieEvenIfProviderIsUnavailable() throws Exception {
        Csrf csrf = csrf();
        doThrow(new AuthException(HttpStatus.SERVICE_UNAVAILABLE,
                "AUTH_UNAVAILABLE", "Please try again later."))
                .when(authService).logout("refresh-token");

        mvc.perform(post("/api/auth/logout")
                        .cookie(csrf.cookie(), new Cookie("workspaceba_refresh", "refresh-token"))
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(cookie().maxAge("workspaceba_refresh", 0));
    }

    @Test
    void logoutWithoutSessionIsIdempotent() throws Exception {
        Csrf csrf = csrf();
        mvc.perform(post("/api/auth/logout").cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isNoContent())
                .andExpect(cookie().maxAge("workspaceba_refresh", 0));
        verify(authService).logout(null);
    }

    private record Csrf(Cookie cookie, String token) {
    }
}
