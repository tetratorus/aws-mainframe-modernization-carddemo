package com.carddemo.online.users.service;

import com.carddemo.online.users.dto.UserActionResponse;
import com.carddemo.online.users.dto.UserCreateRequest;
import com.carddemo.online.users.dto.UserDetailDto;
import com.carddemo.online.users.dto.UserListResponse;
import com.carddemo.online.users.dto.UserSelectionRequest;
import com.carddemo.online.users.dto.UserSelectionResponse;
import com.carddemo.online.users.dto.UserSummaryDto;
import com.carddemo.online.users.dto.UserUpdateRequest;
import com.carddemo.online.users.exception.UserAdminException;
import com.carddemo.shared.entity.User;
import com.carddemo.shared.repository.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Port of CardDemo CICS admin user-management programs:
 * <ul>
 *   <li>COUSR00C (CU00) - List Users with VSAM-style keyset pagination (10/page) and U/D selection</li>
 *   <li>COUSR01C (CU01) - Add User to USRSEC</li>
 *   <li>COUSR02C (CU02) - Update User in USRSEC with modification detection</li>
 *   <li>COUSR03C (CU03) - Delete User from USRSEC</li>
 * </ul>
 */
@Service
public class UserAdminService {

    public static final int PAGE_SIZE = 10;

    // Exact COBOL messages from COUSR00C, COUSR01C, COUSR02C, COUSR03C
    public static final String MSG_INVALID_SELECTION = "Invalid selection. Valid values are U and D";
    public static final String MSG_ALREADY_AT_TOP = "You are already at the top of the page...";
    public static final String MSG_ALREADY_AT_BOTTOM = "You are already at the bottom of the page...";
    public static final String MSG_AT_TOP_NOTFND = "You are at the top of the page...";
    public static final String MSG_REACHED_BOTTOM = "You have reached the bottom of the page...";
    public static final String MSG_REACHED_TOP = "You have reached the top of the page...";

    public static final String MSG_FIRST_NAME_EMPTY = "First Name can NOT be empty...";
    public static final String MSG_LAST_NAME_EMPTY = "Last Name can NOT be empty...";
    public static final String MSG_USER_ID_EMPTY = "User ID can NOT be empty...";
    public static final String MSG_PASSWORD_EMPTY = "Password can NOT be empty...";
    public static final String MSG_USER_TYPE_EMPTY = "User Type can NOT be empty...";

    public static final String MSG_USER_ALREADY_EXISTS = "User ID already exist...";
    public static final String MSG_USER_NOT_FOUND = "User ID NOT found...";
    public static final String MSG_PLEASE_MODIFY = "Please modify to update ...";
    public static final String MSG_PRESS_PF5_SAVE = "Press PF5 key to save your updates ...";
    public static final String MSG_PRESS_PF5_DELETE = "Press PF5 key to delete this user ...";

    private final UserRepository userRepository;

    @PersistenceContext
    private EntityManager entityManager;

    public UserAdminService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /**
     * Port of COUSR00C (CU00) - User List with STARTBR/READNEXT/READPREV pagination.
     */
    @Transactional(readOnly = true)
    public UserListResponse listUsers(
            String searchUserId,
            String direction,
            String cursorUserId,
            Integer currentPageNum,
            Boolean currentHasNextPage) {

        String dir = normalize(direction);
        int pageNum = currentPageNum != null ? currentPageNum : 0;

        if ("backward".equalsIgnoreCase(dir)) {
            return pageBackward(cursorUserId, pageNum);
        }

        if ("forward".equalsIgnoreCase(dir)) {
            boolean canGoForward = currentHasNextPage == null || currentHasNextPage;
            if (!canGoForward) {
                // COUSR00C PROCESS-PF8-KEY when NEXT-PAGE-NO
                return new UserListResponse(List.of(), Math.max(pageNum, 1), false, "", "", MSG_ALREADY_AT_BOTTOM);
            }
            return pageForwardAfterCursor(cursorUserId, pageNum);
        }

        // Default / ENTER key: STARTBR GTEQ searchUserId, reset page number to 0 -> becomes 1
        return pageForwardFromSearch(searchUserId);
    }

