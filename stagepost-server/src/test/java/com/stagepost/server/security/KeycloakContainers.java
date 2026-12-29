package com.stagepost.server.security;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;

/**
 * Test code only: Keycloak with the same development realm as compose.yaml.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public final class KeycloakContainers {

	private static final String REALM = "/keycloak/stagepost-realm.json";

	private KeycloakContainers() {
	}

	/**
	 * Both ports must be known before the start: tokens carry Keycloak's address, and the realm lists the
	 * address to which a browser may return after the login.
	 */
	public static GenericContainer<?> create(int keycloakPort, int serverPort) {
		GenericContainer<?> keycloak = new GenericContainer<>("keycloak/keycloak:26.8.4")
			.withCommand("start-dev", "--import-realm")
			.withEnv("KC_HOSTNAME", "http://localhost:" + keycloakPort)
			.withExposedPorts(8080)
			.withCopyToContainer(Transferable.of(realm(serverPort)), "/opt/keycloak/data/import/stagepost-realm.json")
			.waitingFor(Wait.forHttp("/realms/stagepost").forPort(8080));
		keycloak.setPortBindings(List.of(keycloakPort + ":8080"));
		return keycloak;
	}

	public static int freePort() {
		try (ServerSocket socket = new ServerSocket(0)) {
			return socket.getLocalPort();
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	private static String realm(int serverPort) {
		try (InputStream file = KeycloakContainers.class.getResourceAsStream(REALM)) {
			return new String(file.readAllBytes(), StandardCharsets.UTF_8).replace("http://localhost:8080/",
					"http://localhost:" + serverPort + "/");
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

}
