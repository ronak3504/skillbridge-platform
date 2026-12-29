package com.skillbridge.seed;

import static com.skillbridge.skill.Proficiency.ADVANCED;
import static com.skillbridge.skill.Proficiency.BEGINNER;
import static com.skillbridge.skill.Proficiency.INTERMEDIATE;
import static com.skillbridge.skill.SkillKind.LEARN;
import static com.skillbridge.skill.SkillKind.TEACH;

import com.skillbridge.chat.ChatMessage;
import com.skillbridge.chat.ChatMessageRepository;
import com.skillbridge.review.ReviewService;
import com.skillbridge.session.ExchangeSession;
import com.skillbridge.session.SessionRepository;
import com.skillbridge.session.SessionStatus;
import com.skillbridge.skill.Proficiency;
import com.skillbridge.skill.Skill;
import com.skillbridge.skill.SkillKind;
import com.skillbridge.skill.SkillService;
import com.skillbridge.skill.UserSkill;
import com.skillbridge.skill.UserSkillRepository;
import com.skillbridge.user.User;
import com.skillbridge.user.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Loads the same demo accounts, sessions, chat and reviews every time. Session times are relative to
 * startup. Runs in one transaction and does nothing when the demo accounts already exist.
 */
@Component
@ConditionalOnProperty("app.seed.enabled")
public class DemoSeeder implements ApplicationRunner {
    public static final String PASSWORD = "Demo@1234";
    private static final Logger log = LoggerFactory.getLogger(DemoSeeder.class);

    private final UserRepository users;
    private final SkillService skills;
    private final UserSkillRepository userSkills;
    private final SessionRepository sessions;
    private final ChatMessageRepository messages;
    private final ReviewService reviews;
    private final TransactionTemplate tx;
    private final String passwordHash;

    public DemoSeeder(UserRepository users, SkillService skills, UserSkillRepository userSkills,
                      SessionRepository sessions, ChatMessageRepository messages, ReviewService reviews,
                      TransactionTemplate tx, PasswordEncoder passwords) {
        this.users = users;
        this.skills = skills;
        this.userSkills = userSkills;
        this.sessions = sessions;
        this.messages = messages;
        this.reviews = reviews;
        this.tx = tx;
        this.passwordHash = passwords.encode(PASSWORD);
    }

    @Override
    public void run(ApplicationArguments args) {
        tx.executeWithoutResult(status -> {
            if (users.findByEmail("aisha@skillbridge.dev").isPresent()) {
                log.info("Demo data already present");
                return;
            }
            seed();
            log.info("Seeded demo data. Sign in as aisha@skillbridge.dev / {}", PASSWORD);
        });
    }

