package online.hegner.mwapigen.apigen;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

/**
 * Verifies the per-wiki endpoint enforcement end to end (Part 2 Task 12):
 * the runtime executor template must check {@code supportedSites()} and
 * throw the typed exception, the module template must render the support
 * set, and generated module classes must actually contain it — including
 * the one-element set of a module supported by a single wiki.
 */
class EnforcementTest {

	private static final Path RUNTIME_AAPI = Path.of("src/main/resources/runtime/ApiExecutor.java.tpl");
	private static final Path GEN_MODULE = Path.of(
		"src/main/rocker/online/hegner/mwapigen/apigen/templates/GenModule.rocker.raw");

	@Test
	void runtimeTemplateContainsCheck() throws Exception {
		var aapi = Files.readString(RUNTIME_AAPI);
		assertTrue(aapi.contains("supportedSites"), "executor must check supportedSites");
		assertTrue(aapi.contains("UnsupportedEndpointException"), "executor must throw typed exception");
	}

	@Test
	void moduleTemplateRendersSupportSet() throws Exception {
		var tpl = Files.readString(GEN_MODULE);
		assertTrue(tpl.contains("supportedSites"), "module template must render supportedSites()");
	}

	@Test
	@EnabledIf("networkEnabled")
	void generatedModuleHasSupportSet() throws Exception {
		// uses output/ from an acceptance run (Part 1 Task 10)
		var query = Path.of("..", "output", "ttrpghistory", "src", "main", "java",
			"online", "hegner", "mwapigen", "ttrpghistory", "endpoints", "AAPIQuery.java");
		assertTrue(Files.exists(query), "run the generator first (Part 1 Task 10)");
		var src = Files.readString(query);
		var matcher = Pattern.compile("supportedSites\\(\\)\\s*\\{[^}]*\\}").matcher(src);
		assertTrue(matcher.find(), "AAPIQuery must render supportedSites()");
		var body = matcher.group();
		assertTrue(body.contains("Site.PF") || body.contains("Site.SF"),
			"AAPIQuery must list configured sites: " + body);
	}

	@Test
	@EnabledIf("networkEnabled")
	void singleWikiModuleRendersOneElementSet() throws Exception {
		// AAPIPagetriageaction exists only on EN in the wikipedia config
		var module = Path.of("..", "output", "wikipedia", "src", "main", "java",
			"online", "hegner", "mwapigen", "wikipedia", "endpoints", "AAPIPagetriageaction.java");
		assertTrue(Files.exists(module), "run the wikipedia generator first (Part 1 Task 10)");
		var src = Files.readString(module);
		var matcher = Pattern.compile("supportedSites\\(\\)\\s*\\{[^}]*\\}").matcher(src);
		assertTrue(matcher.find(), "module must render supportedSites()");
		assertEquals("return java.util.Set.of(Site.EN);",
			matcher.group().lines().map(String::trim).filter(l -> l.startsWith("return")).findFirst().orElseThrow(),
			"a module supported by one site must render a one-element set");
	}

	static boolean networkEnabled() {
		return "1".equals(System.getenv("GEN_INTEGRATION"));
	}
}
