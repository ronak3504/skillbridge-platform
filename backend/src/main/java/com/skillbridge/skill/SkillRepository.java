package com.skillbridge.skill;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SkillRepository extends JpaRepository<Skill, Long> {
    Optional<Skill> findBySlug(String slug);

    /** Prefix search, served by the unique slug index. */
    List<Skill> findTop10BySlugStartingWithOrderBySlug(String prefix);
}
