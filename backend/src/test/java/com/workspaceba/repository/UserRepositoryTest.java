package com.workspaceba.repository;

import com.workspaceba.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class UserRepositoryTest {

    @Autowired
    private UserRepository repository;

    @Test
    void persistsGeneratedStringIdAndFindsExternalIdentity() {
        User user = repository.saveAndFlush(User.builder()
                .supabaseUserId("5e0fdcac-9371-4dc0-9bb2-3fcb366cff1c")
                .email("member@example.com").displayName("Member").build());

        assertNotNull(user.getId());
        assertEquals(36, user.getId().length());
        assertEquals(user.getId(), repository.findBySupabaseUserId(
                user.getSupabaseUserId()).orElseThrow().getId());
        assertTrue(repository.existsByEmailIgnoreCase("MEMBER@example.com"));
    }

    @Test
    void databaseRejectsDuplicateExternalIdentity() {
        String subject = "397874b5-11f0-4f80-913c-e8b7437ce8ed";
        repository.saveAndFlush(User.builder().supabaseUserId(subject)
                .email("first@example.com").displayName("First").build());

        assertThrows(DataIntegrityViolationException.class,
                () -> repository.saveAndFlush(User.builder().supabaseUserId(subject)
                        .email("second@example.com").displayName("Second").build()));
    }
}
