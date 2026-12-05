package com.workspaceba.repository;

import com.workspaceba.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, String> {

    Optional<User> findBySupabaseUserId(String supabaseUserId);

    boolean existsByEmailIgnoreCase(String email);
}
