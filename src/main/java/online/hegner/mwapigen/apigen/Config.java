package online.hegner.mwapigen.apigen;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;

import tools.jackson.dataformat.yaml.YAMLMapper;

/**
 * Generator configuration loaded from a YAML file.
 *
 * <p>Recognized YAML keys: {@code name}, {@code artifactId}, {@code groupId},
 * {@code package}, {@code classPrefix}, {@code repo} and {@code wikis}
 * (a list of {@code \{name, url\}} entries). All keys except {@code name},
 * {@code artifactId} and a non-empty {@code wikis} list are optional and fall
 * back to documented defaults. {@code classPrefix} (default: empty) is
 * prepended to every generated class name, so a prefix namespaces the whole
 * client vocabulary.
 */
public record Config(
	String name,
	String artifactId,
	String groupId,
	String pkg,
	String classPrefix,
	String repo,
	List<WikiEntry> wikis
) {

	/** generator version, injected from the filtered generator.properties resource */
	public static final String GENERATOR_VERSION = readGeneratorVersion();

	private static final String DEFAULT_GROUP_ID = "online.hegner.mwapigen";
	private static final YAMLMapper YAML = YAMLMapper.builder().build();

	/** one wiki in the config */
	public record WikiEntry(String name, String url) {}

	public static class ConfigException extends RuntimeException {
		public ConfigException(String message) {
			super(message);
		}
	}

	public static Config load(Path file) {
		if (!Files.exists(file))
			throw new ConfigException("Config file does not exist: " + file);
		var tree = parse(file);
		List<WikiEntry> wikis = new ArrayList<>();
		var wikiNodes = tree.get("wikis");
		if (wikiNodes != null && wikiNodes.isArray()) {
			for (var node : wikiNodes)
				wikis.add(new WikiEntry(text(node, "name"), text(node, "url")));
		}
		String name = text(tree, "name");
		String artifactId = text(tree, "artifactId");
		validate(name, artifactId, wikis);
		return new Config(
			name,
			artifactId,
			defaultString(text(tree, "groupId"), DEFAULT_GROUP_ID),
			defaultString(text(tree, "package"), DEFAULT_GROUP_ID + "." + name),
			defaultString(text(tree, "classPrefix"), ""),
			defaultString(text(tree, "repo"), name + "-api"),
			List.copyOf(wikis)
		);
	}

	private static tools.jackson.databind.JsonNode parse(Path file) {
		try {
			return YAML.readTree(Files.readString(file));
		} catch (IOException e) {
			throw new ConfigException("Failed to read config " + file + ": " + e.getMessage());
		} catch (RuntimeException e) {
			throw new ConfigException("Failed to parse config " + file + ": " + e.getMessage());
		}
	}

	private static String text(tools.jackson.databind.JsonNode node, String field) {
		var value = node.get(field);
		return value == null ? null : value.stringValue();
	}

	private static String defaultString(String value, String fallback) {
		return value == null ? fallback : value;
	}

	private static void validate(String name, String artifactId, List<WikiEntry> wikis) {
		if (name == null || name.isBlank())
			throw new ConfigException("config is missing 'name'");
		if (artifactId == null || artifactId.isBlank())
			throw new ConfigException("config is missing 'artifactId'");
		if (wikis == null || wikis.isEmpty())
			throw new ConfigException("config needs at least one wiki under 'wikis'");
		Set<String> names = new HashSet<>();
		for (var wiki : wikis) {
			if (wiki.name() == null || wiki.url() == null)
				throw new ConfigException("every wiki needs 'name' and 'url'");
			if (!wiki.url().startsWith("https://") && !wiki.url().startsWith("http://"))
				throw new ConfigException("wiki url must start with https:// : " + wiki.url());
			if (!names.add(wiki.name()))
				throw new ConfigException("duplicate wiki name: " + wiki.name());
		}
	}

	/** client version = generatorVersion + "." + yyyyMMdd */
	public String version(String datePart) {
		return GENERATOR_VERSION + "." + datePart;
	}

	private static String readGeneratorVersion() {
		var props = new Properties();
		try (var in = Config.class.getResourceAsStream("/generator.properties")) {
			if (in == null)
				return "0.0.0";
			props.load(in);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return props.getProperty("generator.version", "0.0.0");
	}
}
