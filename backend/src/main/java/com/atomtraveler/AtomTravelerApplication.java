package com.atomtraveler;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
@MapperScan("com.atomtraveler.mapper")
public class AtomTravelerApplication {

    public static void main(String[] args) {
        SpringApplication.run(AtomTravelerApplication.class, args);
    }
}
