package com.carddemo.online.auth;

import com.carddemo.shared.entity.User;
import com.carddemo.shared.repository.UserRepository;
import java.util.Locale;
import java.util.Optional;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Port of COSGN00C.cbl (Transaction CC00) — CardDemo Sign-On.
 */
@Service
public class AuthService {

    public static final String PGM_SIGNON = "COSGN00C";
    public static final String TRAN_SIGNON = "CC00";
    public static final String PGM_MAIN_MENU = "COMEN01C";
    public static final String TRAN_MAIN_MENU = "CM00";
    public static final String PGM_ADMIN_MENU = "COADM01C";
    public static final String TRAN_ADMIN_MENU = "CA00";

    public static final String MSG_ENTER_USER_ID = "Please enter User ID ...";
    public static final String MSG_ENTER_PASSWORD = "Please enter Password ...";
    public static final String MSG_WRONG_PASSWORD = "Wrong Password. Try again ...";
    public static final String MSG_USER_NOT_FOUND = "User not found. Try again ...";
    public static final String MSG_UNABLE_TO_VERIFY = "Unable to verify the User ...";
    public static final String MSG_THANK_YOU = "Thank you for using CardDemo application...";
    public static final String MSG_INVALID_KEY = "Invalid key pressed. Please see below...";

    private final UserRepository userRepository;
    private final AuthSessionStore sessionStore;

    public AuthService(UserRepository userRepository, AuthSessionStore sessionStore) {
        this.userRepository = userRepository;
        this.sessionStore = sessionStore;
    }

    public LoginResponse login(LoginRequest request) {
        String rawUserId = request != null ? request.userId() : null;
        String rawPassword = request != null ? request.password() : null;

        if (rawUserId == null || rawUserId.trim().isEmpty()) {
            throw new AuthException(HttpStatus.BAD_REQUEST, MSG_ENTER_USER_ID, "userId");
        }
        if (rawPassword == null || rawPassword.trim().isEmpty()) {
            throw new AuthException(HttpStatus.BAD_REQUEST, MSG_ENTER_PASSWORD, "password");
        }

        // COSGN00C lines 132-136: FUNCTION UPPER-CASE on both User ID and Password
        String normalizedUserId = rawUserId.trim().toUpperCase(Locale.ROOT);
        String normalizedPassword = rawPassword.trim().toUpperCase(Locale.ROOT);

        Optional<User> userOpt;
        try {
            userOpt = userRepository.findByUserIdIgnoreCase(normalizedUserId);
        } catch (DataAccessException ex) {
            throw new AuthException(HttpStatus.INTERNAL_SERVER_ERROR, MSG_UNABLE_TO_VERIFY, "userId");
        }

        User user = userOpt.orElseThrow(
                () -> new AuthException(HttpStatus.UNAUTHORIZED, MSG_USER_NOT_FOUND, "userId")
        );

        String storedPassword = user.getPassword() == null ? "" : user.getPassword().trim();
        if (!storedPassword.equals(normalizedPassword)) {
            throw new AuthException(HttpStatus.UNAUTHORIZED, MSG_WRONG_PASSWORD, "password");
        }

        boolean isAdmin = Commarea.USER_TYPE_ADMIN.equalsIgnoreCase(user.getUserType());
        String targetProgram = isAdmin ? PGM_ADMIN_MENU : PGM_MAIN_MENU;
        String targetTranId = isAdmin ? TRAN_ADMIN_MENU : TRAN_MAIN_MENU;
        String targetRoute = isAdmin ? "/admin-menu" : "/menu";

        // COSGN00C lines 224-228: populate CARDDEMO-COMMAREA before XCTL
        Commarea commarea = new Commarea(
                TRAN_SIGNON,
                PGM_SIGNON,
                targetTranId,
                targetProgram,
                user.getUserId(),
                user.getUserType(),
                Commarea.PGM_CONTEXT_ENTER
        );

        UserSummary summary = UserSummary.fromEntity(user);
        AuthSession session = sessionStore.createSession(summary, commarea);

        return new LoginResponse(
                session.token(),
                summary,
                targetProgram,
                targetTranId,
                targetRoute,
                commarea,
                ScreenHeader.forProgram(TRAN_SIGNON, PGM_SIGNON)
        );
    }

    public String logout(String token) {
        sessionStore.removeSession(token);
        return MSG_THANK_YOU;
    }
}
