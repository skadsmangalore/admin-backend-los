package com.los.loanProductEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "LOS_LOAN_BENCHMARK_RATE")
@Getter
@Setter
@NoArgsConstructor
public class LoanBenchmarkRate {
    @Id
    @Column(name = "BENCHMARK_NAME", length = 50)
    private String benchmarkName;

    @Column(name = "DISPLAY_NAME", nullable = false, length = 100)
    private String displayName;

    @Column(name = "BENCHMARK_RATE", nullable = false, precision = 9, scale = 4)
    private BigDecimal benchmarkRate;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;

    @Version
    @Column(name = "VERSION", nullable = false)
    private Long version;
}
