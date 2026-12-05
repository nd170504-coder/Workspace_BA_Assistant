package com.workspaceba.integration.supabase;

import com.workspaceba.dto.request.LoginRequest;
import com.workspaceba.dto.request.RegisterRequest;
import com.workspaceba.exception.AuthException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class SupabaseAuthClientTest {

    private MockRestServiceServer server;
    private SupabaseAuthClient client;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder()
                .baseUrl("https://example.supabase.co/auth/v1")
                .defaultHeader("apikey", "sb_publishable_test");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new SupabaseAuthClient(
                builder.build(), "sb_publishable_test", "http://localhost:5173/auth/callback");
    }

    private String session() {
        return "{\"access_token\":\"access\",\"refresh_token\":\"refresh\","
                + "\"expires_in\":3600,\"token_type\":\"bearer\",\"user\":{\"id\":\"subject\"}}";
    }

    @Test
    void loginUsesPasswordGrantAndPublicApiKey() {
        server.expect(requestTo("https://example.supabase.co/auth/v1/token?grant_type=password"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("apikey", "sb_publishable_test"))
                .andExpect(content().json("{\"email\":\"member@example.com\",\"password\":\"password123\"}"))
                .andRespond(withSuccess(session(), MediaType.APPLICATION_JSON));

        assertEquals("refresh", client.login(
                new LoginRequest("Member@Example.com", "password123")).refreshToken());
        server.verify();
    }

    @Test
    void registrationPassesMetadataAndRequestsEmailConfirmationRedirect() {
        server.expect(requestTo(startsWith("https://example.supabase.co/auth/v1/signup?redirect_to=")))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("{\"email\":\"member@example.com\",\"password\":\"password123\","
                        + "\"data\":{\"display_name\":\"Member\"}}"))
                .andRespond(withSuccess("{\"id\":\"subject\",\"email\":\"member@example.com\"}",
                        MediaType.APPLICATION_JSON));

        assertTrue(client.register(new RegisterRequest(
                "member@example.com", "password123", "Member")));
        server.verify();
    }

    @Test
    void refreshUsesOnlyRefreshGrant() {
        server.expect(requestTo("https://example.supabase.co/auth/v1/token?grant_type=refresh_token"))
                .andExpect(content().json("{\"refresh_token\":\"old-refresh\"}"))
                .andRespond(withSuccess(session(), MediaType.APPLICATION_JSON));

        assertEquals("access", client.refresh("old-refresh").accessToken());
        server.verify();
    }

    @Test
    void logoutExplicitlyUsesLocalScope() {
        server.expect(requestTo("https://example.supabase.co/auth/v1/logout?scope=local"))
                .andExpect(header("Authorization", "Bearer access"))
                .andRespond(withNoContent());

        client.logout("access");
        server.verify();
    }

    @Test
    void credentialsAndProviderBodiesAreNotLeakedOnFailure() {
        server.expect(anything()).andRespond(withStatus(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error_code\":\"invalid_credentials\",\"msg\":\"password123 provider-details\"}"));

        AuthException error = assertThrows(AuthException.class,
                () -> client.login(new LoginRequest("member@example.com", "password123")));

        assertEquals(HttpStatus.UNAUTHORIZED, error.getStatus());
        assertEquals("INVALID_CREDENTIALS", error.getCode());
        assertFalse(error.getMessage().contains("password123"));
        assertNull(error.getCause());
        server.verify();
    }

    @Test
    void emailConfirmationErrorIsActionable() {
        server.expect(anything()).andRespond(withStatus(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"error_code\":\"email_not_confirmed\"}"));

        AuthException error = assertThrows(AuthException.class,
                () -> client.login(new LoginRequest("member@example.com", "password123")));

        assertEquals(HttpStatus.FORBIDDEN, error.getStatus());
        assertEquals("EMAIL_NOT_CONFIRMED", error.getCode());
    }

    @Test
    void malformedSessionResponseIsRejected() {
        server.expect(anything()).andRespond(withSuccess(
                "{\"access_token\":\"access\",\"expires_in\":3600}", MediaType.APPLICATION_JSON));
        AuthException error = assertThrows(AuthException.class, () -> client.refresh("old"));
        assertEquals(HttpStatus.BAD_GATEWAY, error.getStatus());
    }

    @Test
    void missingPublishableKeyDoesNotCallProvider() {
        RestClient unused = RestClient.builder().baseUrl("https://example.supabase.co").build();
        SupabaseAuthClient unconfigured = new SupabaseAuthClient(unused, "",
                "http://localhost:5173/auth/callback");
        AuthException error = assertThrows(AuthException.class,
                () -> unconfigured.login(new LoginRequest("member@example.com", "password123")));
        assertEquals("AUTH_NOT_CONFIGURED", error.getCode());
    }
}
