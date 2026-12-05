package com.workspaceba.controller;

import com.workspaceba.config.SecurityConfig;
import com.workspaceba.dto.response.UserResponse;
import com.workspaceba.entity.enums.UserStatus;
import com.workspaceba.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(value = UserController.class, properties = {
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=https://example.supabase.co/auth/v1",
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=https://example.supabase.co/auth/v1/.well-known/jwks.json",
        "app.cors.allowed-origin=http://localhost:5173"
})
@Import(SecurityConfig.class)
class UserControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void missingBearerTokenCannotAccessEitherEndpoint() throws Exception {
        mvc.perform(get("/api/users/me")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/users/me/sync")).andExpect(status().isUnauthorized());
        verifyNoInteractions(userService);
    }

    @Test
    void invalidBearerTokenIsRejected() throws Exception {
        when(jwtDecoder.decode("bad-token")).thenThrow(new BadJwtException("Invalid token"));

        mvc.perform(get("/api/users/me").header("Authorization", "Bearer bad-token"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(userService);
    }

    @Test
    void validAuthenticationCanReadAndProvisionProfile() throws Exception {
        UserResponse response = new UserResponse(
                "internal-id", "supabase-id", "member@example.com", "Member",
                null, UserStatus.ACTIVE, null, null);
        when(userService.getCurrentUser(any())).thenReturn(response);
        when(userService.syncCurrentUser(any())).thenReturn(response);

        mvc.perform(get("/api/users/me").with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("internal-id"));
        mvc.perform(post("/api/users/me/sync").with(jwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.supabaseUserId").value("supabase-id"));
    }

    @Test
    void allowsFrontendPreflightAndRejectsOtherOrigins() throws Exception {
        mvc.perform(options("/api/users/me")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET")
                        .header("Access-Control-Request-Headers", "authorization"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
        mvc.perform(options("/api/users/me")
                        .header("Origin", "https://attacker.example")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
    }
}
