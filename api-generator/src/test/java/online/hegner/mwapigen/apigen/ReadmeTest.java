package online.hegner.mwapigen.apigen;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;

import com.fizzed.rocker.runtime.StringBuilderOutput;

/**
 * The generated README must carry the four required sections — wiki
 * coverage, bot user + owner-only OAuth setup, usage examples, endpoint
 * restriction note — and stamp the version into the Maven coordinates
 * (Part 2 Task 13).
 */
class ReadmeTest {

	@Test
	void readmeTemplateCoversRequiredSections() throws Exception {
		var readme = online.hegner.mwapigen.apigen.templates.GenReadme
			.template(
				Config.load(Path.of("src/test/resources/config-valid.yaml")),
				"online.hegner.mwapigen.testwiki",
				"1.0.0.20261210")
			.render(StringBuilderOutput.FACTORY).toString();
		assertTrue(readme.contains("OAuthConsumerRegistration"), "bot setup section");
		assertTrue(readme.contains("MediaWikiClient("), "usage example");
		assertTrue(readme.contains("online.hegner.mwapigen:testwiki-api:1.0.0.20261210"),
			"coordinates with version");
		assertTrue(readme.contains("UnsupportedEndpointException"), "endpoint restriction note");
		assertTrue(readme.contains("pathfinderwiki.com"), "wiki coverage");
		// template-level polish: no accidental double blank lines (the leading
		// newline after @args is stripped by ProjectWriter, asserted there)
		assertFalse(readme.contains("\n\n\n"), "no double blank lines");
	}
}
