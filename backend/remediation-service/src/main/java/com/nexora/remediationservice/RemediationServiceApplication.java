package com.nexora.remediationservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = {"com.nexora.remediationservice", "com.nexora.common"})
public class RemediationServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(RemediationServiceApplication.class, args);
    }
}

