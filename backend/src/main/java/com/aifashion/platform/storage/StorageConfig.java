package com.aifashion.platform.storage;

import java.nio.file.Path;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class StorageConfig {

	@Bean
	FileStorage fileStorage(StorageProperties properties) {
		return new LocalFileStorage(properties.root());
	}

	@ConfigurationProperties("app.storage")
	record StorageProperties(Path root) {
	}

}
