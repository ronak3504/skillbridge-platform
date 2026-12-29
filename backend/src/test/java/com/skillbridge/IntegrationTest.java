package com.skillbridge;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** One real application (random port, committed transactions) shared by every test class. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
abstract class IntegrationTest {
    static final String PASSWORD = "correct-horse-9";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;

    record Account(long id, String name, String token) {}

    @BeforeEach
    void cleanDatabase() {
        for (String table : List.of("reviews", "chat_messages", "exchange_sessions", "user_skills", "skills", "users")) {
            jdbc.update("DELETE FROM " + table);
        }
    }

    Account register(String name) throws Exception {
        JsonNode body = read(postJson(null, "/api/auth/register", Map.of(
                "email", name + "@example.com", "password", PASSWORD, "displayName", name, "timezone", "Asia/Kolkata"))
                .andExpect(status().isCreated()));
        return new Account(body.at("/user/id").asLong(), name, body.get("token").asText());
    }

    /** Adds a skill and returns the id of the shared skill tag. */
    long skill(Account who, String kind, String name) throws Exception {
        return read(postJson(who, "/api/me/skills", Map.of("name", name, "kind", kind))
                .andExpect(status().isCreated())).get("skillId").asLong();
    }

    Map<String, Object> booking(Account partner, Long teach, Long learn, Instant start, int minutes) {
        Map<String, Object> body = new HashMap<>();
        body.put("partnerId", partner.id());
        body.put("teachSkillId", teach);
        body.put("learnSkillId", learn);
        body.put("startAt", start.toString());
        body.put("durationMinutes", minutes);
        return body;
    }

    long book(Account requester, Account partner, long learnSkillId, Instant start) throws Exception {
        return read(postJson(requester, "/api/sessions", booking(partner, null, learnSkillId, start, 60))
                .andExpect(status().isCreated())).get("id").asLong();
    }

    ResultActions act(Account who, long sessionId, String action) throws Exception {
        return postJson(who, "/api/sessions/" + sessionId + "/" + action, Map.of());
    }

    long confirmedSession(Account requester, Account partner) throws Exception {
        long skillId = skill(partner, "TEACH", "Python");
        long id = book(requester, partner, skillId, tomorrow());
        act(partner, id, "accept").andExpect(status().isOk());
        return id;
    }

    long completedSession(Account requester, Account partner) throws Exception {
        long id = confirmedSession(requester, partner);
        moveToPast(id);
        act(requester, id, "complete").andExpect(status().isOk());
        return id;
    }

    void moveToPast(long sessionId) {
        Instant start = Instant.now().minus(2, ChronoUnit.DAYS);
        jdbc.update("UPDATE exchange_sessions SET start_at = ?, end_at = ? WHERE id = ?",
                Timestamp.from(start), Timestamp.from(start.plus(1, ChronoUnit.HOURS)), sessionId);
    }

    static Instant tomorrow() {
        return Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.HOURS);
    }

    ResultActions postJson(Account who, String path, Object body) throws Exception {
        return mvc.perform(as(who, post(path)).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    ResultActions getAs(Account who, String path) throws Exception {
        return mvc.perform(as(who, get(path)));
    }

    JsonNode read(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }

    static MockHttpServletRequestBuilder as(Account who, MockHttpServletRequestBuilder request) {
        return who == null ? request : request.header(HttpHeaders.AUTHORIZATION, "Bearer " + who.token());
    }
}
