package com.los.customerPortalServiceImpl;

import com.los.customerPortalEntity.CustomerPasswordSetupToken;
import com.los.customerPortalRepository.CustomerPasswordSetupTokenRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class CustomerPasswordSetupMailStatusService {
	private final CustomerPasswordSetupTokenRepository tokenRepository;

	public CustomerPasswordSetupMailStatusService(CustomerPasswordSetupTokenRepository tokenRepository) {
		this.tokenRepository = tokenRepository;
	}

	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void record(String tokenId, boolean sent) {
		CustomerPasswordSetupToken token = tokenRepository.findById(tokenId)
				.orElseThrow(() -> new IllegalStateException("Password setup token was not found"));
		LocalDateTime now = LocalDateTime.now();
		token.setEmailStatus(sent ? "SENT" : "FAILED");
		token.setEmailAttemptedAt(now);
		token.setEmailSentAt(sent ? now : null);
		tokenRepository.save(token);
	}
}
