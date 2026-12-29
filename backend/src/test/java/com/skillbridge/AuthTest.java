package com.skillbridge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

class AuthTest extends IntegrationTest {
    @Autowired JwtEncoder encoder;

    @Test
    void registersWithBcryptHashAndLogsIn() throws Exception {
        register("ann");
        assertThat(jdbc.queryForObject("SELECT password_hash FROM users WHERE email = 'ann@example.com'", String.class))
                .startsWith("$2").doesNotContain(PASSWORD);

        JsonNode login = read(postJson(null, "/api/auth/login",
                Map.of("email", " ANN@example.com ", "password", PASSWORD)).andExpect(status().isOk()));
        getAs(new Account(0, "ann", login.get("token").asText()), "/api/me")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ann@example.com"));
    }

    @Test
    void rejectsDuplicateEmailAndBadCredentials() throws Exception {
        register("ann");
        postJson(null, "/api/auth/register", Map.of("email", "Ann@Example.com", "password", PASSWORD, "displayName", "x"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_TAKEN"));
        for (String email : new String[] {"ann@example.com", "nobody@example.com"}) {
            postJson(null, "/api/auth/login", Map.of("email", email, "password", "wrong-password"))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("BAD_CREDENTIALS"));
        }
    }

    @Test
    void validatesRegistration() throws Exception {
        postJson(null, "/api/auth/register", Map.of("email", "nope", "password", "short", "displayName", ""))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        postJson(null, "/api/auth/register", Map.of("email", "a@b.co", "password", "é".repeat(60), "displayName", "a"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("PASSWORD_TOO_LONG"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/me", "/api/matches", "/api/sessions", "/api/skills", "/api/users/1",
            "/api/sessions/1/messages"})
    void protectedEndpointsNeedAToken(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        getAs(new Account(1, "x", "not.a.jwt"), path).andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsTamperedAndExpiredTokens() throws Exception {
        Account ann = register("ann");
        String[] parts = ann.token().split("\\.");
        String flipped = (parts[2].charAt(0) == 'A' ? "B" : "A") + parts[2].substring(1);
        getAs(new Account(ann.id(), "ann", parts[0] + "." + parts[1] + "." + flipped), "/api/me")
                .andExpect(status().isUnauthorized());

        Instant past = Instant.now().minusSeconds(7200);
        String expired = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().subject("" + ann.id()).issuedAt(past).expiresAt(past.plusSeconds(60)).build()))
                .getTokenValue();
        getAs(new Account(ann.id(), "ann", expired), "/api/me").andExpect(status().isUnauthorized());
    }

    @Test
    void editsProfileAndHidesEmailFromOthers() throws Exception {
        Account ann = register("ann");
        Account bob = register("bob");
        mvc.perform(as(ann, put("/api/me")).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                        Map.of("displayName", "Ann B", "bio", "Hello", "timezone", "Europe/Paris"))))
                .andExpect(status().isOk());
        getAs(bob, "/api/users/" + ann.id())
                .andExpect(jsonPath("$.displayName").value("Ann B"))
                .andExpect(jsonPath("$.timezone").value("Europe/Paris"))
                .andExpect(jsonPath("$.email").isEmpty());
        mvc.perform(as(ann, put("/api/me")).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(
                        Map.of("displayName", "Ann B", "bio", "", "timezone", "Mars/Base"))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_TIMEZONE"));
    }

    @Test
    void normalizesSkillTagsAndProtectsOwnership() throws Exception {
        Account ann = register("ann");
        Account bob = register("bob");
        long react = skill(ann, "TEACH", "React");
        assertThat(skill(bob, "LEARN", "  reactJS ")).isEqualTo(react);
        assertThat(skill(ann, "TEACH", "C")).isNotEqualTo(skill(ann, "TEACH", "C++"));
        postJson(ann, "/api/me/skills", Map.of("name", "REACT", "kind", "TEACH"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SKILL_EXISTS"));

        long entry = read(getAs(ann, "/api/me")).at("/teach/0/id").asLong();
        mvc.perform(as(bob, delete("/api/me/skills/" + entry))).andExpect(status().isNotFound());
        mvc.perform(as(ann, delete("/api/me/skills/" + entry))).andExpect(status().isNoContent());
    }
}
