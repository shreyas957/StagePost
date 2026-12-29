package com.stagepost.server;

import org.springframework.boot.SpringApplication;

public class TestStagePostServerApplication {

	public static void main(String[] args) {
		SpringApplication.from(StagePostServerApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
