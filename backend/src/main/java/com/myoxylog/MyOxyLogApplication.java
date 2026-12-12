package com.myoxylog;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class MyOxyLogApplication {

    public static void main(String[] args) {
        SpringApplication.run(MyOxyLogApplication.class, args);
    }
}
