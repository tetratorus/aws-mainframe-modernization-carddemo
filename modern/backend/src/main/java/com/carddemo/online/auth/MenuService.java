package com.carddemo.online.auth;

import java.util.List;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Port of COMEN01C.cbl (CM00 / COMEN02Y.cpy) and COADM01C.cbl (CA00 / COADM02Y.cpy).
 */
@Service
public class MenuService {

    public static final String MENU_TYPE_MAIN = "main";
    public static final String MENU_TYPE_ADMIN = "admin";

    public static final String MSG_INVALID_OPTION = "Please enter a valid option number...";
    public static final String MSG_NO_ACCESS_ADMIN = RoleGuard.MSG_NO_ACCESS_ADMIN_ONLY;
    public static final String MSG_ADMIN_NOT_INSTALLED = "This option is not installed ...";

    /**
     * Regular User Main Menu options from COMEN02Y.cpy (CDEMO-MENU-OPT-COUNT = 11).
     */
    private static final List<MenuOption> MAIN_MENU_OPTIONS = List.of(
            new MenuOption(1, "01", "Account View", "COACTVWC", "U", "/accounts/view", true),
            new MenuOption(2, "02", "Account Update", "COACTUPC", "U", "/accounts/update", true),
            new MenuOption(3, "03", "Credit Card List", "COCRDLIC", "U", "/cards", true),
            new MenuOption(4, "04", "Credit Card View", "COCRDSLC", "U", "/cards/view", true),
            new MenuOption(5, "05", "Credit Card Update", "COCRDUPC", "U", "/cards/update", true),
            new MenuOption(6, "06", "Transaction List", "COTRN00C", "U", "/transactions", true),
            new MenuOption(7, "07", "Transaction View", "COTRN01C", "U", "/transactions/view", true),
            new MenuOption(8, "08", "Transaction Add", "COTRN02C", "U", "/transactions/add", true),
            new MenuOption(9, "09", "Transaction Reports", "CORPT00C", "U", "/reports", true),
            new MenuOption(10, "10", "Bill Payment", "COBIL00C", "U", "/bill-payment", true),
            new MenuOption(11, "11", "Pending Authorization View", "COPAUS0C", "U", "/authorizations", false)
    );

    /**
     * Admin Menu options from COADM02Y.cpy (CDEMO-ADMIN-OPT-COUNT = 6).
     */
    private static final List<MenuOption> ADMIN_MENU_OPTIONS = List.of(
            new MenuOption(1, "01", "User List (Security)", "COUSR00C", "A", "/admin/users", true),
            new MenuOption(2, "02", "User Add (Security)", "COUSR01C", "A", "/admin/users/add", true),
            new MenuOption(3, "03", "User Update (Security)", "COUSR02C", "A", "/admin/users/update", true),
            new MenuOption(4, "04", "User Delete (Security)", "COUSR03C", "A", "/admin/users/delete", true),
            new MenuOption(5, "05", "Transaction Type List/Update (Db2)", "COTRTLIC", "A", "/admin/transaction-types", false),
            new MenuOption(6, "06", "Transaction Type Maintenance (Db2)", "COTRTUPC", "A", "/admin/transaction-types/maintenance", false)
    );

    private final AuthSessionStore sessionStore;
    private final RoleGuard roleGuard;

    public MenuService(AuthSessionStore sessionStore, RoleGuard roleGuard) {
        this.sessionStore = sessionStore;
        this.roleGuard = roleGuard;
    }

    public MenuResponse getMenuForSession(AuthSession session, String requestedType) {
        String resolvedType = resolveMenuType(session, requestedType);
        if (MENU_TYPE_ADMIN.equals(resolvedType)) {
            return getAdminMenu(session);
        }
        return getMainMenu(session);
    }

