package io.github.cansuukorkmmaz.shopsense.auth;

import io.github.cansuukorkmmaz.shopsense.auth.AuthDtos.AuthResponse;
import io.github.cansuukorkmmaz.shopsense.auth.AuthDtos.LoginRequest;
import io.github.cansuukorkmmaz.shopsense.auth.AuthDtos.RegisterRequest;
import io.github.cansuukorkmmaz.shopsense.common.ApiException;
import io.github.cansuukorkmmaz.shopsense.user.Role;
import io.github.cansuukorkmmaz.shopsense.user.User;
import io.github.cansuukorkmmaz.shopsense.user.UserRepository;
import io.github.cansuukorkmmaz.shopsense.user.UserResponse;
import java.util.Locale;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalize(request.email());
        if (userRepository.existsByEmail(email)) {
            throw ApiException.conflict("Email is already registered");
        }
        User user = userRepository.save(new User(
                email, passwordEncoder.encode(request.password()), request.fullName().trim(), Role.CUSTOMER));
        return toResponse(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(normalize(request.email()))
                .filter(u -> passwordEncoder.matches(request.password(), u.getPasswordHash()))
                .orElseThrow(() -> ApiException.unauthorized("Invalid email or password"));
        return toResponse(user);
    }

    private AuthResponse toResponse(User user) {
        return AuthResponse.bearer(jwtService.issueToken(user), jwtService.expiresInSeconds(), UserResponse.from(user));
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
