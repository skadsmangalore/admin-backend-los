package com.los.staffService;

import com.los.authService.PasswordHashService;
import com.los.branchEntity.Branch;
import com.los.branchRepository.BranchRepository;
import com.los.staffEntity.StaffMember;
import com.los.staffRepository.StaffRepository;
import com.los.staffRequest.StaffRequests;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class StaffJoiningDateTest {
    private final StaffRepository staff = mock(StaffRepository.class);
    private final BranchRepository branches = mock(BranchRepository.class);
    private final PasswordHashService passwords = mock(PasswordHashService.class);
    private final StaffService service = new StaffService(staff, branches, passwords);
    private Branch branch;

    @BeforeEach
    void setup() {
        branch = new Branch();
        ReflectionTestUtils.setField(branch, "id", 1L);
        branch.setBranchId("BRN-0001");
        branch.setBankName("Test bank");
        branch.setStatus("Active");
        branch.setDateOpened(LocalDate.of(2026, 1, 10));
        when(branches.findById(1L)).thenReturn(Optional.of(branch));
        when(passwords.hash(any())).thenReturn("hashed");
    }

    private StaffRequests.Create create(LocalDate joined) {
        return new StaffRequests.Create("Test Person", "test@example.com", "9876543210", 1L,
                "Staff Member", joined, "Password1!", Set.of());
    }

    @Test
    void creationRejectsBeforeOrOnOpeningDateAndAcceptsFollowingDay() {
        assertThrows(IllegalArgumentException.class, () -> service.create(create(LocalDate.of(2026, 1, 9))));
        assertThrows(IllegalArgumentException.class, () -> service.create(create(LocalDate.of(2026, 1, 10))));
        verify(staff, never()).saveAndFlush(any());
        when(staff.saveAndFlush(any())).thenAnswer(invocation -> {
            StaffMember member = invocation.getArgument(0);
            ReflectionTestUtils.setField(member, "id", 10L);
            return member;
        });
        assertEquals(LocalDate.of(2026, 1, 11), service.create(create(LocalDate.of(2026, 1, 11))).dateJoined());
    }

    @Test
    void updateAlsoRejectsDateOnOrBeforeBranchOpening() {
        StaffMember member = new StaffMember();
        ReflectionTestUtils.setField(member, "id", 10L);
        member.setFullName("Test Person");
        member.setBranch(branch);
        when(staff.findById(10L)).thenReturn(Optional.of(member));
        var update = new StaffRequests.Update("Test Person", "test@example.com", "9876543210", 1L,
                "Staff Member", LocalDate.of(2026, 1, 10), Set.of());
        assertThrows(IllegalArgumentException.class, () -> service.update(10L, update));
        verify(staff, never()).save(any());
    }

    @Test
    void missingBranchOpeningDateDoesNotAllowSave() {
        branch.setDateOpened(null);
        assertThrows(IllegalArgumentException.class, () -> service.create(create(LocalDate.of(2026, 1, 11))));
        verify(staff, never()).saveAndFlush(any());
    }
}
