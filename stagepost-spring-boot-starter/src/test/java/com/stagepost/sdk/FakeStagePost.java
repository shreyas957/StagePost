package com.stagepost.sdk;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.Executors;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Test code only: stands in for the StagePost server and for the login provider's token address.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public class FakeStagePost implements AutoCloseable {

	public static final String STARTED = """
			{"instanceId":"0c9a7c1e-52b4-4f0e-8c55-3f7d6a1b9e24","status":"RUNNING","state":"check","visit":1,\
			"revision":1,"somethingNew":true}""";

	public final List<Request> requests = Collections.synchronizedList(new ArrayList<>());

	public final List<String> tokenRequests = Collections.synchronizedList(new ArrayList<>());

	private final Queue<Answer> answers = new ArrayDeque<>();

	private final HttpServer server;

	public FakeStagePost() throws IOException {
		this.server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		this.server.setExecutor(Executors.newCachedThreadPool());
		this.server.createContext("/api/v1/instances", this::instances);
		this.server.createContext("/token", exchange -> {
			this.tokenRequests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			respond(exchange, 200, "{\"access_token\":\"service-token\",\"token_type\":\"Bearer\",\"expires_in\":300}");
		});
		this.server.start();
	}

	public URI url() {
		return URI.create("http://127.0.0.1:" + this.server.getAddress().getPort());
	}

	/** The next answer. Without any, a start succeeds. */
	public FakeStagePost answer(int status, String body) {
		this.answers.add(new Answer(status, body, 0));
		return this;
	}

	/** The next answer comes too late. */
	public FakeStagePost answerLate(long millis) {
		this.answers.add(new Answer(201, STARTED, millis));
		return this;
	}

	private void instances(HttpExchange exchange) throws IOException {
		String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
		this.requests.add(new Request(exchange.getRequestHeaders().getFirst("Idempotency-Key"),
				exchange.getRequestHeaders().getFirst("Authorization"), body));
		Answer answer = this.answers.isEmpty() ? new Answer(201, STARTED, 0) : this.answers.remove();
		try {
			Thread.sleep(answer.delay());
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
		}
		respond(exchange, answer.status(), answer.body());
	}

	private static void respond(HttpExchange exchange, int status, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		exchange.sendResponseHeaders(status, bytes.length);
		exchange.getResponseBody().write(bytes);
		exchange.close();
	}

	@Override
	public void close() {
		this.server.stop(0);
	}

	/** What the server received. */
	public record Request(String key, String authorization, String body) {
	}

	private record Answer(int status, String body, long delay) {
	}

}
