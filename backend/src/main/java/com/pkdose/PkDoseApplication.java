package com.pkdose;

import com.pkdose.config.PkProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(PkProperties.class)
public class PkDoseApplication {
    public static void main(String[] args) {
        SpringApplication.run(PkDoseApplication.class, args);
    }
}
