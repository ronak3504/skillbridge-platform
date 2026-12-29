package com.skillbridge.match;

import com.skillbridge.common.PageResponse;
import com.skillbridge.match.MatchView.MatchType;
import com.skillbridge.match.MatchView.SharedSkill;
import com.skillbridge.skill.Proficiency;
import com.skillbridge.user.User;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Finds peers whose skills complement the caller's.
 *
 * <p>Both halves start from the caller's few rows (unique index on user_id, kind, skill_id) and reach
 * peers through ix_user_skills_match (skill_id, kind, user_id), so cost follows the number of
 * overlapping skills and not the size of the user table.
 */
@Repository
public class MatchRepository {

    private static final String SHARED = """
            SELECT theirs.user_id, theirs.skill_id, theirs.proficiency, 1 AS they_teach, 0 AS they_learn
              FROM user_skills mine
              JOIN user_skills theirs ON theirs.skill_id = mine.skill_id AND theirs.kind = 'TEACH'
             WHERE mine.user_id = :me AND mine.kind = 'LEARN' AND theirs.user_id <> :me
            UNION ALL
            SELECT theirs.user_id, theirs.skill_id, mine.proficiency, 0 AS they_teach, 1 AS they_learn
              FROM user_skills mine
              JOIN user_skills theirs ON theirs.skill_id = mine.skill_id AND theirs.kind = 'LEARN'
             WHERE mine.user_id = :me AND mine.kind = 'TEACH' AND theirs.user_id <> :me
            """;

    private static final String TEXT_FILTER = """
             WHERE LOWER(u.display_name) LIKE :q ESCAPE '!'
                OR LOWER(u.bio) LIKE :q ESCAPE '!'
                OR EXISTS (SELECT 1 FROM user_skills us JOIN skills s ON s.id = us.skill_id
                            WHERE us.user_id = u.id AND LOWER(s.name) LIKE :q ESCAPE '!')
            """;

    private static final String IS_RECIPROCAL = "SUM(m.they_teach) > 0 AND SUM(m.they_learn) > 0";

    private final NamedParameterJdbcTemplate jdbc;

    public MatchRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private record Row(long id, String name, String bio, String timezone, int ratingSum, int ratingCount,
                       MatchType type) {}

    @Transactional(readOnly = true)
    public PageResponse<MatchView> find(long me, MatchType type, String query, int page, int size) {
        MapSqlParameterSource params = new MapSqlParameterSource("me", me)
                .addValue("size", size)
                .addValue("offset", (long) page * size);

        String text = query.strip().toLowerCase(Locale.ROOT);
        String where = "";
        if (!text.isEmpty()) {
            where = TEXT_FILTER;
            params.addValue("q", "%" + text.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%");
        }
        String having = type == null ? ""
                : type == MatchType.RECIPROCAL ? " HAVING " + IS_RECIPROCAL
                : " HAVING NOT (" + IS_RECIPROCAL + ")";

        String grouped = "SELECT u.id, u.display_name, u.bio, u.timezone, u.rating_sum, u.rating_count, "
                + "CASE WHEN " + IS_RECIPROCAL + " THEN 1 ELSE 0 END AS reciprocal, COUNT(*) AS shared_count "
                + "FROM (" + SHARED + ") m JOIN users u ON u.id = m.user_id " + where
                + " GROUP BY u.id, u.display_name, u.bio, u.timezone, u.rating_sum, u.rating_count" + having;

        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM (" + grouped + ") g", params, Long.class);
        if (total == null || total == 0) {
            return PageResponse.of(List.of(), page, size, 0);
        }

        List<Row> rows = jdbc.query("SELECT * FROM (" + grouped + ") g ORDER BY reciprocal DESC, shared_count DESC, "
                        + "CASE WHEN rating_count = 0 THEN 0 ELSE 1.0 * rating_sum / rating_count END DESC, id "
                        + "LIMIT :size OFFSET :offset",
                params, (rs, n) -> new Row(rs.getLong("id"), rs.getString("display_name"), rs.getString("bio"),
                        rs.getString("timezone"), rs.getInt("rating_sum"), rs.getInt("rating_count"),
                        rs.getInt("reciprocal") == 1 ? MatchType.RECIPROCAL : MatchType.PARTIAL));
        return PageResponse.of(attachSkills(me, rows), page, size, total);
    }

    private List<MatchView> attachSkills(long me, List<Row> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, List<SharedSkill>> teachYou = new HashMap<>();
        Map<Long, List<SharedSkill>> teachThem = new HashMap<>();
        jdbc.query("SELECT m.user_id, m.skill_id, m.proficiency, m.they_teach, s.name FROM (" + SHARED + ") m "
                        + "JOIN skills s ON s.id = m.skill_id WHERE m.user_id IN (:ids) ORDER BY s.name",
                new MapSqlParameterSource("me", me).addValue("ids", rows.stream().map(Row::id).toList()),
                rs -> {
                    String level = rs.getString("proficiency");
                    Map<Long, List<SharedSkill>> side = rs.getInt("they_teach") == 1 ? teachYou : teachThem;
                    side.computeIfAbsent(rs.getLong("user_id"), k -> new ArrayList<>())
                            .add(new SharedSkill(rs.getLong("skill_id"), rs.getString("name"),
                                    level == null ? null : Proficiency.valueOf(level)));
                });
        return rows.stream()
                .map(r -> new MatchView(r.id(), r.name(), r.bio(), r.timezone(),
                        User.average(r.ratingSum(), r.ratingCount()), r.ratingCount(), r.type(),
                        teachYou.getOrDefault(r.id(), List.of()), teachThem.getOrDefault(r.id(), List.of())))
                .toList();
    }
}
