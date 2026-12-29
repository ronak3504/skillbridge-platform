package com.skillbridge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.skillbridge.chat.ChatMessageRepository;
import com.skillbridge.review.ReviewService;
import com.skillbridge.seed.DemoSeeder;
import com.skillbridge.session.SessionRepository;
import com.skillbridge.skill.SkillService;
import com.skillbridge.skill.UserSkillRepository;
import com.skillbridge.user.UserRepository;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

class DemoSeederTest extends IntegrationTest {
    @Autowired UserRepository users;
    @Autowired SkillService skills;
    @Autowired UserSkillRepository userSkills;
    @Autowired SessionRepository sessions;
    @Autowired ChatMessageRepository messages;
    @Autowired ReviewService reviews;
    @Autowired TransactionTemplate tx;
    @Autowired PasswordEncoder passwords;

    @Test
    void seedsOnceAndDemoAccountsWork() throws Exception {
        DemoSeeder seeder = new DemoSeeder(users, skills, userSkills, sessions, messages, reviews, tx, passwords);
        seeder.run(null);
        seeder.run(null);
        assertThat(users.count()).isEqualTo(8);

        JsonNode login = read(postJson(null, "/api/auth/login",
                Map.of("email", "aisha@skillbridge.dev", "password", DemoSeeder.PASSWORD)).andExpect(status().isOk()));
        assertThat(login.at("/user/averageRating").asDouble()).isEqualTo(5.0);
        JsonNode matches = read(getAs(new Account(0, "aisha", login.get("token").asText()), "/api/matches"));
        assertThat(matches.at("/items/0/displayName").asText()).isEqualTo("Rohan Mehta");
        assertThat(matches.at("/items/0/type").asText()).isEqualTo("RECIPROCAL");
    }
}
