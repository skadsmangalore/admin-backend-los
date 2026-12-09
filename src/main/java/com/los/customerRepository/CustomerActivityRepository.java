package com.los.customerRepository;

import com.los.customerEntity.CustomerActivity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerActivityRepository extends JpaRepository<CustomerActivity, String> { }
