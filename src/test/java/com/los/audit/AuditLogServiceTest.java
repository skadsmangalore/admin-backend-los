package com.los.audit;

import com.los.authEntity.AdminAccount;
import com.los.authRepository.AdminAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDateTime;
import java.util.List;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuditLogServiceTest {
    private final AuditEventRepository repository = mock(AuditEventRepository.class);
    private final AdminAccountRepository admins = mock(AdminAccountRepository.class);
    private final AuditLogService service = new AuditLogService(repository, admins);

    @SuppressWarnings("unchecked")
    @Test void resolvesExistingAdminIdToEmailInPageListAndCsvWithoutChangingHistory() throws Exception {
        var event = new AuditEvent("Txn", "Admin Portal", "admin-1", null, "ADMIN", null,
                "Loan Application", "Loan Application Created", "POST", "/api/loan-applications",
                "SUCCESS", 201, "127.0.0.1", "Browser", null, LocalDateTime.of(2026, 10, 19, 10, 0));
        var account = new AdminAccount();
        account.setId("admin-1");
        account.setEmail("admin@example.test");
        when(repository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(event)));
        when(admins.findAllById(any())).thenReturn(List.of(account));
        var query = new AuditLogQuery(null, null, null, null, null, 1, 100);
        assertEquals("admin@example.test", service.search(query).items().get(0).actorName());
        assertEquals("admin@example.test", service.all(query).get(0).actorName());
        var output = new ByteArrayOutputStream();
        service.export(query).writeTo(output);
        assertTrue(output.toString(StandardCharsets.UTF_8).contains("\"admin@example.test\""));
        assertNull(event.getActorName());
    }

    @SuppressWarnings("unchecked")
    @Test void returnsFrontendFieldsAndBoundedPage() {
        var event = new AuditEvent("Txn", "Admin Portal", "admin-1", null, "ADMIN", "C000007",
                "Customer Management", "Customer Updated", "PATCH", "/api/customers/C000007",
                "SUCCESS", 200, "127.0.0.1", "Browser", null, LocalDateTime.of(2026, 10, 19, 10, 0));
        when(repository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(event)));
        var page = service.search(new AuditLogQuery(null, null, null, null, null, 1, 10000));
        assertEquals(1, page.items().size());
        assertEquals("Customer Management", page.items().get(0).moduleName());
        assertEquals("2026-10-19T10:00:00Z", page.items().get(0).createdAt());
        assertEquals(100, page.pageSize());
        assertNull(page.items().get(0).actorName());
        verify(repository).findAll(any(Specification.class), argThat((Pageable p) -> p.getPageSize() == 100));
    }

    @Test void rejectsInvertedDateRange() {
        assertThrows(IllegalArgumentException.class, () -> service.search(new AuditLogQuery(
                null, null, "2026-10-20", "2026-10-19", null, 1, 10)));
    }

    @SuppressWarnings("unchecked")
    @Test void presentsLegacyFailedCreationAsAttemptWithoutChangingStoredEvent() throws Exception {
        var event = new AuditEvent("Txn", "Admin Portal", null, null, null, null,
                "Loan Application", "Loan Application Created", "POST", "/api/loan-applications",
                "FAILED", 401, "127.0.0.1", "Browser", null, LocalDateTime.of(2026, 10, 19, 12, 16));
        when(repository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(event)));
        var query = new AuditLogQuery(null, null, null, null, null, 1, 100);
        assertEquals("Loan Application Creation Attempt", service.search(query).items().get(0).actionName());
        assertEquals("Loan Application Created", event.getActionName());
        var output = new ByteArrayOutputStream();
        service.export(query).writeTo(output);
        assertTrue(output.toString(StandardCharsets.UTF_8).contains("Loan Application Creation Attempt"));
    }

    @SuppressWarnings("unchecked")
    @Test void exportsCsvWithHeaderAndFormulaSafeValues() throws Exception {
        var event = new AuditEvent("Txn", "Admin Portal", "admin-1", "=2+2", "ADMIN", "C000007",
                "Customer Management", "Customer Updated", "PATCH", "/api/customers/C000007",
                "SUCCESS", 200, "127.0.0.1", "Browser", null, LocalDateTime.of(2026, 10, 19, 10, 0));
        when(repository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(event)));
        var output = new ByteArrayOutputStream();
        service.export(new AuditLogQuery(null, null, null, null, false, 1, 100)).writeTo(output);
        String csv = output.toString(StandardCharsets.UTF_8);
        assertTrue(csv.contains("\"Customer ID\""));
        assertTrue(csv.contains("\"'=2+2\""));
        assertTrue(csv.contains("\"C000007\""));
    }
}
