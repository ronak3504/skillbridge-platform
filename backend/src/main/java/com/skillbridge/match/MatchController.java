package com.skillbridge.match;

import com.skillbridge.auth.CurrentUserId;
import com.skillbridge.common.PageResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MatchController {
    private final MatchRepository matches;

    public MatchController(MatchRepository matches) {
        this.matches = matches;
    }

    /**
     * @param type RECIPROCAL or PARTIAL; omit for both
     * @param q    text found in the peer's name, bio or any listed skill
     */
    @GetMapping("/api/matches")
    PageResponse<MatchView> find(@CurrentUserId Long me,
                                 @RequestParam(required = false) MatchView.MatchType type,
                                 @RequestParam(defaultValue = "") String q,
                                 @RequestParam(defaultValue = "0") int page,
                                 @RequestParam(defaultValue = "12") int size) {
        return matches.find(me, type, q, PageResponse.clampPage(page), PageResponse.clampSize(size));
    }
}
