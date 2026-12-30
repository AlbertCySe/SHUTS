package com.highway.tolling.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** What callers may send about users. Anything else in the request, such as a role, is ignored. */
public final class UserForms {

    private static final String PHONE = "[0-9+\\- ]{7,15}";
    private static final String PHONE_MESSAGE = "Enter a valid phone number.";

    private UserForms() {
    }

    public record Login(@NotBlank(message = "Enter your email.") String email,
            @NotBlank(message = "Enter your password.") String password) {
    }

    public record Register(
            @NotBlank(message = "Enter your name.") @Size(max = 100, message = "Name is too long.") String name,
            @NotBlank(message = "Enter your email.") @Email(message = "Enter a valid email.")
            @Size(max = 100, message = "Email is too long.") String email,
            @NotNull(message = PHONE_MESSAGE) @Pattern(regexp = PHONE, message = PHONE_MESSAGE) String phoneNumber,
            @NotBlank(message = "Enter a password.") String password) {
    }

    public record Create(
            @NotBlank(message = "Enter a name.") @Size(max = 100, message = "Name is too long.") String name,
            @NotBlank(message = "Enter an email.") @Email(message = "Enter a valid email.")
            @Size(max = 100, message = "Email is too long.") String email,
            @NotNull(message = PHONE_MESSAGE) @Pattern(regexp = PHONE, message = PHONE_MESSAGE) String phoneNumber) {
    }

    public record Update(
            @NotBlank(message = "Enter a name.") @Size(max = 100, message = "Name is too long.") String name,
            @NotNull(message = PHONE_MESSAGE) @Pattern(regexp = PHONE, message = PHONE_MESSAGE) String phoneNumber) {
    }

    public record EmailOnly(@NotBlank(message = "Enter your email.") String email) {
    }

    public record SetPassword(String token, @NotBlank(message = "Enter a password.") String password) {
    }
}
