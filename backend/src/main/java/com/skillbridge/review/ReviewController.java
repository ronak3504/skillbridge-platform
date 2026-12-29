package com.skillbridge.review;

import com.skillbridge.auth.CurrentUserId;
import com.skillbridge.review.ReviewService.ReviewView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReviewController {
    private final ReviewService reviews;

    public ReviewController(ReviewService reviews) {
        this.reviews = reviews;
    }

    public record ReviewRequest(@NotNull @Min(1) @Max(5) Integer rating, @Size(max = 500) String comment) {}

    @PostMapping("/api/sessions/{id}/review")
    @ResponseStatus(HttpStatus.CREATED)
    ReviewView submit(@CurrentUserId Long me, @PathVariable long id, @Valid @RequestBody ReviewRequest request) {
        return reviews.submit(me, id, request.rating(), request.comment());
    }

    @GetMapping("/api/users/{id}/reviews")
    List<ReviewView> about(@PathVariable long id) {
        return reviews.about(id);
    }
}