    private UserListResponse pageForwardFromSearch(String searchUserId) {
        String startKey = normalize(searchUserId);

        List<User> fetched = entityManager.createQuery(
                        "SELECT u FROM User u WHERE u.userId >= :startKey ORDER BY u.userId ASC", User.class)
                .setParameter("startKey", startKey)
                .setMaxResults(PAGE_SIZE + 1)
                .getResultList();

        if (fetched.isEmpty()) {
            // COUSR00C STARTBR-USER-SEC-FILE WHEN DFHRESP(NOTFND)
            return new UserListResponse(List.of(), 0, false, "", "", MSG_AT_TOP_NOTFND);
        }

        boolean hasNext = fetched.size() > PAGE_SIZE;
        List<User> pageUsers = hasNext ? fetched.subList(0, PAGE_SIZE) : fetched;
        List<UserSummaryDto> dtos = toSummaryList(pageUsers);
        String message = hasNext ? "" : MSG_REACHED_BOTTOM;

        return new UserListResponse(
                dtos,
                1,
                hasNext,
                dtos.get(0).userId(),
                dtos.get(dtos.size() - 1).userId(),
                message);
    }

    private UserListResponse pageForwardAfterCursor(String cursorUserId, int currentPageNum) {
        String cursor = normalize(cursorUserId);
        List<User> fetched = entityManager.createQuery(
                        "SELECT u FROM User u WHERE u.userId > :cursor ORDER BY u.userId ASC", User.class)
                .setParameter("cursor", cursor)
                .setMaxResults(PAGE_SIZE + 1)
                .getResultList();

        if (fetched.isEmpty()) {
            return new UserListResponse(List.of(), Math.max(currentPageNum, 1), false, "", "", MSG_REACHED_BOTTOM);
        }

        boolean hasNext = fetched.size() > PAGE_SIZE;
        List<User> pageUsers = hasNext ? fetched.subList(0, PAGE_SIZE) : fetched;
        List<UserSummaryDto> dtos = toSummaryList(pageUsers);
        int newPageNum = currentPageNum + 1;
        String message = hasNext ? "" : MSG_REACHED_BOTTOM;

        return new UserListResponse(
                dtos,
                newPageNum,
                hasNext,
                dtos.get(0).userId(),
                dtos.get(dtos.size() - 1).userId(),
                message);
    }

    private UserListResponse pageBackward(String cursorUserId, int currentPageNum) {
        if (currentPageNum <= 1) {
            // COUSR00C PROCESS-PF7-KEY when CDEMO-CU00-PAGE-NUM <= 1
            return new UserListResponse(List.of(), Math.max(currentPageNum, 1), true, "", "", MSG_ALREADY_AT_TOP);
        }

        String cursor = normalize(cursorUserId);
        List<User> fetchedDesc = entityManager.createQuery(
                        "SELECT u FROM User u WHERE u.userId < :cursor ORDER BY u.userId DESC", User.class)
                .setParameter("cursor", cursor)
                .setMaxResults(PAGE_SIZE + 1)
                .getResultList();

        if (fetchedDesc.isEmpty()) {
            return new UserListResponse(List.of(), 1, true, "", "", MSG_REACHED_TOP);
        }

        boolean hasMoreBefore = fetchedDesc.size() > PAGE_SIZE;
        List<User> pageUsers = new ArrayList<>(hasMoreBefore ? fetchedDesc.subList(0, PAGE_SIZE) : fetchedDesc);
        Collections.reverse(pageUsers);
        List<UserSummaryDto> dtos = toSummaryList(pageUsers);

        int newPageNum = (hasMoreBefore && currentPageNum > 1) ? currentPageNum - 1 : 1;
        String message = hasMoreBefore ? "" : MSG_REACHED_TOP;

        return new UserListResponse(
                dtos,
                newPageNum,
                true,
                dtos.get(0).userId(),
                dtos.get(dtos.size() - 1).userId(),
                message);
    }

