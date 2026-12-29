package com.stagepost.server;

import com.stagepost.server.security.LoginProviderConfiguration;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

@SpringBootApplication
@Import(LoginProviderConfiguration.class)
public class StagePostServerApplication {

	public static void main(String[] args) {
		SpringApplication.run(StagePostServerApplication.class, args);
	}

}
