package com.carddemo.online.users.dto;

public record UserUpdateRequest(
        String firstName,
        String lastName,
        String password,
        String userType
) {}
