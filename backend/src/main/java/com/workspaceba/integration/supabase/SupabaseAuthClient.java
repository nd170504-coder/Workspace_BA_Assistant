package com.workspaceba.integration.supabase;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.workspaceba.dto.request.LoginRequest;
import com.workspaceba.dto.request.RegisterRequest;
import com.workspaceba.exception.AuthException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;

import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

@Component
public class SupabaseAuthClient {

    private final RestClient client;
    private final String publishableKey;
    private final String confirmationRedirectUrl;

    public SupabaseAuthClient(
            @Qualifier("supabaseAuthRestClient") RestClient client,
            @Value("${app.supabase.publishable-key}") String publishableKey,
            @Value("${app.auth.confirmation-redirect-url}") String confirmationRedirectUrl) {
        this.client = client;
        this.publishableKey = publishableKey;
        this.confirmationRedirectUrl = confirmationRedirectUrl;
    }

    public boolean register(RegisterRequest request) {
        SupabaseTokenResponse result = execute("register", () -> client.post()
                .uri(builder -> builder.path("/signup")
                        .queryParam("redirect_to", confirmationRedirectUrl).build())
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "email", normalizedEmail(request.email()),
                        "password", request.password(),
                        "data", Map.of("display_name", request.displayName().strip())))
                .retrieve()
                .body(SupabaseTokenResponse.class));
        if (result == null) {
            throw invalidResponse();
        }
        return result.accessToken() == null || result.accessToken().isBlank();
    }

    public SupabaseTokenResponse login(LoginRequest request) {
        return requireSession(execute("login", () -> client.post()
                .uri("/token?grant_type=password")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("email", normalizedEmail(request.email()),
                        "password", request.password()))
                .retrieve()
                .body(SupabaseTokenResponse.class)));
    }

    public SupabaseTokenResponse refresh(String refreshToken) {
        return requireSession(execute("refresh", () -> client.post()
                .uri("/token?grant_type=refresh_token")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("refresh_token", refreshToken))
                .retrieve()
                .body(SupabaseTokenResponse.class)));
    }

    public void logout(String accessToken) {
        execute("logout", () -> {
            client.post()
                    .uri("/logout?scope=local")
                    .headers(headers -> headers.setBearerAuth(accessToken))
                    .retrieve()
                    .toBodilessEntity();
            return null;
        });
    }

    private <T> T execute(String operation, Supplier<T> action) {
        if (publishableKey == null || publishableKey.isBlank()) {
            throw new AuthException(HttpStatus.SERVICE_UNAVAILABLE,
                    "AUTH_NOT_CONFIGURED", "Supabase Auth API key is not configured.");
        }
        try {
            return action.get();
        } catch (RestClientResponseException exception) {
            throw mappedError(operation, exception);
        } catch (ResourceAccessException exception) {
            throw new AuthException(HttpStatus.SERVICE_UNAVAILABLE,
                    "AUTH_UNAVAILABLE", "Authentication service is temporarily unavailable.");
        } catch (RestClientException exception) {
            throw invalidResponse();
        }
    }

    private static AuthException mappedError(
            String operation, RestClientResponseException exception) {
        int status = exception.getStatusCode().value();
        String providerCode = "";
        try {
            ProviderError error = exception.getResponseBodyAs(ProviderError.class);
            if (error != null && error.errorCode() != null) {
                providerCode = error.errorCode();
            }
        } catch (RuntimeException ignored) {
            // Never return raw provider response bodies or credentials to clients.
        }

        if (status == 429) {
            return new AuthException(HttpStatus.TOO_MANY_REQUESTS,
                    "AUTH_RATE_LIMITED", "Too many requests. Please try again later.");
        }
        if ("email_not_confirmed".equals(providerCode)) {
            return new AuthException(HttpStatus.FORBIDDEN,
                    "EMAIL_NOT_CONFIRMED", "Confirm your email before signing in.");
        }
        if ("refresh".equals(operation) && (status == 400 || status == 401 || status == 403)) {
            return new AuthException(HttpStatus.UNAUTHORIZED,
                    "SESSION_EXPIRED", "Your session has expired. Please sign in again.");
        }
        if ("logout".equals(operation) && (status == 401 || status == 403)) {
            return new AuthException(HttpStatus.UNAUTHORIZED,
                    "SESSION_EXPIRED", "The session is no longer valid.");
        }
        if ("login".equals(operation) && (status == 400 || status == 422)) {
            return new AuthException(HttpStatus.UNAUTHORIZED,
                    "INVALID_CREDENTIALS", "Email or password is incorrect.");
        }
        if ("register".equals(operation) && (status == 400 || status == 422)) {
            return new AuthException(HttpStatus.BAD_REQUEST,
                    "REGISTRATION_FAILED", "Registration could not be completed. Check your details.");
        }
        return new AuthException(HttpStatus.SERVICE_UNAVAILABLE,
                "AUTH_UNAVAILABLE", "Authentication service is temporarily unavailable.");
    }

    private static SupabaseTokenResponse requireSession(SupabaseTokenResponse session) {
        if (session == null || session.accessToken() == null || session.accessToken().isBlank()
                || session.refreshToken() == null || session.refreshToken().isBlank()
                || session.expiresIn() == null || session.expiresIn() <= 0
                || !"bearer".equalsIgnoreCase(session.tokenType())) {
            throw invalidResponse();
        }
        return session;
    }

    private static AuthException invalidResponse() {
        return new AuthException(HttpStatus.BAD_GATEWAY,
                "AUTH_INVALID_RESPONSE", "Authentication service returned an invalid response.");
    }

    private static String normalizedEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ProviderError(@JsonProperty("error_code") String errorCode) {
    }
}
