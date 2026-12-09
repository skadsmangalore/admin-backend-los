package com.los.kycRepository;

import com.los.kycEntity.CustomerAuthSignatory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CustomerAuthSignatoryRepository extends JpaRepository<CustomerAuthSignatory, String> {
	List<CustomerAuthSignatory> findByCustomer_IdAndActiveTrueOrderByFullNameAsc(String customerId);
	List<CustomerAuthSignatory> findByCustomer_IdOrderByFullNameAsc(String customerId);
}
