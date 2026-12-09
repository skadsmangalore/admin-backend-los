package com.los.loanApplication;

import java.math.BigDecimal;
import java.time.LocalDate;

interface CbsFdTestSource {
    record Facts(String cbsCustomerId, String holderName, BigDecimal principalAmount,
                 BigDecimal interestRate, LocalDate maturityDate, String status) {}
    Facts find(String fdAccountNo);
}
