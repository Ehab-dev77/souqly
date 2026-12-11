package io.souqly.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(

        @NotBlank(message = "displayName is required")
        @Size(min = 2, max = 80)
        String displayName,

        @Pattern(regexp = "^(01[0-9]{9})?$",
                message = "phone must be an 11-digit Egyptian mobile number starting 01")
        String phone
) {
}
