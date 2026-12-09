package com.los.loanProductRepository;

import com.los.loanProductEntity.LoanBenchmarkRate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LoanBenchmarkRateRepository extends JpaRepository<LoanBenchmarkRate, String> {
    List<LoanBenchmarkRate> findAllByOrderByBenchmarkNameAsc();
}
