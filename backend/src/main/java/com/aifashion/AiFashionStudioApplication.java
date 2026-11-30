package com.aifashion;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class AiFashionStudioApplication {

	public static void main(String[] args) {
		SpringApplication.run(AiFashionStudioApplication.class, args);
	}

}
