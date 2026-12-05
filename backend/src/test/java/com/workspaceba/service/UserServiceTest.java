package com.workspaceba.service;

import com.workspaceba.entity.User;
import com.workspaceba.entity.enums.UserStatus;
import com.workspaceba.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final String SUBJECT = "5e0fdcac-9371-4dc0-9bb2-3fcb366cff1c";

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private UserService service;

    private Jwt token(String email) {
        Jwt.Builder builder = Jwt.withTokenValue("verified-test-token")
                .header("alg", "ES256").subject(SUBJECT)
                .claim("user_metadata", Map.of(
                        "display_name", "Member", "role", "OWNER"));
        if (email != null) {
            builder.claim("email", email);
        }
        return builder.build();
    }

    @Test
    void provisionsProfileUsingVerifiedSubjectAndActiveStatus() {
        when(userRepository.findBySupabaseUserId(SUBJECT)).thenReturn(Optional.empty());
        when(userRepository.existsByEmailIgnoreCase("member@example.com")).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId("internal-id");
            return user;
        });

        var response = service.syncCurrentUser(token("Member@Example.com"));

        assertEquals(SUBJECT, response.supabaseUserId());
        assertEquals("internal-id", response.id());
        assertEquals("member@example.com", response.email());
        assertEquals("Member", response.displayName());
        assertEquals(UserStatus.ACTIVE, response.status());
    }

    @Test
    void repeatedSyncReturnsProfileWithoutOverwritingIt() {
        User user = User.builder().id("internal-id").supabaseUserId(SUBJECT)
                .email("member@example.com").displayName("Edited by user").build();
        when(userRepository.findBySupabaseUserId(SUBJECT)).thenReturn(Optional.of(user));

        assertEquals("Edited by user", service.syncCurrentUser(token("old@example.com")).displayName());

        verify(userRepository, never()).saveAndFlush(any());
        verify(userRepository, never()).existsByEmailIgnoreCase(anyString());
    }

    @Test
    void refusesToLinkAnExistingEmailToAnotherIdentity() {
        when(userRepository.findBySupabaseUserId(SUBJECT)).thenReturn(Optional.empty());
        when(userRepository.existsByEmailIgnoreCase("member@example.com")).thenReturn(true);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.syncCurrentUser(token("member@example.com")));

        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsSuspendedProfileForBothEndpoints() {
        User user = User.builder().status(UserStatus.SUSPENDED).build();
        when(userRepository.findBySupabaseUserId(SUBJECT)).thenReturn(Optional.of(user));

        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ResponseStatusException.class,
                        () -> service.getCurrentUser(token("member@example.com"))).getStatusCode());
        assertEquals(HttpStatus.FORBIDDEN,
                assertThrows(ResponseStatusException.class,
                        () -> service.syncCurrentUser(token("member@example.com"))).getStatusCode());
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void readDoesNotCreateMissingProfile() {
        when(userRepository.findBySupabaseUserId(SUBJECT)).thenReturn(Optional.empty());

        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(ResponseStatusException.class,
                        () -> service.getCurrentUser(token("member@example.com"))).getStatusCode());
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsProvisioningWithoutEmail() {
        when(userRepository.findBySupabaseUserId(SUBJECT)).thenReturn(Optional.empty());

        assertEquals(HttpStatus.BAD_REQUEST,
                assertThrows(ResponseStatusException.class,
                        () -> service.syncCurrentUser(token(null))).getStatusCode());
        verify(userRepository, never()).saveAndFlush(any());
    }
}
