package com.shadowbase;

import com.shadowbase.config.ShadowBaseProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(ShadowBaseProperties.class)
public class ShadowBaseApplication {

    public static void main(String[] args) {
        SpringApplication.run(ShadowBaseApplication.class, args);
    }
}
