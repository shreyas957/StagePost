package com.stagepost.server;

import com.stagepost.server.security.HeaderLoginConfiguration;

import org.springframework.boot.SpringApplication;

public class TestStagePostServerApplication {

	public static void main(String[] args) {
		SpringApplication.from(StagePostServerApplication::main)
			.with(TestcontainersConfiguration.class, HeaderLoginConfiguration.class)
			.run(args);
	}

}
