package com.los;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.TimeZone;

@SpringBootApplication
public class LosCustomerApplication {
    public static void main(String[] args) {
        configureBusinessTimeZone();
        SpringApplication.run(LosCustomerApplication.class, args);
    }

    private static void configureBusinessTimeZone() {
        System.setProperty("user.timezone", "Asia/Kolkata");
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"));
    }
}
