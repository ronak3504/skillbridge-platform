package com.skillbridge.user;

import com.skillbridge.auth.CurrentUserId;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ProfileController {
    private final ProfileService profiles;

    public ProfileController(ProfileService profiles) {
        this.profiles = profiles;
    }

    public record UpdateProfileRequest(
            @NotBlank @Size(max = 80) String displayName,
            @Size(max = 1000) String bio,
            @NotBlank String timezone) {}

    @GetMapping("/api/me")
    ProfileView me(@CurrentUserId Long me) {
        return profiles.own(me);
    }

    @PutMapping("/api/me")
    ProfileView update(@CurrentUserId Long me, @Valid @RequestBody UpdateProfileRequest request) {
        return profiles.update(me, request.displayName(), request.bio(), request.timezone());
    }

    @GetMapping("/api/users/{id}")
    ProfileView user(@PathVariable long id) {
        return profiles.byId(id);
    }
}
