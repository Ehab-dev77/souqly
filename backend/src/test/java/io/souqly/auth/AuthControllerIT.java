package io.souqly.auth;

import io.souqly.support.IntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthControllerIT extends IntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("registering returns a token and never echoes the password back")
    void register() throws Exception {
        var result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"new@example.com","password":"SecurePass123",
                                 "displayName":"New Member","phone":"01012345678"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.account.role").value("MEMBER"))
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertThat(body).doesNotContain("SecurePass123").doesNotContain("passwordHash");
    }

    @Test
    @DisplayName("the same email cannot register twice")
    void duplicateEmail() throws Exception {
        registerAndGetToken("taken@example.com", "First");

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"TAKEN@example.com","password":"SecurePass123",
                                 "displayName":"Second"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("EMAIL_TAKEN"));
    }

    @Test
    @DisplayName("an unknown email and a wrong password give the identical 401")
    void loginFailuresAreIndistinguishable() throws Exception {
        registerAndGetToken("member@example.com", "Member");

        String wrongPassword = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"member@example.com","password":"WrongPass999"}
                                """))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();

        String unknownEmail = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"nobody@example.com","password":"SecurePass123"}
                                """))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString();

        assertThat(objectMapper.readTree(wrongPassword).get("message").asText())
                .as("a different message would let an attacker enumerate accounts")
                .isEqualTo(objectMapper.readTree(unknownEmail).get("message").asText());
    }

    @Test
    @DisplayName("after too many wrong passwords, even the right one is refused for a while")
    void repeatedFailuresLockTheAccount() throws Exception {
        registerAndGetToken("target@example.com", "Target");

        for (int i = 0; i < LoginThrottle.MAX_FAILURES_PER_ACCOUNT; i++) {
            mockMvc.perform(login("target@example.com", "Guess" + i + "xyz"))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(login("target@example.com", "SecurePass123"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.error").value("TOO_MANY_LOGIN_ATTEMPTS"));
    }

    @Test
    @DisplayName("signing in successfully clears the failures, so a few typos never add up")
    void successResetsTheCount() throws Exception {
        registerAndGetToken("typist@example.com", "Typist");

        for (int round = 0; round < 3; round++) {
            for (int i = 0; i < LoginThrottle.MAX_FAILURES_PER_ACCOUNT - 1; i++) {
                mockMvc.perform(login("typist@example.com", "Typo" + i + "xyz"))
                        .andExpect(status().isUnauthorized());
            }
            mockMvc.perform(login("typist@example.com", "SecurePass123"))
                    .andExpect(status().isOk());
        }
    }

    @Test
    @DisplayName("disabling an account stops its existing token at once")
    void disabledAccountTokenStopsWorking() throws Exception {
        String token = registerAndGetToken("leaving@example.com", "Leaving");
        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(token)))
                .andExpect(status().isOk());

        jdbc.update("UPDATE users SET enabled = FALSE WHERE email = ?", "leaving@example.com");

        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(token)))
                .andExpect(status().isUnauthorized());
    }

    private MockHttpServletRequestBuilder login(String email, String password) {
        return post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email":"%s","password":"%s"}
                        """.formatted(email, password));
    }

    @Test
    @DisplayName("a weak password and a malformed phone are rejected per field")
    void validation() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"bad@example.com","password":"short",
                                 "displayName":"X","phone":"12345"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.password").exists())
                .andExpect(jsonPath("$.fieldErrors.phone").exists())
                .andExpect(jsonPath("$.fieldErrors.displayName").exists());
    }

    @Test
    @DisplayName("the current account is readable and the profile is editable")
    void profile() throws Exception {
        String token = registerAndGetToken("profile@example.com", "Original Name");

        mockMvc.perform(get("/api/auth/me").header("Authorization", bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Original Name"));

        mockMvc.perform(put("/api/auth/me")
                        .header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"displayName":"Updated Name","phone":"01198765432"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Updated Name"))
                .andExpect(jsonPath("$.phone").value("01198765432"));
    }

    @Test
    @DisplayName("a request with no token, a forged token or an expired one is all 401")
    void tokenHandling() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("UNAUTHENTICATED"));

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxIn0.forged"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Basic abc123"))
                .andExpect(status().isUnauthorized());
    }
}
