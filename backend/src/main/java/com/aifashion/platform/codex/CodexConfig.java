package com.aifashion.platform.codex;

import java.time.Clock;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class CodexConfig {

	@Bean(destroyMethod = "stop")
	CodexCli codexCli(CodexProperties properties, Clock clock) {
		return new CodexCli(properties.binary(), clock);
	}

	@Bean
	CodexUsage codexUsage(tools.jackson.databind.json.JsonMapper json) {
		return new CodexUsage(java.nio.file.Path.of(System.getProperty("user.home"), ".codex", "sessions"), json);
	}

	@ConfigurationProperties("app.codex")
	record CodexProperties(String binary) {

		CodexProperties {
			binary = binary == null ? "codex" : binary;
		}

	}

}
