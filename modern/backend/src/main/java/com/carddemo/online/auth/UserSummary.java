package com.carddemo.online.auth;

import com.carddemo.shared.entity.User;

public record UserSummary(
        String userId,
        String firstName,
        String lastName,
        String userType
) {
    public static UserSummary fromEntity(User user) {
        return new UserSummary(
                user.getUserId(),
                user.getFirstName(),
                user.getLastName(),
                user.getUserType()
        );
    }
}
