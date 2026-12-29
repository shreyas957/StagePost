package com.stagepost.server.web;

import com.stagepost.server.instance.RecordSettings;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Adds the filter for large requests. As a component it would also be part of every {@code
 * @WebMvcTest}.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@Configuration(proxyBeanMethods = false)
class WebConfiguration {

	@Bean
	BodyLimitFilter bodyLimitFilter(RecordSettings settings) {
		return new BodyLimitFilter(settings);
	}

}
