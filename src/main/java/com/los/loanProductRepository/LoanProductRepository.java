package com.los.loanProductRepository;

import com.los.loanProductEntity.LoanProduct;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LoanProductRepository extends JpaRepository<LoanProduct, String> {
    List<LoanProduct> findAllByOrderByCreatedAtDesc();
    boolean existsByProductCodeIgnoreCase(String productCode);
    boolean existsByProductCodeIgnoreCaseAndIdNot(String productCode, String id);
}
