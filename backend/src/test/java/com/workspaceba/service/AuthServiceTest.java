package com.workspaceba.service;

import com.workspaceba.dto.request.LoginRequest;
import com.workspaceba.dto.response.UserResponse;
import com.workspaceba.entity.enums.UserStatus;
import com.workspaceba.exception.AuthException;
import com.workspaceba.integration.supabase.SupabaseAuthClient;
import com.workspaceba.integration.supabase.SupabaseTokenResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private SupabaseAuthClient client;
    @Mock
    private JwtDecoder decoder;
    @Mock
    private UserService users;
    @InjectMocks
    private AuthService service;

    private SupabaseTokenResponse tokens() {
        return new SupabaseTokenResponse("access", "refresh", 3600L, "bearer");
    }

    @Test
    void loginValidatesTokenAndProvisionsProfile() {
        Jwt jwt = Jwt.withTokenValue("access").header("alg", "ES256").subject("subject").build();
        UserResponse user = new UserResponse(
                "local", "subject", "member@example.com", "Member",
                null, UserStatus.ACTIVE, null, null);
        when(client.login(any())).thenReturn(tokens());
        when(decoder.decode("access")).thenReturn(jwt);
        when(users.syncCurrentUser(jwt)).thenReturn(user);

        var result = service.login(new LoginRequest("member@example.com", "password123"));

        assertEquals(user, result.response().user());
        assertEquals("refresh", result.refreshToken());
        verify(client, never()).logout(any());
    }

    @Test
    void profileFailureRevokesTheNewlyCreatedSession() {
        Jwt jwt = Jwt.withTokenValue("access").header("alg", "ES256").subject("subject").build();
        when(client.login(any())).thenReturn(tokens());
        when(decoder.decode("access")).thenReturn(jwt);
        when(users.syncCurrentUser(jwt)).thenThrow(
                new ResponseStatusException(HttpStatus.FORBIDDEN, "Account suspended."));

        assertThrows(ResponseStatusException.class,
                () -> service.login(new LoginRequest("member@example.com", "password123")));
        verify(client).logout("access");
    }

    @Test
    void invalidProviderTokenIsNotReturnedToFrontend() {
        when(client.login(any())).thenReturn(tokens());
        when(decoder.decode("access")).thenThrow(new BadJwtException("Invalid"));

        AuthException error = assertThrows(AuthException.class,
                () -> service.login(new LoginRequest("member@example.com", "password123")));

        assertEquals(HttpStatus.BAD_GATEWAY, error.getStatus());
        verify(client).logout("access");
        verifyNoInteractions(users);
    }

    @Test
    void missingRefreshCookieIsRejectedWithoutCallingProvider() {
        AuthException error = assertThrows(AuthException.class, () -> service.refresh(null));
        assertEquals(HttpStatus.UNAUTHORIZED, error.getStatus());
        verifyNoInteractions(client);
    }

    @Test
    void logoutRefreshesThenRevokesOnlyThatSession() {
        when(client.refresh("old-refresh")).thenReturn(tokens());
        service.logout("old-refresh");
        InOrder order = inOrder(client);
        order.verify(client).refresh("old-refresh");
        order.verify(client).logout("access");
    }

    @Test
    void alreadyExpiredLogoutIsSuccessfulButOutageIsReported() {
        when(client.refresh("expired")).thenThrow(new AuthException(
                HttpStatus.UNAUTHORIZED, "SESSION_EXPIRED", "Expired"));
        assertDoesNotThrow(() -> service.logout("expired"));

        when(client.refresh("outage")).thenThrow(new AuthException(
                HttpStatus.SERVICE_UNAVAILABLE, "AUTH_UNAVAILABLE", "Unavailable"));
        assertThrows(AuthException.class, () -> service.logout("outage"));
    }
}
