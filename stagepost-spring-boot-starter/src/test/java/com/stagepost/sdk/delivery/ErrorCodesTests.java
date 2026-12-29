package com.stagepost.sdk.delivery;

import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.Test;

import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Codes made from exception types.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
class ErrorCodesTests {

	@Test
	void useOnlyTheTypesName() {
		assertThat(ErrorCodes.of(new DataIntegrityViolationException("secret"))).isEqualTo("DATA_INTEGRITY_VIOLATION");
		assertThat(ErrorCodes.of(new TimeoutException())).isEqualTo("TIMEOUT");
		assertThat(ErrorCodes.of(new Exception())).isEqualTo("EXCEPTION");
		assertThat(ErrorCodes.of(new SQLError2())).isEqualTo("SQL_ERROR2");
		assertThat(ErrorCodes.of(new RuntimeException() {
		})).isEqualTo("ERROR");
		assertThat(ErrorCodes.of(new AVeryLongNameThatGoesOnAndOnUntilItIsMuchLongerThanSixtyFourCharacters()))
			.hasSize(64)
			.matches("[A-Z0-9_]+");
	}

	static class SQLError2 extends RuntimeException {

	}

	static class AVeryLongNameThatGoesOnAndOnUntilItIsMuchLongerThanSixtyFourCharacters extends RuntimeException {

	}

}
