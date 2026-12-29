package com.stagepost.server.page;

import java.util.List;

import com.stagepost.api.ErrorCode;
import com.stagepost.api.workflow.WorkflowProblem;
import com.stagepost.engine.move.MoveRefusedException;
import com.stagepost.server.error.RequestRefusedException;
import com.stagepost.server.web.ErrorStatus;

import org.springframework.http.HttpStatus;

/**
 * Why something was refused, as shown on a page.
 *
 * <p>Created: 2026-12-29
 *
 * @param fields the fields it is about, empty if none
 * @param problems what is wrong with a workflow file, empty if it is about something else
 * @author Shreyas
 * @since 0.0.1
 */
record Refusal(HttpStatus status, String message, List<String> fields, List<WorkflowProblem> problems) {

	static Refusal of(RequestRefusedException ex) {
		return new Refusal(ErrorStatus.of(ex.code()), ex.getMessage(), list(ex, "fields", String.class),
				list(ex, "problems", WorkflowProblem.class));
	}

	static Refusal of(MoveRefusedException ex) {
		return new Refusal(ErrorStatus.of(ErrorCode.valueOf(ex.reason().name())), ex.getMessage(),
				List.copyOf(ex.fields()), List.of());
	}

	private static <T> List<T> list(RequestRefusedException ex, String property, Class<T> type) {
		return (ex.properties().get(property) instanceof List<?> found) ? found.stream().map(type::cast).toList()
				: List.of();
	}

}
