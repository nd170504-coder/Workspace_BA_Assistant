package com.workspaceba.controller;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import com.workspaceba.dto.response.UserResponse;
import com.workspaceba.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Users", description = "Current authenticated user profile.")
@RestController
@RequestMapping("/api/users/me")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @GetMapping
    public UserResponse getCurrentUser(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt) {
        return userService.getCurrentUser(jwt);
    }

    @PostMapping("/sync")
    public UserResponse syncCurrentUser(@Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt) {
        return userService.syncCurrentUser(jwt);
    }
}
