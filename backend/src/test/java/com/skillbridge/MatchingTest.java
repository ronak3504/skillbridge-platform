package com.skillbridge;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class MatchingTest extends IntegrationTest {
    private Account me;

    @BeforeEach
    void people() throws Exception {
        me = register("me");
        skill(me, "TEACH", "Python");
        skill(me, "TEACH", "SQL");
        skill(me, "LEARN", "Figma");
        skill(me, "LEARN", "Docker");

        // Two overlapping skills, but one-way only.
        Account teacher = register("teacher");
        skill(teacher, "TEACH", "Figma");
        skill(teacher, "TEACH", "Docker");
        Account learner = register("learner");
        skill(learner, "LEARN", "Python");
        // Two-way with a single skill each way.
        Account swap = register("swap");
        skill(swap, "TEACH", "Figma");
        skill(swap, "LEARN", "Python");
        // Two-way with more overlap.
        Account bigSwap = register("bigswap");
        skill(bigSwap, "TEACH", "Figma");
        skill(bigSwap, "LEARN", "Python");
        skill(bigSwap, "LEARN", "SQL");
        // Same skills on the same side: not complementary at all.
        Account twin = register("twin");
        skill(twin, "TEACH", "Python");
        skill(twin, "LEARN", "Figma");
    }

    @Test
    void ranksReciprocalAheadOfPartialAndExcludesNonMatches() throws Exception {
        JsonNode page = read(getAs(me, "/api/matches"));
        assertThat(names(page)).containsExactly("bigswap", "swap", "teacher", "learner");
        assertThat(page.get("items").findValuesAsText("type"))
                .containsExactly("RECIPROCAL", "RECIPROCAL", "PARTIAL", "PARTIAL");
        assertThat(page.get("total").asInt()).isEqualTo(4);
    }

    @Test
    void reportsSkillsInTheRightDirection() throws Exception {
        JsonNode items = read(getAs(me, "/api/matches")).get("items");
        assertThat(items.get(0).get("theyTeachYou").findValuesAsText("name")).containsExactly("Figma");
        assertThat(items.get(0).get("youTeachThem").findValuesAsText("name")).containsExactly("Python", "SQL");
        assertThat(items.get(2).get("theyTeachYou").findValuesAsText("name")).containsExactly("Docker", "Figma");
        assertThat(items.get(2).get("youTeachThem")).isEmpty();
        assertThat(items.get(3).get("theyTeachYou")).isEmpty();
    }

    @Test
    void filtersByTypeAndText() throws Exception {
        assertThat(names(read(getAs(me, "/api/matches?type=RECIPROCAL")))).containsExactly("bigswap", "swap");
        assertThat(names(read(getAs(me, "/api/matches?type=PARTIAL")))).containsExactly("teacher", "learner");
        assertThat(names(read(getAs(me, "/api/matches?q=DOCK")))).containsExactly("teacher");
        assertThat(names(read(getAs(me, "/api/matches?q=swap")))).containsExactly("bigswap", "swap");
        // LIKE wildcards are literals.
        assertThat(names(read(getAs(me, "/api/matches?q=_")))).isEmpty();
    }

    @Test
    void paginatesWithoutGapsOrRepeats() throws Exception {
        JsonNode first = read(getAs(me, "/api/matches?size=3&page=0"));
        JsonNode second = read(getAs(me, "/api/matches?size=3&page=1"));
        assertThat(names(first)).containsExactly("bigswap", "swap", "teacher");
        assertThat(names(second)).containsExactly("learner");
        assertThat(first.get("totalPages").asInt()).isEqualTo(2);
    }

    private static List<String> names(JsonNode page) {
        return page.get("items").findValuesAsText("displayName");
    }
}
