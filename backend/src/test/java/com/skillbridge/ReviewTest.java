package com.skillbridge;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

class ReviewTest extends IntegrationTest {
    private Account ann;
    private Account bob;

    @BeforeEach
    void people() throws Exception {
        ann = register("ann");
        bob = register("bob");
    }

    @Test
    void onlyCompletedSessionsCanBeRated() throws Exception {
        long id = confirmedSession(ann, bob);
        rate(ann, id, 5).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SESSION_NOT_COMPLETED"));
        act(ann, id, "cancel").andExpect(status().isOk());
        rate(ann, id, 5).andExpect(status().isConflict());
        getAs(ann, "/api/users/" + bob.id()).andExpect(jsonPath("$.ratingCount").value(0));
    }

    @Test
    void eachParticipantRatesOnceAndThePeersAverageMoves() throws Exception {
        long first = completedSession(ann, bob);
        rate(ann, first, 5).andExpect(status().isCreated());
        rate(ann, first, 1).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_REVIEWED"));
        rate(bob, first, 3).andExpect(status().isCreated());
        getAs(ann, "/api/sessions/" + first).andExpect(jsonPath("$.yourRating").value(5));

        Account cat = register("cat");
        long python = read(getAs(bob, "/api/users/" + bob.id())).at("/teach/0/skillId").asLong();
        long second = book(cat, bob, python, tomorrow());
        act(bob, second, "accept");
        moveToPast(second);
        act(cat, second, "complete").andExpect(status().isOk());
        rate(cat, second, 2).andExpect(status().isCreated());

        getAs(ann, "/api/users/" + bob.id())
                .andExpect(jsonPath("$.averageRating").value(3.5)).andExpect(jsonPath("$.ratingCount").value(2));
        getAs(ann, "/api/users/" + ann.id())
                .andExpect(jsonPath("$.averageRating").value(3.0)).andExpect(jsonPath("$.ratingCount").value(1));
        getAs(ann, "/api/users/" + bob.id() + "/reviews").andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void outsidersAndInvalidScoresAreRejected() throws Exception {
        long id = completedSession(ann, bob);
        rate(register("eve"), id, 5).andExpect(status().isForbidden());
        rate(ann, id, 0).andExpect(status().isBadRequest());
        rate(ann, id, 6).andExpect(status().isBadRequest());
    }

    private ResultActions rate(Account who, long id, int rating) throws Exception {
        return postJson(who, "/api/sessions/" + id + "/review", Map.of("rating", rating, "comment", "ok"));
    }
}
