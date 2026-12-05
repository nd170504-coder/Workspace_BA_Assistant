package com.workspaceba.service;

import com.workspaceba.dto.request.LoginRequest;
import com.workspaceba.dto.request.RegisterRequest;
import com.workspaceba.dto.response.AuthResponse;
import com.workspaceba.dto.response.RegisterResponse;
import com.workspaceba.dto.response.UserResponse;
import com.workspaceba.exception.AuthException;
import com.workspaceba.integration.supabase.SupabaseAuthClient;
import com.workspaceba.integration.supabase.SupabaseTokenResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final SupabaseAuthClient supabaseAuthClient;
    private final JwtDecoder jwtDecoder;
    private final UserService userService;

    public RegisterResponse register(RegisterRequest request) {
        boolean confirmationRequired = supabaseAuthClient.register(request);
        return new RegisterResponse(
                confirmationRequired
                        ? "Registration received. Check your email to confirm, then sign in."
                        : "Registration received. You can now sign in.",
                confirmationRequired);
    }

    public AuthSession login(LoginRequest request) {
        return prepareSession(supabaseAuthClient.login(request));
    }

    public AuthSession refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new AuthException(HttpStatus.UNAUTHORIZED,
                    "SESSION_REQUIRED", "Please sign in.");
        }
        return prepareSession(supabaseAuthClient.refresh(refreshToken));
    }

    public void logout(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        try {
            // This also allows logout after the browser's access token has expired.
            SupabaseTokenResponse session = supabaseAuthClient.refresh(refreshToken);
            supabaseAuthClient.logout(session.accessToken());
        } catch (AuthException exception) {
            if (exception.getStatus() != HttpStatus.UNAUTHORIZED) {
                throw exception;
            }
        }
    }

    private AuthSession prepareSession(SupabaseTokenResponse session) {
        try {
            Jwt jwt = jwtDecoder.decode(session.accessToken());
            UserResponse user = userService.syncCurrentUser(jwt);
            return new AuthSession(new AuthResponse(
                    session.accessToken(), session.tokenType(), session.expiresIn(), user),
                    session.refreshToken());
        } catch (RuntimeException exception) {
            try {
                supabaseAuthClient.logout(session.accessToken());
            } catch (RuntimeException ignored) {
                // Preserve the original error without exposing tokens or provider details.
            }
            if (exception instanceof JwtException) {
                throw new AuthException(HttpStatus.BAD_GATEWAY,
                        "AUTH_INVALID_TOKEN", "Authentication service returned an invalid token.");
            }
            throw exception;
        }
    }

    public record AuthSession(AuthResponse response, String refreshToken) {
        @Override
        public String toString() {
            return "AuthSession[tokens=REDACTED]";
        }
    }
}
