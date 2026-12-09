package com.los.loanProductRequest;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RejectLoanProductRequest(
        @NotBlank(message = "remarks is required")
        @Size(max = 500, message = "remarks cannot exceed 500 characters")
        String remarks
) {
}
