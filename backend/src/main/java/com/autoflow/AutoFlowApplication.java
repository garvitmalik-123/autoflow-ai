package com.autoflow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class AutoFlowApplication {

    public static void main(String[] args) {
        SpringApplication.run(AutoFlowApplication.class, args);
    }
}
