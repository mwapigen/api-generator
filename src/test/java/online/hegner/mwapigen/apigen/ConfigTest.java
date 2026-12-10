package online.hegner.mwapigen.apigen;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class ConfigTest {

	@Test
	void loadsValidConfig() {
		var c = Config.load(Path.of("src/test/resources/config-valid.yaml"));
		assertEquals("testwiki", c.name());
		assertEquals("testwiki-api", c.artifactId());
		assertEquals("online.hegner.mwapigen", c.groupId());
		assertEquals("online.hegner.mwapigen.testwiki", c.pkg());
		assertEquals("AAPI", c.classPrefix());
		assertEquals("testwiki-api", c.repo());
		assertEquals(2, c.wikis().size());
		assertEquals("PF", c.wikis().get(0).name());
		assertEquals("https://pathfinderwiki.com/w/api.php", c.wikis().get(0).url());
	}

	@Test
	void rejectsMissingArtifactId() {
		var ex = assertThrows(Config.ConfigException.class,
			() -> Config.load(Path.of("src/test/resources/config-invalid.yaml")));
		assertTrue(ex.getMessage().contains("artifactId"));
	}

	@Test
	void rejectsUnknownFile() {
		assertThrows(Config.ConfigException.class,
			() -> Config.load(Path.of("src/test/resources/does-not-exist.yaml")));
	}
}
