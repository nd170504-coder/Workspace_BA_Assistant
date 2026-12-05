package com.workspaceba.dto.response;

import com.workspaceba.entity.User;
import com.workspaceba.entity.enums.UserStatus;

import java.time.Instant;

public record UserResponse(
        String id,
        String supabaseUserId,
        String email,
        String displayName,
        String avatarUrl,
        UserStatus status,
        Instant createdAt,
        Instant updatedAt) {

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getSupabaseUserId(),
                user.getEmail(),
                user.getDisplayName(),
                user.getAvatarUrl(),
                user.getStatus(),
                user.getCreatedAt(),
                user.getUpdatedAt());
    }
}
