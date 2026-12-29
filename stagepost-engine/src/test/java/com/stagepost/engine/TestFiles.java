package com.stagepost.engine;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.stagepost.engine.definition.WorkflowDefinition;
import com.stagepost.engine.definition.WorkflowProblem;
import com.stagepost.engine.reader.WorkflowReader;

/**
 * Reads the workflow files under {@code src/test/resources}.
 *
 * <p>Created: 2026-12-29
 *
 * @author Shreyas
 * @since 0.0.1
 */
public final class TestFiles {

	private static final Path ROOT = Path.of("src/test/resources");

	private static final Pattern EXPECTED = Pattern.compile("# line (\\d+): (.*)");

	private TestFiles() {
	}

	/** A file whose first line says which problem it was written to have. */
	public record Bad(String name, String text, int line, String message) {

		public void assertOnlyProblem(List<WorkflowProblem> problems) {
			if (problems.size() != 1 || problems.get(0).line() != line
					|| !problems.get(0).message().startsWith(message)) {
				throw new AssertionError("expected line " + line + ": " + message + "\n but found " + problems);
			}
		}

		@Override
		public String toString() {
			return name;
		}

	}

	public static WorkflowDefinition workflow(String name) {
		return new WorkflowReader().read(text(ROOT.resolve("workflows").resolve(name + ".yaml")));
	}

	public static Stream<Bad> bad(String folder) {
		try (Stream<Path> files = Files.list(ROOT.resolve(folder))) {
			return files.sorted().map(TestFiles::bad).toList().stream();
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	private static Bad bad(Path file) {
		String text = text(file);
		Matcher expected = EXPECTED.matcher(text.lines().findFirst().orElseThrow());
		if (!expected.matches()) {
			throw new IllegalStateException(file + " does not say what is wrong with it");
		}
		return new Bad(file.getFileName().toString(), text, Integer.parseInt(expected.group(1)), expected.group(2));
	}

	private static String text(Path file) {
		try {
			return Files.readString(file);
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

}
