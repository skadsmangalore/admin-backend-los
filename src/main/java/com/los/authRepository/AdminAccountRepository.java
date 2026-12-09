package com.los.authRepository;

import com.los.authEntity.AdminAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface AdminAccountRepository extends JpaRepository<AdminAccount, String> {
    boolean existsByEmailIgnoreCase(String email);
    Optional<AdminAccount> findByEmailIgnoreCase(String email);
}