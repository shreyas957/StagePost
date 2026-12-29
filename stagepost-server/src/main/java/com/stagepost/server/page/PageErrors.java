package com.stagepost.server.page;

import com.stagepost.engine.move.MoveRefusedException;
import com.stagepost.server.error.ExceptionWithoutMessages;
import com.stagepost.server.error.RequestRefusedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.ModelAndView;

/**
 * Shows errors of the pages as a page. Everything else is answered by {@code ProblemHandler}.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
@ControllerAdvice(basePackageClasses = PageErrors.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
class PageErrors {

	private static final Logger log = LoggerFactory.getLogger(PageErrors.class);

	@ExceptionHandler
	ModelAndView refused(RequestRefusedException ex) {
		Refusal refusal = Refusal.of(ex);
		return page(refusal.status(), refusal.message());
	}

	@ExceptionHandler
	ModelAndView refusedByTheWorkflow(MoveRefusedException ex) {
		Refusal refusal = Refusal.of(ex);
		return page(refusal.status(), refusal.message());
	}

	/** An address with something that is not an ID or a number. */
	@ExceptionHandler
	ModelAndView wrongAddress(MethodArgumentTypeMismatchException ex) {
		return page(HttpStatus.NOT_FOUND, null);
	}

	@ExceptionHandler
	ModelAndView other(Exception ex) {
		HttpStatusCode status = (ex instanceof ErrorResponse response) ? response.getStatusCode()
				: HttpStatus.INTERNAL_SERVER_ERROR;
		if (status.is5xxServerError()) {
			log.error("Page failed", ExceptionWithoutMessages.of(ex));
		}
		return page(status, null);
	}

	private static ModelAndView page(HttpStatusCode status, String message) {
		ModelAndView page = new ModelAndView("error", status);
		page.addObject("status", status.value());
		page.addObject("explanation", message);
		return page;
	}

}
