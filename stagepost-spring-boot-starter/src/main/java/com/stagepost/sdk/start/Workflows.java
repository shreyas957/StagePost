package com.stagepost.sdk.start;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import com.stagepost.api.ErrorCode;
import com.stagepost.api.instance.InstanceAnswer;
import com.stagepost.api.instance.StartRequest;
import com.stagepost.sdk.json.SdkJson;
import com.stagepost.sdk.login.ServiceLogin;
import com.stagepost.sdk.login.StarterIdProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.util.Assert;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * Starts workflows in StagePost.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class Workflows {

	private static final Logger log = LoggerFactory.getLogger(Workflows.class);

	private static final int TRIES = 3;

	// Others would arrive as "?" in the header, so two different keys could become the same.
	private static final Pattern KEY = Pattern.compile("[\\x20-\\x7e]{1,100}");

	private static final Duration WAIT = Duration.ofMillis(500);

	// StagePost itself never answers these: they come from something in front of it, so a second try can help.
	private static final Set<Integer> TRY_AGAIN = Set.of(502, 503, 504);

	private final RestClient restClient;

	private final SdkJson json;

	private final ServiceLogin serviceLogin;

	private final StarterIdProvider starterIdProvider;

	/**
	 * @param restClient client with StagePost's address and time limits
	 */
	public Workflows(RestClient restClient, SdkJson json, ServiceLogin serviceLogin,
			StarterIdProvider starterIdProvider) {
		this.restClient = restClient;
		this.json = json;
		this.serviceLogin = serviceLogin;
		this.starterIdProvider = starterIdProvider;
	}

	/**
	 * Starts a workflow. If the connection fails or times out, the same request is sent again with the same
	 * key, up to 3 times in total, so it cannot start twice.
	 * @return where the new instance is now
	 * @throws StartFailedException if StagePost refuses it or does not answer
	 * @throws IllegalStateException if no person is signed in and the start names no starter
	 */
	public InstanceAnswer start(WorkflowStart start) {
		byte[] body = this.json.write(toRequest(start));
		String key = key(start);
		for (int attempt = 1;; attempt++) {
			try {
				Answer answer = send(key, body);
				if (answer.status() == 401 && attempt == 1) {
					// The login may have been kept too long. A new one can be tried at once.
					this.serviceLogin.refused();
					continue;
				}
				if (!TRY_AGAIN.contains(answer.status()) || attempt == TRIES) {
					return read(answer);
				}
				log.warn("Starting a workflow got status {}, try {} of {}", answer.status(), attempt, TRIES);
			}
			catch (ResourceAccessException ex) {
				if (attempt == TRIES) {
					throw new StartFailedException(
							"No answer from StagePost after " + TRIES + " tries; the instance may exist", null, null,
							ex);
				}
				log.warn("Starting a workflow got no answer, try {} of {}", attempt, TRIES);
			}
			pause(WAIT.multipliedBy(attempt));
		}
	}

	private static String key(WorkflowStart start) {
		String key = start.idempotencyKey();
		if (key == null) {
			return UUID.randomUUID().toString();
		}
		Assert.isTrue(!key.isBlank() && KEY.matcher(key).matches(),
				"idempotencyKey must have 1 to 100 letters, digits or signs from ASCII");
		return key;
	}

	private StartRequest toRequest(WorkflowStart start) {
		Assert.hasText(start.workflow(), "The start has no workflow name");
		Assert.hasText(start.recordKey(), "The start has no recordKey");
		Assert.notNull(start.data(), "The start has no data");
		String starterId = (start.starterId() != null) ? start.starterId() : this.starterIdProvider.currentStarterId();
		if (starterId == null || starterId.isBlank()) {
			throw new IllegalStateException("Cannot tell who starts the workflow: no person is signed in through"
					+ " OpenID Connect. Set starterId(...) on the start, or add a StarterIdProvider bean");
		}
		Map<String, Object> previousData = (start.previousData() != null) ? this.json.toMap(start.previousData())
				: null;
		return new StartRequest(start.workflow(), start.recordKey(), starterId, start.pageUrl(), start.baseVersion(),
				previousData, this.json.toMap(start.data()));
	}

	private Answer send(String key, byte[] body) {
		HttpHeaders login = login();
		return this.restClient.post()
			.uri("/api/v1/instances")
			.headers(headers -> headers.putAll(login))
			.header(StartRequest.IDEMPOTENCY_KEY_HEADER, key)
			.contentType(MediaType.APPLICATION_JSON)
			.accept(MediaType.APPLICATION_JSON, MediaType.APPLICATION_PROBLEM_JSON)
			.body(body)
			.exchange((request, response) -> toAnswer(response));
	}

	private HttpHeaders login() {
		HttpHeaders login = new HttpHeaders();
		try {
			this.serviceLogin.addTo(login);
		}
		catch (IllegalStateException ex) {
			throw ex;
		}
		catch (RuntimeException ex) {
			throw new StartFailedException("Could not sign in to StagePost", null, null, ex);
		}
		return login;
	}

	private static Answer toAnswer(ClientHttpResponse response) throws IOException {
		return new Answer(response.getStatusCode().value(), response.getBody().readAllBytes());
	}

	private InstanceAnswer read(Answer answer) {
		if (answer.status() == 200 || answer.status() == 201) {
			try {
				return this.json.read(answer.body(), InstanceAnswer.class);
			}
			catch (JacksonException ex) {
				throw new StartFailedException("StagePost's answer cannot be read; the instance may exist", null, null,
						null);
			}
		}
		throw refused(answer);
	}

	private StartFailedException refused(Answer answer) {
		JsonNode problem = this.json.readTreeOrEmpty(answer.body());
		String code = problem.path("code").asString("");
		String detail = problem.path("detail").asString("");
		return new StartFailedException(
				("StagePost refused the start with status " + answer.status() + " " + code + " " + detail).strip(),
				knownCode(code), knownId(problem.path("instanceId").asString("")), null);
	}

	private static ErrorCode knownCode(String code) {
		for (ErrorCode known : ErrorCode.values()) {
			if (known.name().equals(code)) {
				return known;
			}
		}
		return null;
	}

	private static UUID knownId(String id) {
		try {
			return UUID.fromString(id);
		}
		catch (IllegalArgumentException ex) {
			return null;
		}
	}

	private static void pause(Duration time) {
		try {
			Thread.sleep(time);
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new StartFailedException("Interrupted while starting; the instance may exist", null, null, ex);
		}
	}

	private record Answer(int status, byte[] body) {
	}

}
