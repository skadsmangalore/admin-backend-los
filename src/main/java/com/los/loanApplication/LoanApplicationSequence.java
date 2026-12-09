package com.los.loanApplication;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "LOS_LOAN_APPLICATION_SEQUENCE")
@Getter
@Setter
public class LoanApplicationSequence {
    @Id
    @Column(name = "LOAN_TYPE", length = 60, nullable = false)
    private String loanType;

    @Column(name = "LAST_NUMBER", nullable = false)
    private long lastNumber;
}
