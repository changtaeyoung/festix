package com.festix.festix.domain.user.dto;

import com.festix.festix.domain.user.entity.User;

public record UserResponse(Long userId, String customId) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getCustomId());
    }
}
