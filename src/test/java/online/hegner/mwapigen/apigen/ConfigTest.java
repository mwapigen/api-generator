package online.hegner.mwapigen.apigen;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ConfigTest {

	@Test
	void loadsValidConfig() {
		var c = Config.load(Path.of("src/test/resources/config-valid.yaml"));
		assertEquals("testwiki", c.name());
		assertEquals("testwiki-api", c.artifactId());
		assertEquals("online.hegner.mwapigen", c.groupId());
		assertEquals("online.hegner.mwapigen.testwiki", c.pkg());
		assertEquals("testwiki-api", c.repo());
		assertEquals(2, c.wikis().size());
		assertEquals("PF", c.wikis().get(0).name());
		assertEquals("https://pathfinderwiki.com", c.wikis().get(0).url());
		assertEquals("https://pathfinderwiki.com", c.wikis().get(0).baseURL());
		assertEquals("https://pathfinderwiki.com/w/api.php", c.wikis().get(0).actionURL());
		assertEquals("https://pathfinderwiki.com/w/rest.php", c.wikis().get(0).restURL());
	}

	@Test
	void rejectsMissingArtifactId() {
		var ex = assertThrows(Config.ConfigException.class,
			() -> Config.load(Path.of("src/test/resources/config-invalid.yaml")));
		assertTrue(ex.getMessage().contains("artifactId"));
	}

	@Test
	void loadsRestConfigAndDerivesRestUrl() {
		var c = Config.load(Path.of("src/test/resources/config-rest-valid.yaml"));
		assertNotNull(c.rest());
		assertTrue(c.rest().enabled());
		assertEquals(List.of("default", "preferred"), c.rest().groups());
		assertEquals("https://pathfinderwiki.com/w/rest.php", c.wikis().get(0).restURL());
		var w = c.wikis().get(0);
		assertEquals("https://pathfinderwiki.com/w/api.php", w.actionURL());
	}

	@Test
	void wikiEntrySupportsCustomPathsAndDefaults() {
		var defaults = new Config.WikiEntry("EN", "https://example.test/");
		assertEquals("https://example.test", defaults.baseURL());
		assertEquals("https://example.test/w/api.php", defaults.actionURL());
		assertEquals("https://example.test/w/rest.php", defaults.restURL());
		assertEquals("https://example.test/w/rest.php/specs/v0/discovery", defaults.restDiscoveryURL());
		var custom = new Config.WikiEntry("EN", "https://example.test/", "custom/api.php", "custom/rest.php");
		assertEquals("https://example.test/custom/api.php", custom.actionURL());
		assertEquals("https://example.test/custom/rest.php", custom.restURL());
		assertEquals("https://example.test/custom/rest.php/specs/v0/discovery", custom.restDiscoveryURL());
	}

	@Test
	void loadsCustomWikiPathsFromYaml(@TempDir Path tmp) throws Exception {
		var file = tmp.resolve("config.yaml");
		Files.writeString(file, """
			name: testwiki
			artifactId: testwiki-api
			wikis:
			  - name: EN
			    url: https://example.test/
			    actionPath: custom/api.php
			    restDiscoveryPath: /custom/rest.php
			""");
		var c = Config.load(file);
		var w = c.wikis().get(0);
		assertEquals("https://example.test/custom/api.php", w.actionURL());
		assertEquals("https://example.test/custom/rest.php", w.restURL());
		assertEquals("https://example.test/custom/rest.php/specs/v0/discovery", w.restDiscoveryURL());
	}

	@Test
	void rejectsLegacyRestDiscovery(@TempDir Path tmp) throws Exception {
		var file = tmp.resolve("config.yaml");
		Files.writeString(file, """
			name: testwiki
			artifactId: testwiki-api
			wikis:
			  - name: EN
			    url: https://example.test
			rest:
			  discovery: https://example.test/w/rest.php/specs/v0/discovery
			  groups: [default]
			""");
		var ex = assertThrows(Config.ConfigException.class, () -> Config.load(file));
		assertTrue(ex.getMessage().contains("rest.discovery"));
	}

	@Test
	void rejectsUnknownFile() {
		assertThrows(Config.ConfigException.class,
			() -> Config.load(Path.of("src/test/resources/does-not-exist.yaml")));
	}
}
