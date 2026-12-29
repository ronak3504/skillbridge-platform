package com.skillbridge.skill;

public record UserSkillView(long id, long skillId, String slug, String name, Proficiency proficiency) {
    public static UserSkillView of(UserSkill s) {
        return new UserSkillView(s.getId(), s.getSkill().getId(), s.getSkill().getSlug(),
                s.getSkill().getName(), s.getProficiency());
    }
}