    /**
     * Port of COUSR00C row selection (SEL0001..SEL0010 -> XCTL COUSR02C / COUSR03C).
     */
    public UserSelectionResponse validateSelection(UserSelectionRequest request) {
        if (request == null) {
            throw new UserAdminException(HttpStatus.BAD_REQUEST, MSG_INVALID_SELECTION, "selection");
        }
        String sel = normalize(request.selection());
        String userId = normalize(request.userId());
        if (userId.isEmpty()) {
            throw new UserAdminException(HttpStatus.BAD_REQUEST, MSG_USER_ID_EMPTY, "userId");
        }
        if ("U".equalsIgnoreCase(sel)) {
            return new UserSelectionResponse("UPDATE", "COUSR02C", "/users/update", userId);
        }
        if ("D".equalsIgnoreCase(sel)) {
            return new UserSelectionResponse("DELETE", "COUSR03C", "/users/delete", userId);
        }
        throw new UserAdminException(HttpStatus.BAD_REQUEST, MSG_INVALID_SELECTION, "selection");
    }

    /**
     * Port of COUSR01C (CU01) - Add a new Regular/Admin user to USRSEC.
     */
    @Transactional
    public UserActionResponse createUser(UserCreateRequest request) {
        if (request == null) {
            throw new UserAdminException(HttpStatus.BAD_REQUEST, MSG_FIRST_NAME_EMPTY, "firstName");
        }

        // Exact COBOL COUSR01C EVALUATE order: FNAME -> LNAME -> USERID -> PASSWD -> USRTYPE
        String firstName = normalize(request.firstName());
        if (firstName.isEmpty()) {
            throw new UserAdminException(HttpStatus.BAD_REQUEST, MSG_FIRST_NAME_EMPTY, "firstName");
        }
        String lastName = normalize(request.lastName());
        if (lastName.isEmpty()) {
            throw new UserAdminException(HttpStatus.BAD_REQUEST, MSG_LAST_NAME_EMPTY, "lastName");
        }
        String userId = normalize(request.userId());
        if (userId.isEmpty()) {
            throw new UserAdminException(HttpStatus.BAD_REQUEST, MSG_USER_ID_EMPTY, "userId");
        }
        String password = normalize(request.password());
        if (password.isEmpty()) {
            throw new UserAdminException(HttpStatus.BAD_REQUEST, MSG_PASSWORD_EMPTY, "password");
        }
        String userType = normalize(request.userType());
        if (userType.isEmpty()) {
            throw new UserAdminException(HttpStatus.BAD_REQUEST, MSG_USER_TYPE_EMPTY, "userType");
        }

        validateFieldLengths(userId, firstName, lastName, password, userType);

        if (userRepository.existsById(userId)) {
            throw new UserAdminException(HttpStatus.CONFLICT, MSG_USER_ALREADY_EXISTS, "userId");
        }

        User user = new User(userId, firstName, lastName, password, userType);
        userRepository.save(user);

        String message = "User " + userId + " has been added ...";
        return new UserActionResponse(userId, message, toSummary(user));
    }

    /**
     * Port of COUSR02C / COUSR03C READ-USER-SEC-FILE (ENTER key fetch).
     */
    @Transactional(readOnly = true)
    public UserDetailDto getUser(String rawUserId, String mode) {
        String userId = normalize(rawUserId);
        if (userId.isEmpty()) {
            throw new UserAdminException(HttpStatus.BAD_REQUEST, MSG_USER_ID_EMPTY, "userId");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserAdminException(HttpStatus.NOT_FOUND, MSG_USER_NOT_FOUND, "userId"));

        boolean isDeleteMode = "delete".equalsIgnoreCase(normalize(mode));
        String message = isDeleteMode ? MSG_PRESS_PF5_DELETE : MSG_PRESS_PF5_SAVE;
        String password = isDeleteMode ? null : user.getPassword();

        return new UserDetailDto(
                user.getUserId(),
                user.getFirstName(),
                user.getLastName(),
                password,
                user.getUserType(),
                message);
    }

