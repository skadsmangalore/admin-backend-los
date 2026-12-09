package com.los.customerPortalRepository;

import com.los.customerPortalEntity.CustomerPasswordSetupToken;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CustomerPasswordSetupTokenRepository extends JpaRepository<CustomerPasswordSetupToken, String> {
	Optional<CustomerPasswordSetupToken> findByTokenHash(String tokenHash);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select token from CustomerPasswordSetupToken token "
			+ "join fetch token.portalAccount account "
			+ "where token.tokenHash = :tokenHash")
	Optional<CustomerPasswordSetupToken> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

	List<CustomerPasswordSetupToken> findByPortalAccount_IdAndUsedAtIsNullAndRevokedAtIsNull(String portalAccountId);

	Optional<CustomerPasswordSetupToken> findFirstByPortalAccount_IdOrderByCreatedAtDesc(String portalAccountId);
}
