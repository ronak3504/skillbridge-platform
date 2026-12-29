package com.skillbridge;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

class ConcurrentBookingTest extends IntegrationTest {

    /** Two people race for overlapping (not identical) slots with the same peer. */
    @RepeatedTest(20)
    void onlyOneOfTwoOverlappingBookingsWins() throws Exception {
        Account teacher = register("teacher");
        Account ann = register("ann");
        Account bob = register("bob");
        long python = skill(teacher, "TEACH", "Python");
        Instant start = tomorrow();

        List<Integer> statuses = race(List.of(
                () -> bookStatus(ann, teacher, python, start),
                () -> bookStatus(bob, teacher, python, start.plus(30, ChronoUnit.MINUTES))));

        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        assertThat(activeSessions()).isEqualTo(1);
    }

    @Test
    void manyRequestersStillProduceOneBooking() throws Exception {
        Account teacher = register("teacher");
        long python = skill(teacher, "TEACH", "Python");
        List<Callable<Integer>> attempts = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            Account learner = register("learner" + i);
            Instant start = tomorrow().plus(i, ChronoUnit.MINUTES);
            attempts.add(() -> bookStatus(learner, teacher, python, start));
        }
        List<Integer> statuses = race(attempts);
        assertThat(statuses).filteredOn(s -> s == 201).hasSize(1);
        assertThat(statuses).filteredOn(s -> s == 409).hasSize(11);
        assertThat(activeSessions()).isEqualTo(1);
    }

    /** A books B while B books A: opposite directions must neither deadlock nor both succeed. */
    @RepeatedTest(10)
    void crossedBookingsDoNotDeadlock() throws Exception {
        Account ann = register("ann");
        Account bob = register("bob");
        long java = skill(ann, "TEACH", "Java");
        long python = skill(bob, "TEACH", "Python");
        List<Integer> statuses = race(List.of(
                () -> bookStatus(ann, bob, python, tomorrow()),
                () -> bookStatus(bob, ann, java, tomorrow())));
        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        assertThat(activeSessions()).isEqualTo(1);
    }

    @RepeatedTest(5)
    void simultaneousAcceptAndCancelApplyExactlyOneAfterTheOther() throws Exception {
        Account ann = register("ann");
        Account bob = register("bob");
        long id = book(ann, bob, skill(bob, "TEACH", "Python"), tomorrow());
        List<Integer> statuses = race(List.of(
                () -> act(bob, id, "accept").andReturn().getResponse().getStatus(),
                () -> act(ann, id, "cancel").andReturn().getResponse().getStatus()));
        // Cancel is legal from both PENDING and CONFIRMED, so it always wins in the end.
        assertThat(statuses.get(1)).isEqualTo(200);
        assertThat(statuses.get(0)).isIn(200, 409);
        assertThat(jdbc.queryForObject("SELECT status FROM exchange_sessions WHERE id = ?", String.class, id))
                .isEqualTo("CANCELLED");
    }

    private int bookStatus(Account who, Account partner, long skillId, Instant start) throws Exception {
        return postJson(who, "/api/sessions", booking(partner, null, skillId, start, 60))
                .andReturn().getResponse().getStatus();
    }

    private int activeSessions() {
        return jdbc.queryForObject(
                "SELECT COUNT(*) FROM exchange_sessions WHERE status IN ('PENDING', 'CONFIRMED')", Integer.class);
    }

    /** Releases every attempt at the same moment from its own thread. */
    private static List<Integer> race(List<Callable<Integer>> attempts) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(attempts.size());
        try {
            CyclicBarrier start = new CyclicBarrier(attempts.size());
            List<Future<Integer>> futures = attempts.stream().map(a -> pool.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                return a.call();
            })).toList();
            List<Integer> results = new ArrayList<>();
            for (Future<Integer> f : futures) {
                results.add(f.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }
}
