package com.stagepost.server.definition;

import com.stagepost.engine.WorkflowEngine;
import com.stagepost.engine.checker.WorkflowChecker;
import com.stagepost.engine.reader.WorkflowReader;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Makes the engine's classes available to the services. The engine itself knows nothing about Spring.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Configuration(proxyBeanMethods = false)
class EngineConfiguration {

	@Bean
	WorkflowEngine workflowEngine() {
		return new WorkflowEngine();
	}

	@Bean
	WorkflowReader workflowReader() {
		return new WorkflowReader();
	}

	@Bean
	WorkflowChecker workflowChecker() {
		return new WorkflowChecker();
	}

}
