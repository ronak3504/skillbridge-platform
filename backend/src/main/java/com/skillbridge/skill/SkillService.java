package com.skillbridge.skill;

import com.skillbridge.common.ApiException;
import com.skillbridge.user.UserRepository;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SkillService {
    static final int MAX_PER_LIST = 20;

    private final SkillRepository skills;
    private final UserSkillRepository userSkills;
    private final UserRepository users;

    public SkillService(SkillRepository skills, UserSkillRepository userSkills, UserRepository users) {
        this.skills = skills;
        this.userSkills = userSkills;
        this.users = users;
    }

    public record SkillTag(long id, String slug, String name) {}

    public List<SkillTag> suggest(String query) {
        return skills.findTop10BySlugStartingWithOrderBySlug(SkillSlug.of(query)).stream()
                .map(s -> new SkillTag(s.getId(), s.getSlug(), s.getName()))
                .toList();
    }

    /**
     * Deliberately not one transaction: each insert commits by itself, so losing a race on a unique
     * index can be handled here without poisoning surrounding work.
     */
    public UserSkillView add(long me, String name, SkillKind kind, Proficiency proficiency) {
        Skill skill = findOrCreate(name);
        if (userSkills.countByUserIdAndKind(me, kind) >= MAX_PER_LIST) {
            throw ApiException.badRequest("TOO_MANY_SKILLS", "You can list at most " + MAX_PER_LIST + " skills here.");
        }
        try {
            return UserSkillView.of(userSkills.saveAndFlush(
                    new UserSkill(users.getReferenceById(me), skill, kind, proficiency)));
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("SKILL_EXISTS", skill.getName() + " is already in this list.");
        }
    }

    @Transactional
    public void remove(long me, long userSkillId) {
        if (userSkills.deleteOwned(userSkillId, me) == 0) {
            throw ApiException.notFound("Skill entry not found.");
        }
    }

    public Skill findOrCreate(String rawName) {
        String name = rawName.strip().replaceAll("\\s+", " ");
        String slug = SkillSlug.of(name);
        if (slug.isEmpty()) {
            throw ApiException.badRequest("INVALID_SKILL", "Skill names need at least one letter or digit.");
        }
        if (slug.length() > 80) {
            throw ApiException.badRequest("INVALID_SKILL", "That skill name is too long.");
        }
        return skills.findBySlug(slug).orElseGet(() -> {
            try {
                return skills.saveAndFlush(new Skill(slug, name));
            } catch (DataIntegrityViolationException e) {
                return skills.findBySlug(slug).orElseThrow(() -> e);
            }
        });
    }
}
