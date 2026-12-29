package com.skillbridge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SessionLifecycleTest extends IntegrationTest {
    private Account ann;
    private Account bob;
    private Account eve;
    private long python;

    @BeforeEach
    void people() throws Exception {
        ann = register("ann");
        bob = register("bob");
        eve = register("eve");
        python = skill(bob, "TEACH", "Python");
    }

    @Test
    void pendingToConfirmedToCompleted() throws Exception {
        long id = book(ann, bob, python, tomorrow());
        getAs(ann, "/api/sessions/" + id).andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.youLearn").value("Python")).andExpect(jsonPath("$.requestedByYou").value(true));
        act(ann, id, "accept").andExpect(status().isForbidden());
        act(bob, id, "accept").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CONFIRMED"));
        act(bob, id, "complete").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SESSION_NOT_STARTED"));
        moveToPast(id);
        act(bob, id, "complete").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"));
        act(ann, id, "cancel").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_TRANSITION"));
    }

    @Test
    void strangersCannotSeeOrChangeASession() throws Exception {
        long id = book(ann, bob, python, tomorrow());
        getAs(eve, "/api/sessions/" + id).andExpect(status().isForbidden());
        for (String action : new String[] {"accept", "decline", "cancel", "complete"}) {
            act(eve, id, action).andExpect(status().isForbidden());
        }
        assertThat(read(getAs(eve, "/api/sessions")).get("total").asInt()).isZero();
    }

    @Test
    void overlapsConflictForEitherUserAndTouchingSlotsDoNot() throws Exception {
        long java = skill(eve, "TEACH", "Java");
        Instant start = tomorrow();
        long id = book(ann, bob, python, start);

        postJson(eve, "/api/sessions", booking(bob, null, python, start.plus(30, ChronoUnit.MINUTES), 60))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SLOT_TAKEN"));
        postJson(ann, "/api/sessions", booking(eve, null, java, start.minus(30, ChronoUnit.MINUTES), 180))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SLOT_TAKEN"));
        postJson(eve, "/api/sessions", booking(bob, null, python, start.plus(60, ChronoUnit.MINUTES), 60))
                .andExpect(status().isCreated());

        act(bob, id, "decline").andExpect(status().isOk());
        postJson(eve, "/api/sessions", booking(bob, null, python, start, 60)).andExpect(status().isCreated());
    }

    @Test
    void validatesBookings() throws Exception {
        postJson(ann, "/api/sessions", booking(ann, null, python, tomorrow(), 60))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("SELF_BOOKING"));
        postJson(ann, "/api/sessions", booking(bob, null, null, tomorrow(), 60))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("NO_SKILL"));
        postJson(ann, "/api/sessions", booking(eve, null, python, tomorrow(), 60))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("SKILL_NOT_TAUGHT"));
        postJson(ann, "/api/sessions", booking(bob, null, python, Instant.now().minusSeconds(60), 60))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_START"));
        postJson(ann, "/api/sessions", booking(bob, null, python, tomorrow(), 5))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void filtersByStatusAndCounts() throws Exception {
        long first = book(ann, bob, python, tomorrow());
        long second = book(ann, bob, python, tomorrow().plus(5, ChronoUnit.HOURS));
        act(ann, first, "cancel").andExpect(status().isOk());

        JsonNode pending = read(getAs(bob, "/api/sessions?status=PENDING,CONFIRMED"));
        assertThat(pending.get("items").findValuesAsText("id")).contains("" + second).doesNotContain("" + first);
        getAs(ann, "/api/sessions/counts").andExpect(jsonPath("$.PENDING").value(1))
                .andExpect(jsonPath("$.CANCELLED").value(1)).andExpect(jsonPath("$.COMPLETED").value(0));
        // Stored instants survive the round trip whatever the JVM's zone is.
        assertThat(Instant.parse(pending.at("/items/0/startAt").asText()))
                .isEqualTo(tomorrow().plus(5, ChronoUnit.HOURS));
    }
}