    /**
     * Port of COUSR02C (CU02) - Update User with exact validation order and modification detection.
     */
    @Transactional
    public UserActionResponse updateUser(String rawUserId, UserUpdateRequest request) {
        // Exact COBOL COUSR02C EVALUATE order: USRIDIN -> FNAME -> LNAME -> PASSWD -> USRTYPE
        String userId = normalize(rawUserId);
        if (userId.isEmpty()) {
            throw new UserAdminException(HttpStatus.BAD_REQUEST, MSG_USER_ID_EMPTY, "userId");
        }
        if (request == null) {
            throw new UserAdminException(HttpStatus.BAD_REQUEST, MSG_FIRST_NAME_EMPTY, "firstName");
        }
        String firstName = normalize(request.firstName());
        if (firstName.isEmpty()) {
            throw new UserAdminException(HttpStatus.BAD_REQUEST, MSG_FIRST_NAME_EMPTY, "firstName");
        }
        String lastName = normalize(request.lastName());
        if (lastName.isEmpty()) {
            throw new UserAdminException(HttpStatus.BAD_REQUEST, MSG_LAST_NAME_EMPTY, "lastName");
        }
        String password = normalize(request.password());
        if (password.isEmpty()) {
            throw new UserAdminException(HttpStatus.BAD_REQUEST, MSG_PASSWORD_EMPTY, "password");
        }
        String userType = normalize(request.userType());
        if (userType.isEmpty()) {
            throw new UserAdminException(HttpStatus.BAD_REQUEST, MSG_USER_TYPE_EMPTY, "userType");
        }

        validateFieldLengths(userId, firstName, lastName, password, userType);

        User existing = userRepository.findById(userId)
                .orElseThrow(() -> new UserAdminException(HttpStatus.NOT_FOUND, MSG_USER_NOT_FOUND, "userId"));

        boolean modified = false;
        if (!Objects.equals(firstName, normalize(existing.getFirstName()))) {
            existing.setFirstName(firstName);
            modified = true;
        }
        if (!Objects.equals(lastName, normalize(existing.getLastName()))) {
            existing.setLastName(lastName);
            modified = true;
        }
        if (!Objects.equals(password, normalize(existing.getPassword()))) {
            existing.setPassword(password);
            modified = true;
        }
        if (!Objects.equals(userType, normalize(existing.getUserType()))) {
            existing.setUserType(userType);
            modified = true;
        }

        if (!modified) {
            throw new UserAdminException(HttpStatus.BAD_REQUEST, MSG_PLEASE_MODIFY, "firstName");
        }

        userRepository.save(existing);

        String message = "User " + userId + " has been updated ...";
        return new UserActionResponse(userId, message, toSummary(existing));
    }

    /**
     * Port of COUSR03C (CU03) - Delete User from USRSEC.
     */
    @Transactional
    public UserActionResponse deleteUser(String rawUserId) {
        String userId = normalize(rawUserId);
        if (userId.isEmpty()) {
            throw new UserAdminException(HttpStatus.BAD_REQUEST, MSG_USER_ID_EMPTY, "userId");
        }

        User existing = userRepository.findById(userId)
                .orElseThrow(() -> new UserAdminException(HttpStatus.NOT_FOUND, MSG_USER_NOT_FOUND, "userId"));

        UserSummaryDto summary = toSummary(existing);
        userRepository.delete(existing);

        String message = "User " + userId + " has been deleted ...";
        return new UserActionResponse(userId, message, summary);
    }

    private void validateFieldLengths(
            String userId, String firstName, String lastName, String password, String userType) {
        if (userId.length() > 8) {
            throw new UserAdminException(HttpStatus.BAD_REQUEST, "User ID cannot exceed 8 characters...", "userId");
        }
        if (firstName.length() > 20) {
            throw new UserAdminException(
                    HttpStatus.BAD_REQUEST, "First Name cannot exceed 20 characters...", "firstName");
        }
        if (lastName.length() > 20) {
            throw new UserAdminException(
                    HttpStatus.BAD_REQUEST, "Last Name cannot exceed 20 characters...", "lastName");
        }
        if (password.length() > 8) {
            throw new UserAdminException(
                    HttpStatus.BAD_REQUEST, "Password cannot exceed 8 characters...", "password");
        }
        if (userType.length() > 1) {
            throw new UserAdminException(
                    HttpStatus.BAD_REQUEST, "User Type must be 1 character (A=Admin, U=User)...", "userType");
        }
    }

    private static List<UserSummaryDto> toSummaryList(List<User> users) {
        return users.stream().map(UserAdminService::toSummary).toList();
    }

    private static UserSummaryDto toSummary(User user) {
        return new UserSummaryDto(
                user.getUserId(),
                user.getFirstName(),
                user.getLastName(),
                user.getUserType());
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim();
    }
}