    public MenuResponse getMainMenu(AuthSession session) {
        // COMEN01C lines 87-90: transition COMMAREA context to REENTER when screen is sent
        Commarea updated = new Commarea(
                session.commarea().fromTranId(),
                session.commarea().fromProgram(),
                AuthService.TRAN_MAIN_MENU,
                AuthService.PGM_MAIN_MENU,
                session.user().userId(),
                session.user().userType(),
                Commarea.PGM_CONTEXT_REENTER
        );
        sessionStore.updateCommarea(session.token(), updated);

        return new MenuResponse(
                MENU_TYPE_MAIN,
                "Main Menu",
                AuthService.TRAN_MAIN_MENU,
                AuthService.PGM_MAIN_MENU,
                ScreenHeader.forProgram(AuthService.TRAN_MAIN_MENU, AuthService.PGM_MAIN_MENU),
                session.user(),
                updated,
                MAIN_MENU_OPTIONS
        );
    }

    public MenuResponse getAdminMenu(AuthSession session) {
        roleGuard.requireAdmin(session);

        // COADM01C lines 91-94: transition COMMAREA context to REENTER when screen is sent
        Commarea updated = new Commarea(
                session.commarea().fromTranId(),
                session.commarea().fromProgram(),
                AuthService.TRAN_ADMIN_MENU,
                AuthService.PGM_ADMIN_MENU,
                session.user().userId(),
                session.user().userType(),
                Commarea.PGM_CONTEXT_REENTER
        );
        sessionStore.updateCommarea(session.token(), updated);

        return new MenuResponse(
                MENU_TYPE_ADMIN,
                "Admin Menu",
                AuthService.TRAN_ADMIN_MENU,
                AuthService.PGM_ADMIN_MENU,
                ScreenHeader.forProgram(AuthService.TRAN_ADMIN_MENU, AuthService.PGM_ADMIN_MENU),
                session.user(),
                updated,
                ADMIN_MENU_OPTIONS
        );
    }

    public MenuSelectResponse selectOption(AuthSession session, MenuSelectRequest request) {
        String resolvedType = resolveMenuType(session, request != null ? request.menuType() : null);
        String rawOption = request != null ? request.option() : null;

        if (MENU_TYPE_ADMIN.equals(resolvedType)) {
            roleGuard.requireAdmin(session);
            return selectAdminOption(session, rawOption);
        }
        return selectMainOption(session, rawOption);
    }

    private MenuSelectResponse selectMainOption(AuthSession session, String rawOption) {
        int optionNum = parseAndValidateOption(rawOption, MAIN_MENU_OPTIONS.size());
        MenuOption selected = MAIN_MENU_OPTIONS.get(optionNum - 1);

        // COMEN01C lines 136-143: Regular user cannot invoke Admin-only option
        if (Commarea.USER_TYPE_REGULAR.equalsIgnoreCase(session.user().userType())
                && Commarea.USER_TYPE_ADMIN.equalsIgnoreCase(selected.requiredUserType())) {
            throw new AuthException(HttpStatus.FORBIDDEN, MSG_NO_ACCESS_ADMIN, "option");
        }

        // COMEN01C lines 147-168: COPAUS0C INQUIRE PROGRAM check
        if ("COPAUS0C".equals(selected.programName()) && !selected.installed()) {
            String msg = "This option " + selected.name() + " is not installed...";
            return new MenuSelectResponse(
                    selected.optionNumber(),
                    selected.name(),
                    selected.programName(),
                    selected.route(),
                    false,
                    msg,
                    "red",
                    session.commarea()
            );
        }

        // COMEN01C lines 169-176: DUMMY* coming soon message
        if (selected.programName().startsWith("DUMMY")) {
            String firstWord = selected.name().split(" ")[0];
            String msg = "This option " + firstWord + "is coming soon ...";
            return new MenuSelectResponse(
                    selected.optionNumber(),
                    selected.name(),
                    selected.programName(),
                    selected.route(),
                    false,
                    msg,
                    "green",
                    session.commarea()
            );
        }

        // COMEN01C lines 178-187: update COMMAREA before XCTL
        Commarea nextCommarea = new Commarea(
                AuthService.TRAN_MAIN_MENU,
                AuthService.PGM_MAIN_MENU,
                null,
                selected.programName(),
                session.user().userId(),
                session.user().userType(),
                Commarea.PGM_CONTEXT_ENTER
        );
        sessionStore.updateCommarea(session.token(), nextCommarea);

        return new MenuSelectResponse(
                selected.optionNumber(),
                selected.name(),
                selected.programName(),
                selected.route(),
                true,
                null,
                null,
                nextCommarea
        );
    }

