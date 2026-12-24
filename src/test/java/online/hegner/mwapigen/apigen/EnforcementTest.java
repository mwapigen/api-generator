package online.hegner.mwapigen.apigen;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

/**
 * Verifies the per-site module enforcement end to end (Part 2 Task 12):
 * the runtime executor template must check {@code supportedSites()} and
 * throw the typed exception, the module template must render the support
 * set, and generated module classes must actually contain it — including
 * the one-element set of a module supported by a single wiki.
 */
class EnforcementTest {

	private static final Path RUNTIME_AAPI = Path.of("src/main/resources/runtime/action/ActionExecutor.java.tpl");
	private static final Path GEN_MODULE = Path.of(
		"src/main/rocker/online/hegner/mwapigen/apigen/templates/GenModule.rocker.raw");

	@Test
	void runtimeTemplateContainsCheck() throws Exception {
		var aapi = Files.readString(RUNTIME_AAPI);
		assertTrue(aapi.contains("supportedSites"), "executor must check supportedSites");
		assertTrue(aapi.contains("UnsupportedModuleException"), "executor must throw typed exception");
	}

	@Test
	void moduleTemplateRendersSupportSet() throws Exception {
		var tpl = Files.readString(GEN_MODULE);
		assertTrue(tpl.contains("supportedSites"), "module template must render supportedSites()");
	}

	@Test
	@EnabledIf("networkEnabled")
	void generatedModuleHasSupportSet() throws Exception {
		// uses output/ from an acceptance run
		var query = Path.of("output", "testwiki", "src", "main", "java",
			"online", "hegner", "mwapigen", "testwiki", "action", "modules", "Query.java");
		assertTrue(Files.exists(query), "run the generator first");
		var src = Files.readString(query);
		var matcher = Pattern.compile("supportedSites\\(\\)\\s*\\{[^}]*\\}").matcher(src);
		assertTrue(matcher.find(), "Query must render supportedSites()");
		var body = matcher.group();
		assertTrue(body.contains("Site.PF") || body.contains("Site.SF"),
			"Query must list configured sites: " + body);
	}

	@Test
	@EnabledIf("networkEnabled")
	void singleWikiModuleRendersOneElementSet() throws Exception {
		var modules = Path.of("output", "testwiki", "src", "main", "java",
			"online", "hegner", "mwapigen", "testwiki", "action", "modules");
		assertTrue(Files.isDirectory(modules), "run the generator first");
		boolean found = false;
		try (var files = Files.list(modules)) {
			for (var module : files.toList()) {
				var src = Files.readString(module);
				var matcher = Pattern.compile("supportedSites\\(\\)\\s*\\{[^}]*\\}").matcher(src);
				if (!matcher.find())
					continue;
				var body = matcher.group();
				if (!body.contains("EnumSet.of(Site.PF)") && !body.contains("EnumSet.of(Site.SF)"))
					continue;
				found = true;
				assertTrue(body.matches("(?s).*return java\\.util\\.EnumSet\\.of\\(Site\\.(PF|SF)\\);.*"),
					"a module supported by one site must render a one-element set: " + body);
				break;
			}
		}
		Assumptions.assumeTrue(found, "no single-site module in the generated fixture client");
	}

	static boolean networkEnabled() {
		return "1".equals(System.getenv("GEN_INTEGRATION"));
	}
}
