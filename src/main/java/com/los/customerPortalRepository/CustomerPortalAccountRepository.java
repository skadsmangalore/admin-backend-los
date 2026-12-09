package com.los.customerPortalRepository;

import com.los.customerPortalEntity.CustomerPortalAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CustomerPortalAccountRepository extends JpaRepository<CustomerPortalAccount, String> {
	Optional<CustomerPortalAccount> findByCustomer_Id(String customerId);
	boolean existsByCbsCustomerIdAndCustomer_IdNot(String cbsCustomerId, String customerId);
	boolean existsByAccountNumberAndCustomer_IdNot(String accountNumber, String customerId);
}
