package com.los.staffController;

import com.los.staffRequest.StaffRequests;
import com.los.staffResponse.StaffResponse;
import com.los.staffService.StaffService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/staff")
public class StaffController {
    private final StaffService staff;

    public StaffController(StaffService staff) { this.staff = staff; }

    @GetMapping
    public List<StaffResponse> list() { return staff.list(); }

    @GetMapping("/{id}")
    public StaffResponse get(@PathVariable Long id) { return staff.get(id); }

    @PostMapping
    public ResponseEntity<StaffResponse> create(@Valid @RequestBody StaffRequests.Create request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(staff.create(request));
    }

    @PutMapping("/{id}")
    public StaffResponse update(@PathVariable Long id, @Valid @RequestBody StaffRequests.Update request) {
        return staff.update(id, request);
    }

    @PostMapping("/{id}/deactivate")
    public StaffResponse deactivate(@PathVariable Long id) { return staff.setActive(id, false); }

    @PostMapping("/{id}/activate")
    public StaffResponse activate(@PathVariable Long id) { return staff.setActive(id, true); }

    @PostMapping("/{id}/reset-password")
    public ResponseEntity<Void> resetPassword(@PathVariable Long id,
            @Valid @RequestBody StaffRequests.ResetPassword request) {
        staff.resetPassword(id, request);
        return ResponseEntity.noContent().build();
    }
}
