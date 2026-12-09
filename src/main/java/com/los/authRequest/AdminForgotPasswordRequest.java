package com.los.authRequest;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AdminForgotPasswordRequest(

        @NotBlank
        @Email
        @Size(max = 254)
        String email

) {
}