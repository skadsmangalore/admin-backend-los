package com.los.staffRequest;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;
import java.util.Set;

public final class StaffRequests {
    private StaffRequests() {}

    public record Create(
            @NotBlank String fullName,
            @NotBlank @Email String email,
            @NotBlank @Pattern(regexp = "[0-9]{10}") String phone,
            @NotNull Long branchId,
            @NotBlank String role,
            @NotNull LocalDate dateJoined,
            @NotBlank String password,
            Set<String> permissionCodes) {}

    public record Update(
            @NotBlank String fullName,
            @NotBlank @Email String email,
            @NotBlank @Pattern(regexp = "[0-9]{10}") String phone,
            @NotNull Long branchId,
            @NotBlank String role,
            @NotNull LocalDate dateJoined,
            Set<String> permissionCodes) {}

    public record ResetPassword(@NotBlank String newPassword) {}
}
