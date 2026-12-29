package com.skillbridge.session;

import com.skillbridge.auth.CurrentUserId;
import com.skillbridge.common.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sessions")
public class SessionController {
    private final SessionService sessions;

    public SessionController(SessionService sessions) {
        this.sessions = sessions;
    }

    /** At least one of the two skills is required; both together make a two-way swap. */
    public record BookingRequest(
            @NotNull Long partnerId,
            Long teachSkillId,
            Long learnSkillId,
            @NotNull Instant startAt,
            @NotNull @Min(15) @Max(240) Integer durationMinutes,
            @Size(max = 500) String note) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    SessionView book(@CurrentUserId Long me, @Valid @RequestBody BookingRequest request) {
        return sessions.book(me, request);
    }

    @GetMapping
    PageResponse<SessionView> list(@CurrentUserId Long me,
                                   @RequestParam(required = false) Set<SessionStatus> status,
                                   @RequestParam(defaultValue = "0") int page,
                                   @RequestParam(defaultValue = "20") int size) {
        return sessions.list(me, status, PageResponse.clampPage(page), PageResponse.clampSize(size));
    }

    @GetMapping("/counts")
    Map<SessionStatus, Long> counts(@CurrentUserId Long me) {
        return sessions.counts(me);
    }

    @GetMapping("/{id}")
    SessionView get(@CurrentUserId Long me, @PathVariable long id) {
        return sessions.get(me, id);
    }

    @PostMapping("/{id}/accept")
    SessionView accept(@CurrentUserId Long me, @PathVariable long id) {
        return sessions.accept(me, id);
    }

    @PostMapping("/{id}/decline")
    SessionView decline(@CurrentUserId Long me, @PathVariable long id) {
        return sessions.decline(me, id);
    }

    @PostMapping("/{id}/cancel")
    SessionView cancel(@CurrentUserId Long me, @PathVariable long id) {
        return sessions.cancel(me, id);
    }

    @PostMapping("/{id}/complete")
    SessionView complete(@CurrentUserId Long me, @PathVariable long id) {
        return sessions.complete(me, id);
    }
}
