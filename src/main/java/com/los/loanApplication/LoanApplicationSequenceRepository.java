package com.los.loanApplication;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface LoanApplicationSequenceRepository extends JpaRepository<LoanApplicationSequence, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select sequence from LoanApplicationSequence sequence where sequence.loanType = :loanType")
    Optional<LoanApplicationSequence> lockByLoanType(@Param("loanType") String loanType);
}
