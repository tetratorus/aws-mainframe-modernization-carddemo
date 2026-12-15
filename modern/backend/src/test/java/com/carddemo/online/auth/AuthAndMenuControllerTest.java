package com.carddemo.online.auth;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class AuthAndMenuControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AuthSessionStore sessionStore;

    @BeforeEach
    void setUp() {
        sessionStore.clearAll();
    }

    @Test
    void loginRejectsBlankUserIdWithExactCobolMessage() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"   \",\"password\":\"PASSWORD\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Please enter User ID ..."))
                .andExpect(jsonPath("$.field").value("userId"));
    }

    @Test
    void loginRejectsBlankPasswordWithExactCobolMessage() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"ADMIN001\",\"password\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Please enter Password ..."))
                .andExpect(jsonPath("$.field").value("password"));
    }

    @Test
    void loginRejectsUnknownUserWithExactCobolMessage() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"NOUSER99\",\"password\":\"PASSWORD\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("User not found. Try again ..."))
                .andExpect(jsonPath("$.field").value("userId"));
    }

    @Test
    void loginRejectsWrongPasswordWithExactCobolMessage() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"ADMIN001\",\"password\":\"WRONGPWD\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Wrong Password. Try again ..."))
                .andExpect(jsonPath("$.field").value("password"));
    }

    @Test
    void loginUppercasesCredentialsAndRoutesAdminToCoadm01c() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"admin001\",\"password\":\"password\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.userId").value("ADMIN001"))
                .andExpect(jsonPath("$.user.firstName").value("MARGARET"))
                .andExpect(jsonPath("$.user.lastName").value("GOLD"))
                .andExpect(jsonPath("$.user.userType").value("A"))
                .andExpect(jsonPath("$.targetProgram").value("COADM01C"))
                .andExpect(jsonPath("$.targetTranId").value("CA00"))
                .andExpect(jsonPath("$.targetRoute").value("/admin-menu"))
                .andExpect(jsonPath("$.commarea.fromTranId").value("CC00"))
                .andExpect(jsonPath("$.commarea.fromProgram").value("COSGN00C"))
                .andExpect(jsonPath("$.commarea.userType").value("A"))
                .andExpect(jsonPath("$.commarea.pgmContext").value(0));
    }

    @Test
    void loginRoutesRegularUserToComen01c() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"user0001\",\"password\":\"password\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.userId").value("USER0001"))
                .andExpect(jsonPath("$.user.userType").value("U"))
                .andExpect(jsonPath("$.targetProgram").value("COMEN01C"))
                .andExpect(jsonPath("$.targetTranId").value("CM00"))
                .andExpect(jsonPath("$.targetRoute").value("/menu"));
    }

    @Test
    void meAndLogoutManageSessionLifecycle() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());

        String token = loginAndGetToken("ADMIN001", "PASSWORD");

        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.userId").value("ADMIN001"))
                .andExpect(jsonPath("$.commarea.fromProgram").value("COSGN00C"));

        mockMvc.perform(post("/api/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Thank you for using CardDemo application..."));

        mockMvc.perform(get("/api/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void regularUserGetsMainMenuAndCannotAccessAdminMenu() throws Exception {
        String token = loginAndGetToken("USER0001", "PASSWORD");

        mockMvc.perform(get("/api/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.menuType").value("main"))
                .andExpect(jsonPath("$.tranId").value("CM00"))
                .andExpect(jsonPath("$.programName").value("COMEN01C"))
                .andExpect(jsonPath("$.options", hasSize(11)))
                .andExpect(jsonPath("$.options[0].name").value("Account View"))
                .andExpect(jsonPath("$.options[0].programName").value("COACTVWC"))
                .andExpect(jsonPath("$.options[10].name").value("Pending Authorization View"))
                .andExpect(jsonPath("$.options[10].programName").value("COPAUS0C"));

        mockMvc.perform(get("/api/menus?type=admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("No access - Admin Only option..."));

        mockMvc.perform(get("/api/menus/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("No access - Admin Only option..."));

        mockMvc.perform(post("/api/menus/select")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"menuType\":\"admin\",\"option\":\"1\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("No access - Admin Only option..."));
    }

    @Test
    void mainMenuOptionSelectionAndValidationMatchComen01c() throws Exception {
        String token = loginAndGetToken("USER0001", "PASSWORD");

        mockMvc.perform(post("/api/menus/select")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"menuType\":\"main\",\"option\":\"1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.selectedOption").value(1))
                .andExpect(jsonPath("$.targetProgram").value("COACTVWC"))
                .andExpect(jsonPath("$.targetRoute").value("/accounts/view"))
                .andExpect(jsonPath("$.installed").value(true))
                .andExpect(jsonPath("$.commarea.fromTranId").value("CM00"))
                .andExpect(jsonPath("$.commarea.fromProgram").value("COMEN01C"));

        mockMvc.perform(post("/api/menus/select")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"menuType\":\"main\",\"option\":\"11\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.selectedOption").value(11))
                .andExpect(jsonPath("$.targetProgram").value("COPAUS0C"))
                .andExpect(jsonPath("$.installed").value(false))
                .andExpect(jsonPath("$.message").value("This option Pending Authorization View is not installed..."))
                .andExpect(jsonPath("$.messageColor").value("red"));

        for (String badOption : new String[]{"", "0", "00", "12", "AB"}) {
            mockMvc.perform(post("/api/menus/select")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"menuType\":\"main\",\"option\":\"" + badOption + "\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Please enter a valid option number..."));
        }
    }

    @Test
    void adminUserGetsAdminMenuAndValidatesOptionsLikeCoadm01c() throws Exception {
        String token = loginAndGetToken("ADMIN001", "PASSWORD");

        mockMvc.perform(get("/api/menus")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.menuType").value("admin"))
                .andExpect(jsonPath("$.tranId").value("CA00"))
                .andExpect(jsonPath("$.programName").value("COADM01C"))
                .andExpect(jsonPath("$.options", hasSize(6)))
                .andExpect(jsonPath("$.options[0].name").value("User List (Security)"))
                .andExpect(jsonPath("$.options[0].programName").value("COUSR00C"))
                .andExpect(jsonPath("$.options[4].programName").value("COTRTLIC"))
                .andExpect(jsonPath("$.options[5].programName").value("COTRTUPC"));

        mockMvc.perform(post("/api/menus/select")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"menuType\":\"admin\",\"option\":\"01\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.selectedOption").value(1))
                .andExpect(jsonPath("$.targetProgram").value("COUSR00C"))
                .andExpect(jsonPath("$.targetRoute").value("/admin/users"))
                .andExpect(jsonPath("$.installed").value(true))
                .andExpect(jsonPath("$.commarea.fromTranId").value("CA00"))
                .andExpect(jsonPath("$.commarea.fromProgram").value("COADM01C"));

        mockMvc.perform(post("/api/menus/select")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"menuType\":\"admin\",\"option\":\"5\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.selectedOption").value(5))
                .andExpect(jsonPath("$.targetProgram").value("COTRTLIC"))
                .andExpect(jsonPath("$.installed").value(false))
                .andExpect(jsonPath("$.message").value("This option is not installed ..."))
                .andExpect(jsonPath("$.messageColor").value("green"));

        mockMvc.perform(post("/api/menus/select")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"menuType\":\"admin\",\"option\":\"7\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Please enter a valid option number..."));

        // Admin can also view regular main menu
        mockMvc.perform(get("/api/menus?type=main")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.menuType").value("main"))
                .andExpect(jsonPath("$.options", hasSize(11)));
    }

    private String loginAndGetToken(String userId, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"" + userId + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("token").asText();
    }
}