    private void seed() {
        User aisha = user("aisha", "Aisha Khan", "Backend intern who automates everything in Python. Wants to design better screens.", "Asia/Kolkata");
        User rohan = user("rohan", "Rohan Mehta", "Product designer, Figma native. Learning Python to prototype with real data.", "Asia/Kolkata");
        User meera = user("meera", "Meera Iyer", "Java and Spring developer preparing for platform roles.", "Asia/Kolkata");
        User arjun = user("arjun", "Arjun Nair", "DevOps enthusiast running a homelab. Needs stronger Java for interviews.", "Asia/Dubai");
        User kabir = user("kabir", "Kabir Singh", "Competitive programmer, 1800+ rated. Building a first portfolio site.", "Europe/London");
        User sana = user("sana", "Sana Sheikh", "Frontend engineer who loves component design. Grinding DSA for placements.", "Asia/Kolkata");
        User neha = user("neha", "Neha Patel", "Data analyst. Happy to trade SQL sessions.", "America/New_York");
        User dev = user("dev", "Dev Joshi", "First-year student exploring programming.", "Asia/Kolkata");

        skill(aisha, TEACH, "Python", ADVANCED);
        skill(aisha, TEACH, "SQL", INTERMEDIATE);
        skill(aisha, LEARN, "UI/UX Design", BEGINNER);
        skill(aisha, LEARN, "Docker", null);
        skill(rohan, TEACH, "UI/UX Design", ADVANCED);
        skill(rohan, TEACH, "Figma", ADVANCED);
        skill(rohan, LEARN, "Python", BEGINNER);
        skill(meera, TEACH, "Java", ADVANCED);
        skill(meera, TEACH, "Spring Boot", INTERMEDIATE);
        skill(meera, LEARN, "Docker", BEGINNER);
        skill(arjun, TEACH, "Docker", ADVANCED);
        skill(arjun, TEACH, "Linux", ADVANCED);
        skill(arjun, LEARN, "Java", INTERMEDIATE);
        skill(kabir, TEACH, "DSA", ADVANCED);
        skill(kabir, TEACH, "C++", ADVANCED);
        skill(kabir, LEARN, "React", BEGINNER);
        skill(sana, TEACH, "React", ADVANCED);
        skill(sana, TEACH, "JavaScript", ADVANCED);
        skill(sana, LEARN, "DSA", INTERMEDIATE);
        skill(neha, TEACH, "SQL", ADVANCED);
        skill(neha, LEARN, "Python", INTERMEDIATE);
        skill(neha, LEARN, "Figma", null);
        skill(dev, TEACH, "Git", INTERMEDIATE);
        skill(dev, LEARN, "Python", BEGINNER);
        skill(dev, LEARN, "Java", BEGINNER);

        Instant hour = Instant.now().truncatedTo(ChronoUnit.HOURS);

        // Confirmed and upcoming: open the chat from two browsers.
        ExchangeSession chat = session(aisha, rohan, "Python", "UI/UX Design", hour.plus(26, ChronoUnit.HOURS), 60,
                SessionStatus.CONFIRMED, "Pandas basics for a design critique?");
        message(chat, rohan, "Hey Aisha! I'll bring a messy CSV we can clean up together.", 50);
        message(chat, aisha, "Perfect. I have a dashboard mockup that needs your eyes.", 47);
        message(chat, rohan, "Send it over and I'll annotate it before we start.", 45);

        // Waiting for Meera to accept or decline.
        session(arjun, meera, "Docker", "Java", hour.plus(50, ChronoUnit.HOURS), 90,
                SessionStatus.PENDING, "Multi-stage builds in exchange for Java streams.");

        // Already started, so either side can mark it complete and then rate it.
        session(kabir, sana, "DSA", "React", hour.minus(1, ChronoUnit.HOURS), 60,
                SessionStatus.CONFIRMED, "Graphs first, then hooks.");

        // Finished: Neha has rated Aisha, and Aisha can still rate Neha.
        ExchangeSession done = session(neha, aisha, null, "Python", hour.minus(72, ChronoUnit.HOURS), 45,
                SessionStatus.COMPLETED, "Help with list comprehensions.");
        message(done, neha, "Thanks, that finally clicked!", 60 * 70);
        reviews.submit(neha.getId(), done.getId(), 5, "Clear examples and very patient.");

        ExchangeSession older = session(meera, arjun, "Java", "Docker", hour.minus(200, ChronoUnit.HOURS), 60,
                SessionStatus.COMPLETED, "First swap.");
        reviews.submit(meera.getId(), older.getId(), 4, "Great hands-on Docker walkthrough.");
        reviews.submit(arjun.getId(), older.getId(), 5, "Explains generics better than any course.");

        session(dev, aisha, null, "Python", hour.minus(30, ChronoUnit.HOURS), 30,
                SessionStatus.CANCELLED, "Exam week, sorry!");
    }

    private User user(String handle, String name, String bio, String timezone) {
        return users.save(new User(handle + "@skillbridge.dev", passwordHash, name, bio, timezone));
    }

    private void skill(User user, SkillKind kind, String name, Proficiency level) {
        userSkills.save(new UserSkill(user, skills.findOrCreate(name), kind, level));
    }

    private ExchangeSession session(User requester, User partner, String requesterTeaches, String partnerTeaches,
                                    Instant start, int minutes, SessionStatus status, String note) {
        Skill offered = requesterTeaches == null ? null : skills.findOrCreate(requesterTeaches);
        Skill wanted = partnerTeaches == null ? null : skills.findOrCreate(partnerTeaches);
        return sessions.saveAndFlush(new ExchangeSession(requester, partner, offered, wanted,
                start, start.plus(Duration.ofMinutes(minutes)), status, note));
    }

    private void message(ExchangeSession session, User sender, String body, long minutesAgo) {
        messages.save(new ChatMessage(session, sender, body,
                Instant.now().minus(minutesAgo, ChronoUnit.MINUTES).truncatedTo(ChronoUnit.MICROS)));
    }
}
