package com.skillbridge.user;

import com.skillbridge.skill.UserSkillView;
import java.util.List;

/** {@code email} is null when viewing somebody else's profile. */
public record ProfileView(long id, String email, String displayName, String bio, String timezone,
                          Double averageRating, int ratingCount,
                          List<UserSkillView> teach, List<UserSkillView> learn) {}
