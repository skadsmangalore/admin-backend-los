package com.los.staffService;

import com.los.authService.PasswordHashService;
import com.los.branchEntity.Branch;
import com.los.branchRepository.BranchRepository;
import com.los.staffEntity.StaffMember;
import com.los.staffRepository.StaffRepository;
import com.los.staffRequest.StaffRequests;
import com.los.staffResponse.StaffResponse;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class StaffService {
    private static final Set<String> ROLES = Set.of(
            "Administrator", "Branch Manager", "Staff Member", "Auditor", "Teller");
    private static final Set<String> SERVICES = Set.of(
            "CUSTOMER_MANAGEMENT", "DEPOSITS_AND_SCHEMES", "LOAN", "FUND_TRANSFERS",
            "CHEQUE_MANAGEMENT", "MOBILE_BANKING", "NET_BANKING", "LOCKERS", "DEBIT_CARDS", "TEST");

    private final StaffRepository staff;
    private final BranchRepository branches;
    private final PasswordHashService passwords;

    public StaffService(StaffRepository staff, BranchRepository branches, PasswordHashService passwords) {
        this.staff = staff;
        this.branches = branches;
        this.passwords = passwords;
    }

    @Transactional(readOnly = true)
    public List<StaffResponse> list() {
        return staff.findAll().stream().map(this::response)
                .sorted((a, b) -> a.staffCode().compareTo(b.staffCode())).toList();
    }

    @Transactional(readOnly = true)
    public StaffResponse get(Long id) { return response(find(id)); }

    public StaffResponse create(StaffRequests.Create request) {
        String email = email(request.email());
        if (staff.existsByEmailIgnoreCase(email)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Staff email already exists");
        validatePassword(request.password());
        StaffMember member = new StaffMember();
        member.setCreatedAt(LocalDateTime.now());
        member.setStatus("Active");
        member.setPasswordHash(passwords.hash(request.password()));
        assign(member, request.fullName(), email, request.phone(), request.branchId(),
                request.role(), request.dateJoined(), request.permissionCodes());
        return response(staff.saveAndFlush(member));
    }

    public StaffResponse update(Long id, StaffRequests.Update request) {
        StaffMember member = find(id);
        if (!member.getFullName().equals(request.fullName().trim())) {
            throw new IllegalArgumentException("Full name cannot be changed for an existing staff member");
        }
        String email = email(request.email());
        staff.findByEmailIgnoreCase(email).ifPresent(existing -> {
            if (!existing.getId().equals(id)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Staff email already exists");
        });
        assign(member, request.fullName(), email, request.phone(), request.branchId(),
                request.role(), request.dateJoined(), request.permissionCodes());
        return response(staff.save(member));
    }

    public StaffResponse setActive(Long id, boolean active) {
        StaffMember member = find(id);
        if (active && !"Active".equalsIgnoreCase(member.getBranch().getStatus())) {
            throw new IllegalArgumentException("Assign an active branch before activating this staff member");
        }
        member.setStatus(active ? "Active" : "Inactive");
        member.setUpdatedAt(LocalDateTime.now());
        return response(staff.save(member));
    }

    public void resetPassword(Long id, StaffRequests.ResetPassword request) {
        validatePassword(request.newPassword());
        StaffMember member = find(id);
        member.setPasswordHash(passwords.hash(request.newPassword()));
        member.setUpdatedAt(LocalDateTime.now());
        staff.save(member);
    }

    private void assign(StaffMember member, String name, String email, String phone,
            Long branchId, String role, java.time.LocalDate dateJoined, Set<String> permissionCodes) {
        if (!ROLES.contains(role)) throw new IllegalArgumentException("Unsupported staff role");
        Set<String> validated = new HashSet<>(permissionCodes == null ? Set.of() : permissionCodes);
        if (validated.stream().anyMatch(code -> code == null || !validPermission(code))) {
            throw new IllegalArgumentException("Unsupported service permission");
        }
        Branch branch = branches.findById(branchId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Branch not found"));
        if (!"Active".equalsIgnoreCase(branch.getStatus())
                && (member.getBranch() == null || !member.getBranch().getId().equals(branchId))) {
            throw new IllegalArgumentException("Select an active branch");
        }
        if (branch.getDateOpened() == null) {
            throw new IllegalArgumentException("The selected branch has no opening date. Update the branch before saving staff");
        }
        if (dateJoined == null || !dateJoined.isAfter(branch.getDateOpened())) {
            throw new IllegalArgumentException("Date of joining must be after the selected branch opening date (" + branch.getDateOpened() + ")");
        }
        member.setFullName(name.trim());
        member.setEmail(email);
        member.setPhone(phone);
        member.setBranch(branch);
        member.setRole(role);
        member.setDateJoined(dateJoined);
        member.getPermissionCodes().clear();
        member.getPermissionCodes().addAll(validated);
        member.setUpdatedAt(LocalDateTime.now());
    }

    private boolean validPermission(String code) {
        for (String service : SERVICES) {
            if (code.equals(service + "_CREATE") || code.equals(service + "_MODIFY")) return true;
        }
        return false;
    }

    private void validatePassword(String value) {
        if (value == null || !value.matches("^(?=.*[a-z])(?=.*[A-Z])(?=.*[0-9])(?=.*[^A-Za-z0-9]).{8,72}$")) {
            throw new IllegalArgumentException("Password must be 8–72 characters with uppercase, lowercase, number, and special character");
        }
    }

    private String email(String value) { return value.trim().toLowerCase(Locale.ROOT); }

    private StaffMember find(Long id) {
        return staff.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Staff member not found"));
    }

    private StaffResponse response(StaffMember member) {
        Branch branch = member.getBranch();
        return new StaffResponse(member.getId(), "STF-" + String.format("%06d", member.getId()),
                member.getFullName(), member.getEmail(), member.getPhone(), branch.getId(), branch.getBranchId(),
                branch.getBranchName() == null || branch.getBranchName().isBlank() ? branch.getBankName() : branch.getBranchName(),
                branch.getType(), branch.getLocation(), member.getRole(), member.getDateJoined(), member.getStatus(),
                member.getPermissionCodes().stream().sorted().toList(), member.getCreatedAt());
    }
}
