package com.aifashion;

import org.springframework.boot.SpringApplication;

/**
 * Runs the app against a throwaway Postgres container: {@code ./gradlew bootTestRun}.
 */
public class TestAiFashionStudioApplication {

	public static void main(String[] args) {
		SpringApplication.from(AiFashionStudioApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
