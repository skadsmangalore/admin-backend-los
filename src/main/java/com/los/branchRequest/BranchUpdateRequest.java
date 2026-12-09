package com.los.branchRequest;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/** All fields are optional because this request is used by PATCH. */
public record BranchUpdateRequest(
        @Pattern(
                regexp = "Head Office|Sub Branch",
                message = "type must be Head Office or Sub Branch"
        )
        String type,

        @Size(max = 200)
        String bankName,

        @Size(max = 200)
        String branchName,

        @Size(min = 11, max = 11, message = "ifscCode must contain exactly 11 characters")
        @Pattern(
                regexp = "^[A-Z]{4}0[A-Z0-9]{6}$",
                message = "ifscCode must contain 4 letters, 0, and 6 alphanumeric characters"
        )
        String ifscCode,

        @Size(max = 300)
        String location,

        @Pattern(
                regexp = "[0-9]{10}",
                message = "branchContact must be a 10-digit number"
        )
        String branchContact,

        @Email
        @Size(max = 254)
        String branchEmail,

        @Size(max = 200)
        String managerName,

        @Email
        @Size(max = 254)
        String managerEmail,

        @Pattern(
                regexp = "[0-9]{10}",
                message = "contactNumber must be a 10-digit number"
        )
        String contactNumber,

        @Size(max = 100)
        String operatingHours,

        LocalDate dateOpened,

        @Size(max = 500)
        String fullAddress,

        @Size(max = 100)
        String city,

        @Size(max = 100)
        String state,

        @Pattern(
                regexp = "[0-9]{6}",
                message = "pincode must be a 6-digit number"
        )
        String pincode,

        @Size(max = 100)
        String country
) {
}
