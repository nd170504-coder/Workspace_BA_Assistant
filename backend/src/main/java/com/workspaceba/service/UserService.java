package com.workspaceba.service;

import com.workspaceba.dto.response.UserResponse;
import com.workspaceba.entity.User;
import com.workspaceba.entity.enums.UserStatus;
import com.workspaceba.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(Jwt jwt) {
        User user = userRepository.findBySupabaseUserId(jwt.getSubject())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Profile not found. Call POST /api/users/me/sync first."));
        requireActive(user);
        return UserResponse.from(user);
    }

    // Idempotent provisioning: existing profiles are not overwritten by JWT metadata.
    @Transactional
    public UserResponse syncCurrentUser(Jwt jwt) {
        User existing = userRepository.findBySupabaseUserId(jwt.getSubject()).orElse(null);
        if (existing != null) {
            requireActive(existing);
            return UserResponse.from(existing);
        }

        String email = jwt.getClaimAsString("email");
        if (email == null || email.isBlank() || email.length() > 255) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "A valid email claim is required.");
        }
        email = email.strip().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            // Matching email alone must never attach a different auth identity.
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Email is already linked to another profile.");
        }

        Map<String, Object> metadata = jwt.getClaimAsMap("user_metadata");
        String displayName = metadataText(metadata, "display_name");
        if (displayName == null) {
            displayName = metadataText(metadata, "full_name");
        }
        if (displayName == null) {
            displayName = email;
        }
        if (displayName.length() > 100) {
            displayName = displayName.substring(0, 100);
        }

        User user = User.builder()
                .supabaseUserId(jwt.getSubject())
                .email(email)
                .displayName(displayName)
                .status(UserStatus.ACTIVE)
                .build();
        return UserResponse.from(userRepository.saveAndFlush(user));
    }

    private static String metadataText(Map<String, Object> metadata, String key) {
        if (metadata == null || !(metadata.get(key) instanceof String value)) {
            return null;
        }
        return value.isBlank() ? null : value.strip();
    }

    private static void requireActive(User user) {
        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account is suspended.");
        }
    }
}
