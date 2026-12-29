package com.skillbridge.auth;

import com.skillbridge.auth.AuthController.AuthResponse;
import com.skillbridge.auth.AuthController.LoginRequest;
import com.skillbridge.auth.AuthController.RegisterRequest;
import com.skillbridge.common.ApiException;
import com.skillbridge.user.ProfileService;
import com.skillbridge.user.User;
import com.skillbridge.user.UserRepository;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    private static final int BCRYPT_MAX_BYTES = 72;

    private final UserRepository users;
    private final ProfileService profiles;
    private final PasswordEncoder passwords;
    private final TokenService tokens;
    private final String dummyHash;

    public AuthService(UserRepository users, ProfileService profiles, PasswordEncoder passwords, TokenService tokens) {
        this.users = users;
        this.profiles = profiles;
        this.passwords = passwords;
        this.tokens = tokens;
        this.dummyHash = passwords.encode("not-a-real-password");
    }

    public AuthResponse register(RegisterRequest request) {
        if (!fitsBcrypt(request.password())) {
            throw ApiException.badRequest("PASSWORD_TOO_LONG", "Password must be at most 72 bytes.");
        }
        String zone = request.timezone() == null || request.timezone().isBlank() ? "UTC" : request.timezone();
        User user = new User(normalize(request.email()), passwords.encode(request.password()),
                request.displayName().strip(), "", ProfileService.requireZone(zone));
        try {
            users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // The unique index decides, so simultaneous sign-ups cannot both succeed.
            throw ApiException.conflict("EMAIL_TAKEN", "An account with this email already exists.");
        }
        return respond(user);
    }

    public AuthResponse login(LoginRequest request) {
        Optional<User> user = users.findByEmail(normalize(request.email()));
        // Always run one BCrypt comparison so timing does not reveal which emails are registered.
        String hash = user.map(User::getPasswordHash).orElse(dummyHash);
        boolean matches = fitsBcrypt(request.password()) && passwords.matches(request.password(), hash);
        if (user.isEmpty() || !matches) {
            throw new ApiException(HttpStatus.UNAUTHORIZED,
                    "BAD_CREDENTIALS", "Incorrect email or password.");
        }
        return respond(user.get());
    }

    private AuthResponse respond(User user) {
        TokenService.IssuedToken token = tokens.issue(user.getId());
        return new AuthResponse(token.value(), token.expiresAt(), profiles.view(user));
    }

    private static boolean fitsBcrypt(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length <= BCRYPT_MAX_BYTES;
    }

    private static String normalize(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}
