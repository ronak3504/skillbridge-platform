package com.skillbridge.match;

import com.skillbridge.skill.Proficiency;
import java.util.List;

public record MatchView(long userId, String displayName, String bio, String timezone,
                        Double averageRating, int ratingCount, MatchType type,
                        List<SharedSkill> theyTeachYou, List<SharedSkill> youTeachThem) {

    public enum MatchType { RECIPROCAL, PARTIAL }

    /** {@code proficiency} is the teaching side's level. */
    public record SharedSkill(long skillId, String name, Proficiency proficiency) {}
}
