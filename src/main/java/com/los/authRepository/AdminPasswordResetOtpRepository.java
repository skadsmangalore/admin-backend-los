package com.los.authRepository;

import com.los.authEntity.AdminPasswordResetOtp;
import com.los.authEntity.OtpPurpose;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AdminPasswordResetOtpRepository
        extends JpaRepository<AdminPasswordResetOtp, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AdminPasswordResetOtp>
    findTopByAdminIdAndPurposeOrderByCreatedAtDesc(String adminId, OtpPurpose purpose);

    void deleteByAdminIdAndPurpose(String adminId, OtpPurpose purpose);
}
