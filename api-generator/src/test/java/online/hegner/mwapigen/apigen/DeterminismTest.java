package online.hegner.mwapigen.apigen;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.junit.jupiter.api.io.TempDir;

/**
 * Two generator runs with the same config and the same {@code --date} must
 * produce byte-identical project trees (Part 2 Task 11). This is the
 * invariant the daily-regeneration pipeline relies on for its two-pass
 * change detection.
 *
 * <p>Network test: enabled only when {@code GEN_INTEGRATION=1} is set. The
 * shaded jar must exist first ({@code mvn -B package -DskipTests}); the test
 * skips with a visible assumption otherwise. Both runs share the repository
 * dev cache ({@code .cache/api}), which guarantees identical input JSON even
 * when the live API changes between the two runs.
 */
class DeterminismTest {

	@Test
	@EnabledIf("networkEnabled")
	void twoRunsAreByteIdentical(@TempDir Path a, @TempDir Path b) throws Exception {
		var jar = Path.of(System.getProperty("generator.jar", "target/api-generator-1.0.0.jar"));
		Assumptions.assumeTrue(Files.exists(jar), "shaded jar missing - run mvn -B package first");
		var cfg = Path.of("..", "configs", "ttrpghistory.yaml");
		Assumptions.assumeTrue(Files.exists(cfg),
			"config not found - run from the api-generator module (or reactor root with -pl api-generator)");

		runGenerator(jar, cfg, a);
		runGenerator(jar, cfg, b);

		try (var sa = Files.walk(a); var sb = Files.walk(b)) {
			var la = sa.map(p -> a.relativize(p)).sorted().toList();
			var lb = sb.map(p -> b.relativize(p)).sorted().toList();
			assertEquals(la, lb, "file lists differ");
			for (var rel : la) {
				if (!Files.isRegularFile(a.resolve(rel)))
					continue;
				var content = Files.readString(a.resolve(rel));
				assertEquals(content, Files.readString(b.resolve(rel)), "content differs: " + rel);
				// no absolute paths, no random UUIDs may leak into the output
				assertFalse(content.contains(a.toAbsolutePath().toString()),
					"absolute output path leaked into " + rel);
				assertFalse(UUID_LIKE.matcher(content).find(), "UUID-like literal in " + rel);
			}
		}
	}

	private static final Pattern UUID_LIKE = Pattern
		.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

	static boolean networkEnabled() {
		return "1".equals(System.getenv("GEN_INTEGRATION"));
	}

	private void runGenerator(Path jar, Path cfg, Path out) throws Exception {
		int code = new ProcessBuilder("java",
				// google-java-format reaches into javac internals (see T9 note)
				"--add-exports", "jdk.compiler/com.sun.tools.javac.api=ALL-UNNAMED",
				"--add-exports", "jdk.compiler/com.sun.tools.javac.file=ALL-UNNAMED",
				"--add-exports", "jdk.compiler/com.sun.tools.javac.parser=ALL-UNNAMED",
				"--add-exports", "jdk.compiler/com.sun.tools.javac.tree=ALL-UNNAMED",
				"--add-exports", "jdk.compiler/com.sun.tools.javac.util=ALL-UNNAMED",
				"--add-opens", "jdk.compiler/com.sun.tools.javac.code=ALL-UNNAMED",
				"--add-opens", "jdk.compiler/com.sun.tools.javac.comp=ALL-UNNAMED",
				"-jar", jar.toString(),
				"--config", cfg.toString(),
				"--out", out.toString(),
				"--date", "20260101",
				"--cache-dir", Path.of("..", ".cache", "api").toString(),
				"--skip-compile-check")
			.inheritIO().start().waitFor();
		assertEquals(0, code, "generator run failed");
	}
}
