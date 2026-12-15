package com.carddemo.online.auth;

public record MenuSelectResponse(
        int selectedOption,
        String optionName,
        String targetProgram,
        String targetRoute,
        boolean installed,
        String message,
        String messageColor,
        Commarea commarea
) {
}
