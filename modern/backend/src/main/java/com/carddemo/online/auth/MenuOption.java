package com.carddemo.online.auth;

public record MenuOption(
        int optionNumber,
        String displayNumber,
        String name,
        String programName,
        String requiredUserType,
        String route,
        boolean installed
) {
}
