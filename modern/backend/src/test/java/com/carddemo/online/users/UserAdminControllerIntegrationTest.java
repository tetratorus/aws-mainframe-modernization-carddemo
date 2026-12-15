package com.carddemo.online.users;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.carddemo.online.users.dto.UserCreateRequest;
import com.carddemo.online.users.dto.UserSelectionRequest;
import com.carddemo.online.users.dto.UserUpdateRequest;
import com.carddemo.shared.entity.User;
import com.carddemo.shared.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class UserAdminControllerIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;

    // -------------------------------------------------------------------------
    // Admin-only authorization checks
    // -------------------------------------------------------------------------

    @Test
    void rejectsUnauthenticatedRequestsWith401() throws Exception {
        mockMvc.perform(get("/api/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message", is("Admin authentication required...")));
    }

    @Test
    void rejectsRegularUserTypeWith403() throws Exception {
        mockMvc.perform(get("/api/users").header("X-User-Type", "U"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", is("Access denied. Admin privileges required...")));
    }

    @Test
    void rejectsRegularUserIdWith403() throws Exception {
        mockMvc.perform(get("/api/users").header("X-User-Id", "USER0001"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", is("Access denied. Admin privileges required...")));
    }

    @Test
    void allowsAdminByUserIdOrBearerToken() throws Exception {
        mockMvc.perform(get("/api/users").header("X-User-Id", "ADMIN001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.users", hasSize(10)));

        mockMvc.perform(get("/api/users").header("Authorization", "Bearer ADMIN001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.users", hasSize(10)));
    }

    // -------------------------------------------------------------------------
    // COUSR00C - User List, Search, Pagination, Selection
    // -------------------------------------------------------------------------

    @Test
    void cousr00cListsSeededUsersAndHandlesBoundaries() throws Exception {
        // 10 seeded users fit on page 1 -> reaches bottom of page
        mockMvc.perform(get("/api/users").header("X-User-Id", "ADMIN001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.users", hasSize(10)))
                .andExpect(jsonPath("$.pageNum", is(1)))
                .andExpect(jsonPath("$.hasNextPage", is(false)))
                .andExpect(jsonPath("$.firstUserId", is("ADMIN001")))
                .andExpect(jsonPath("$.message", is("You have reached the bottom of the page...")));

        // PF7 on page 1 -> already at top
        mockMvc.perform(get("/api/users")
                        .header("X-User-Id", "ADMIN001")
                        .param("direction", "backward")
                        .param("cursor", "ADMIN001")
                        .param("pageNum", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is("You are already at the top of the page...")));

        // PF8 when hasNextPage=false -> already at bottom
        mockMvc.perform(get("/api/users")
                        .header("X-User-Id", "ADMIN001")
                        .param("direction", "forward")
                        .param("cursor", "USER0005")
                        .param("pageNum", "1")
                        .param("hasNextPage", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is("You are already at the bottom of the page...")));

        // Search past highest key -> NOTFND message
        mockMvc.perform(get("/api/users")
                        .header("X-User-Id", "ADMIN001")
                        .param("search", "ZZZZZZZZ"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.users", hasSize(0)))
                .andExpect(jsonPath("$.message", is("You are at the top of the page...")));
    }

    @Test
    void cousr00cPaginatesForwardAndBackwardAcrossMultiplePages() throws Exception {
        // Insert 5 extra users so total = 15 (2 pages: 10 + 5)
        for (int i = 1; i <= 5; i++) {
            userRepository.save(new User("ZUSR000" + i, "FIRST" + i, "LAST" + i, "PASS1234", "U"));
        }

        // Page 1
        String page1Json = mockMvc.perform(get("/api/users").header("X-User-Id", "ADMIN001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.users", hasSize(10)))
                .andExpect(jsonPath("$.pageNum", is(1)))
                .andExpect(jsonPath("$.hasNextPage", is(true)))
                .andExpect(jsonPath("$.message", is("")))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String page1Last = objectMapper.readTree(page1Json).get("lastUserId").asText();

        // PF8 -> Page 2
        String page2Json = mockMvc.perform(get("/api/users")
                        .header("X-User-Id", "ADMIN001")
                        .param("direction", "forward")
                        .param("cursor", page1Last)
                        .param("pageNum", "1")
                        .param("hasNextPage", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.users", hasSize(5)))
                .andExpect(jsonPath("$.pageNum", is(2)))
                .andExpect(jsonPath("$.hasNextPage", is(false)))
                .andExpect(jsonPath("$.firstUserId", is("ZUSR0001")))
                .andExpect(jsonPath("$.lastUserId", is("ZUSR0005")))
                .andExpect(jsonPath("$.message", is("You have reached the bottom of the page...")))
                .andReturn()
                .getResponse()
                .getContentAsString();

        String page2First = objectMapper.readTree(page2Json).get("firstUserId").asText();

        // PF7 -> Back to Page 1
        mockMvc.perform(get("/api/users")
                        .header("X-User-Id", "ADMIN001")
                        .param("direction", "backward")
                        .param("cursor", page2First)
                        .param("pageNum", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.users", hasSize(10)))
                .andExpect(jsonPath("$.pageNum", is(1)))
                .andExpect(jsonPath("$.hasNextPage", is(true)))
                .andExpect(jsonPath("$.firstUserId", is("ADMIN001")))
                .andExpect(jsonPath("$.message", is("You have reached the top of the page...")));
    }

    @Test
    void cousr00cValidatesRowSelections() throws Exception {
        mockMvc.perform(post("/api/users/select")
                        .header("X-User-Id", "ADMIN001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UserSelectionRequest("u", "USER0001"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetProgram", is("COUSR02C")))
                .andExpect(jsonPath("$.targetRoute", is("/users/update")))
                .andExpect(jsonPath("$.userId", is("USER0001")));

        mockMvc.perform(post("/api/users/select")
                        .header("X-User-Id", "ADMIN001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UserSelectionRequest("D", "USER0001"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetProgram", is("COUSR03C")))
                .andExpect(jsonPath("$.targetRoute", is("/users/delete")));

        mockMvc.perform(post("/api/users/select")
                        .header("X-User-Id", "ADMIN001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new UserSelectionRequest("X", "USER0001"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("Invalid selection. Valid values are U and D")));
    }

    // -------------------------------------------------------------------------
    // COUSR01C - User Add
    // -------------------------------------------------------------------------

    @Test
    void cousr01cEnforcesExactValidationOrderDuplicateAndCreate() throws Exception {
        List<Object[]> invalidCases = List.of(
                new Object[]{new UserCreateRequest("NEW00001", "", "DOE", "PASS1234", "U"), "First Name can NOT be empty...", "firstName"},
                new Object[]{new UserCreateRequest("NEW00001", "JANE", "", "PASS1234", "U"), "Last Name can NOT be empty...", "lastName"},
                new Object[]{new UserCreateRequest("", "JANE", "DOE", "PASS1234", "U"), "User ID can NOT be empty...", "userId"},
                new Object[]{new UserCreateRequest("NEW00001", "JANE", "DOE", "", "U"), "Password can NOT be empty...", "password"},
                new Object[]{new UserCreateRequest("NEW00001", "JANE", "DOE", "PASS1234", ""), "User Type can NOT be empty...", "userType"}
        );

        for (Object[] tc : invalidCases) {
            mockMvc.perform(post("/api/users")
                            .header("X-User-Id", "ADMIN001")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(tc[0])))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message", is(tc[1])))
                    .andExpect(jsonPath("$.field", is(tc[2])));
        }

        // Duplicate User ID
        mockMvc.perform(post("/api/users")
                        .header("X-User-Id", "ADMIN001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UserCreateRequest("ADMIN001", "JANE", "DOE", "PASS1234", "A"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message", is("User ID already exist...")));

        // Valid add
        mockMvc.perform(post("/api/users")
                        .header("X-User-Id", "ADMIN001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UserCreateRequest("NEWUSR01", "JANE", "DOE", "PASS1234", "U"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.message", is("User NEWUSR01 has been added ...")))
                .andExpect(jsonPath("$.user.userId", is("NEWUSR01")));

        assertThat(userRepository.findById("NEWUSR01")).isPresent();
    }

    // -------------------------------------------------------------------------
    // COUSR02C - User Update
    // -------------------------------------------------------------------------

    @Test
    void cousr02cFetchesDetectsNoChangeAndUpdatesUser() throws Exception {
        // Not found
        mockMvc.perform(get("/api/users/NOEXIST1").header("X-User-Id", "ADMIN001"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message", is("User ID NOT found...")));

        // Fetch existing in update mode
        mockMvc.perform(get("/api/users/ADMIN001").header("X-User-Id", "ADMIN001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId", is("ADMIN001")))
                .andExpect(jsonPath("$.firstName", is("MARGARET")))
                .andExpect(jsonPath("$.password", is("PASSWORD")))
                .andExpect(jsonPath("$.message", is("Press PF5 key to save your updates ...")));

        // No modification -> exact COBOL message
        mockMvc.perform(put("/api/users/ADMIN001")
                        .header("X-User-Id", "ADMIN001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UserUpdateRequest("MARGARET", "GOLD", "PASSWORD", "A"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("Please modify to update ...")));

        // Modified -> updates record
        mockMvc.perform(put("/api/users/ADMIN001")
                        .header("X-User-Id", "ADMIN001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UserUpdateRequest("MAGGIE", "GOLD", "PASSWORD", "A"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is("User ADMIN001 has been updated ...")))
                .andExpect(jsonPath("$.user.firstName", is("MAGGIE")));

        assertThat(userRepository.findById("ADMIN001").orElseThrow().getFirstName()).isEqualTo("MAGGIE");
    }

    // -------------------------------------------------------------------------
    // COUSR03C - User Delete
    // -------------------------------------------------------------------------

    @Test
    void cousr03cFetchesInDeleteModeAndDeletesUser() throws Exception {
        userRepository.save(new User("DELUSR01", "TEMP", "USER", "PASS1234", "U"));

        // Fetch in delete mode omits password and returns PF5 delete prompt
        mockMvc.perform(get("/api/users/DELUSR01")
                        .header("X-User-Id", "ADMIN001")
                        .param("mode", "delete"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId", is("DELUSR01")))
                .andExpect(jsonPath("$.password", nullValue()))
                .andExpect(jsonPath("$.message", is("Press PF5 key to delete this user ...")));

        // Delete missing user -> 404
        mockMvc.perform(delete("/api/users/NOEXIST1").header("X-User-Id", "ADMIN001"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message", is("User ID NOT found...")));

        // Delete existing user -> 200
        mockMvc.perform(delete("/api/users/DELUSR01").header("X-User-Id", "ADMIN001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is("User DELUSR01 has been deleted ...")));

        assertThat(userRepository.findById("DELUSR01")).isEmpty();
    }
}