    private MenuSelectResponse selectAdminOption(AuthSession session, String rawOption) {
        int optionNum = parseAndValidateOption(rawOption, ADMIN_MENU_OPTIONS.size());
        MenuOption selected = ADMIN_MENU_OPTIONS.get(optionNum - 1);

        // COADM01C lines 141-158 & PGMIDERR-ERR-PARA lines 270-284
        if (selected.programName().startsWith("DUMMY") || !selected.installed()) {
            return new MenuSelectResponse(
                    selected.optionNumber(),
                    selected.name(),
                    selected.programName(),
                    selected.route(),
                    false,
                    MSG_ADMIN_NOT_INSTALLED,
                    "green",
                    session.commarea()
            );
        }

        // COADM01C lines 142-148: update COMMAREA before XCTL
        Commarea nextCommarea = new Commarea(
                AuthService.TRAN_ADMIN_MENU,
                AuthService.PGM_ADMIN_MENU,
                null,
                selected.programName(),
                session.user().userId(),
                session.user().userType(),
                Commarea.PGM_CONTEXT_ENTER
        );
        sessionStore.updateCommarea(session.token(), nextCommarea);

        return new MenuSelectResponse(
                selected.optionNumber(),
                selected.name(),
                selected.programName(),
                selected.route(),
                true,
                null,
                null,
                nextCommarea
        );
    }

    /**
     * Exact COBOL option parsing from COMEN01C (lines 117-134) and COADM01C (lines 121-138):
     * trim trailing spaces, right-justify into 2-char field, replace spaces with '0', verify numeric & 1..maxOption.
     */
    int parseAndValidateOption(String rawOption, int maxOption) {
        if (rawOption == null) {
            throw new AuthException(HttpStatus.BAD_REQUEST, MSG_INVALID_OPTION, "option");
        }
        String trimmed = rawOption.trim();
        if (trimmed.isEmpty() || trimmed.length() > 2) {
            throw new AuthException(HttpStatus.BAD_REQUEST, MSG_INVALID_OPTION, "option");
        }
        String zeroPadded = trimmed.length() == 1 ? "0" + trimmed : trimmed;
        if (!Character.isDigit(zeroPadded.charAt(0)) || !Character.isDigit(zeroPadded.charAt(1))) {
            throw new AuthException(HttpStatus.BAD_REQUEST, MSG_INVALID_OPTION, "option");
        }
        int parsed = Integer.parseInt(zeroPadded);
        if (parsed <= 0 || parsed > maxOption) {
            throw new AuthException(HttpStatus.BAD_REQUEST, MSG_INVALID_OPTION, "option");
        }
        return parsed;
    }

    private String resolveMenuType(AuthSession session, String requestedType) {
        if (requestedType == null || requestedType.isBlank()) {
            return Commarea.USER_TYPE_ADMIN.equalsIgnoreCase(session.user().userType())
                    ? MENU_TYPE_ADMIN
                    : MENU_TYPE_MAIN;
        }
        String normalized = requestedType.trim().toLowerCase(Locale.ROOT);
        if (MENU_TYPE_ADMIN.equals(normalized) || MENU_TYPE_MAIN.equals(normalized)) {
            return normalized;
        }
        throw new AuthException(HttpStatus.BAD_REQUEST, MSG_INVALID_OPTION, "menuType");
    }
}
