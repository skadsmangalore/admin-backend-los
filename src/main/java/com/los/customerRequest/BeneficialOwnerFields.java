package com.los.customerRequest;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Shared shape of create and PATCH owner rows. */
public interface BeneficialOwnerFields {
    String name();
    String panOrId();
    BigDecimal sharePercentage();
    String aadhaar();
    LocalDate dob();
    String gender();
    String nationality();
    String address();
    String mobile();
    String email();
    BigDecimal controlPercentage();
    String natureOfControl();
    String cersaiRegistrationNo();
    String existingCustomerId();
    Boolean isPEP();
}
