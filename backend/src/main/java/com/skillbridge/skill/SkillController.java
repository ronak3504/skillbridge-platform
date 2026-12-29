package com.skillbridge.skill;

import com.skillbridge.auth.CurrentUserId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SkillController {
    private final SkillService skills;

    public SkillController(SkillService skills) {
        this.skills = skills;
    }

    public record AddSkillRequest(@NotBlank @Size(max = 60) String name, @NotNull SkillKind kind,
                                  Proficiency proficiency) {}

    @GetMapping("/api/skills")
    List<SkillService.SkillTag> suggest(@RequestParam(defaultValue = "") String q) {
        return skills.suggest(q);
    }

    @PostMapping("/api/me/skills")
    @ResponseStatus(HttpStatus.CREATED)
    UserSkillView add(@CurrentUserId Long me, @Valid @RequestBody AddSkillRequest request) {
        return skills.add(me, request.name(), request.kind(), request.proficiency());
    }

    @DeleteMapping("/api/me/skills/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void remove(@CurrentUserId Long me, @PathVariable long id) {
        skills.remove(me, id);
    }
}
