package com.skillbridge.user;

import com.skillbridge.common.ApiException;
import com.skillbridge.skill.SkillKind;
import com.skillbridge.skill.UserSkill;
import com.skillbridge.skill.UserSkillRepository;
import com.skillbridge.skill.UserSkillView;
import java.time.ZoneId;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProfileService {
    private final UserRepository users;
    private final UserSkillRepository userSkills;

    public ProfileService(UserRepository users, UserSkillRepository userSkills) {
        this.users = users;
        this.userSkills = userSkills;
    }

    @Transactional(readOnly = true)
    public ProfileView own(long me) {
        return view(requireSelf(me));
    }

    @Transactional(readOnly = true)
    public ProfileView byId(long id) {
        ProfileView p = view(users.findById(id).orElseThrow(() -> ApiException.notFound("User not found.")));
        return new ProfileView(p.id(), null, p.displayName(), p.bio(), p.timezone(),
                p.averageRating(), p.ratingCount(), p.teach(), p.learn());
    }

    @Transactional
    public ProfileView update(long me, String displayName, String bio, String timezone) {
        User user = requireSelf(me);
        user.updateProfile(displayName.strip(), bio == null ? "" : bio.strip(), requireZone(timezone));
        return view(user);
    }

    public ProfileView view(User user) {
        List<UserSkill> skills = userSkills.findByUserId(user.getId());
        return new ProfileView(user.getId(), user.getEmail(), user.getDisplayName(), user.getBio(),
                user.getTimezone(), user.getAverageRating(), user.getRatingCount(),
                ofKind(skills, SkillKind.TEACH), ofKind(skills, SkillKind.LEARN));
    }

    public static String requireZone(String timezone) {
        if (!ZoneId.getAvailableZoneIds().contains(timezone)) {
            throw ApiException.badRequest("INVALID_TIMEZONE", "Unknown timezone: use an IANA name such as Asia/Kolkata.");
        }
        return timezone;
    }

    /** A valid token whose account no longer exists (for example after a database reset) must sign in again. */
    private User requireSelf(long me) {
        return users.findById(me).orElseThrow(() -> ApiException.unauthorized("This account no longer exists."));
    }

    private static List<UserSkillView> ofKind(List<UserSkill> skills, SkillKind kind) {
        return skills.stream().filter(s -> s.getKind() == kind).map(UserSkillView::of).toList();
    }
}
