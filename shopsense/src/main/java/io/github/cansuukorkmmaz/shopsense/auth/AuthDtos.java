package io.github.cansuukorkmmaz.shopsense.auth;

import io.github.cansuukorkmmaz.shopsense.user.UserResponse;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record RegisterRequest(
            @Schema(example = "cansu@example.com") @NotBlank @Email @Size(max = 255) String email,
            @Schema(example = "S3cure-pass") @NotBlank @Size(min = 8, max = 72) String password,
            @Schema(example = "Cansu Korkmaz") @NotBlank @Size(max = 120) String fullName) {
    }

    public record LoginRequest(
            @Schema(example = "cansu@example.com") @NotBlank @Email String email,
            @Schema(example = "S3cure-pass") @NotBlank String password) {
    }

    public record AuthResponse(String accessToken, String tokenType, long expiresIn, UserResponse user) {

        public static AuthResponse bearer(String token, long expiresIn, UserResponse user) {
            return new AuthResponse(token, "Bearer", expiresIn, user);
        }
    }
}
