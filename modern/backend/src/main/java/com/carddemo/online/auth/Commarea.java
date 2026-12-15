package com.carddemo.online.auth;

/**
 * Modern representation of CARDDEMO-COMMAREA (COCOM01Y.cpy).
 */
public record Commarea(
        String fromTranId,
        String fromProgram,
        String toTranId,
        String toProgram,
        String userId,
        String userType,
        int pgmContext
) {
    public static final String USER_TYPE_ADMIN = "A";
    public static final String USER_TYPE_REGULAR = "U";
    public static final int PGM_CONTEXT_ENTER = 0;
    public static final int PGM_CONTEXT_REENTER = 1;

    public boolean isAdmin() {
        return USER_TYPE_ADMIN.equalsIgnoreCase(userType);
    }

    public boolean isRegularUser() {
        return USER_TYPE_REGULAR.equalsIgnoreCase(userType);
    }
}
