package io.souqly.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(

        @NotBlank(message = "email is required")
        @Email(message = "must be a valid email address")
        @Size(max = 180)
        String email,

        @NotBlank(message = "password is required")
        @Size(min = 8, max = 72, message = "password must be 8 to 72 characters")
        String password,

        @NotBlank(message = "displayName is required")
        @Size(min = 2, max = 80)
        String displayName,

        @Pattern(regexp = "^(01[0-9]{9})?$",
                message = "phone must be an 11-digit Egyptian mobile number starting 01")
        String phone
) {
}
