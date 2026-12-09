package com.los.staffResponse;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record StaffResponse(
        Long id,
        String staffCode,
        String fullName,
        String email,
        String phone,
        Long branchId,
        String branchCode,
        String branchName,
        String branchType,
        String location,
        String role,
        LocalDate dateJoined,
        String status,
        List<String> permissionCodes,
        LocalDateTime createdAt) {}
