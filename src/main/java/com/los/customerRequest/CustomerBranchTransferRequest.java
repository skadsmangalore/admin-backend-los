package com.los.customerRequest;

import jakarta.validation.constraints.NotBlank;

public record CustomerBranchTransferRequest(@NotBlank String branchId) {}
