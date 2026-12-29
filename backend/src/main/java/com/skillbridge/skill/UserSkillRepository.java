package com.skillbridge.skill;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface UserSkillRepository extends JpaRepository<UserSkill, Long> {
    @Query("select us from UserSkill us join fetch us.skill s where us.user.id = :userId order by s.name")
    List<UserSkill> findByUserId(long userId);

    long countByUserIdAndKind(long userId, SkillKind kind);

    boolean existsByUserIdAndSkillIdAndKind(long userId, long skillId, SkillKind kind);

    @Modifying
    @Query("delete from UserSkill us where us.id = :id and us.user.id = :userId")
    int deleteOwned(long id, long userId);
}
