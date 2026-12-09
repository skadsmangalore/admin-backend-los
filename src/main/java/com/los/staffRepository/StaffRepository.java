package com.los.staffRepository;

import com.los.staffEntity.StaffMember;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StaffRepository extends JpaRepository<StaffMember, Long> {
    Optional<StaffMember> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
}
