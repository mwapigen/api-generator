package online.hegner.mwapigen.apigen;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.io.IOException;
import java.io.UncheckedIOException;

import org.apache.commons.lang3.StringUtils;

import online.hegner.mwapigen.apigen.fetch.DTOs;
import online.hegner.mwapigen.apigen.fetch.Fetcher;
import online.hegner.mwapigen.apigen.model.APIInfo;
import online.hegner.mwapigen.apigen.model.APIModule;
import online.hegner.mwapigen.apigen.model.APIParam;
import online.hegner.mwapigen.apigen.model.WikiName;
import online.hegner.mwapigen.apigen.rest.RestApiModel;
import online.hegner.mwapigen.apigen.rest.RestModelBuilder;

import tools.jackson.databind.node.JsonNodeFactory;

import lombok.extern.slf4j.Slf4j;

/**
 * Orchestrates the multi-wiki paraminfo walk: fetches siteinfo for every
 * configured wiki, walks the module graph from {@code main} across all wikis
 * in batches of up to {@link #PARAMINFO_BATCH_SIZE} modules per request (each
 * module is merged from the per-wiki definitions), applies the special cases
 * ported from bots-parent {@code handleSpecialCases}
 * (pageprops enum from {@code list=pagepropnames}, user-group unification)
 * and links submodule references in a second pass.
 *
 * <p>Ported from bots-parent {@code Generator}. Differences:
 * <ul>
 * <li>the walk covers all configured wikis instead of two hardcoded ones;</li>
 * <li>module fetching goes through {@link JsonSource} so tests can serve
 * fixtures; the production source is {@code new Generator(Fetcher::getJson)};</li>
 * <li>siteinfo is fetched lazily and cached per config (once per run);</li>
 * <li>a submodule-degradation guard drops submodule parameters whose merged
 * type degraded from ENUM to STRING (one wiki reports the parameter as a
 * plain string while another reports it as a submodule enum); such a
 * parameter has no enum values to link and would render broken code.</li>
 * </ul>
 */
@Slf4j
public class Generator {

	/** maximum number of modules paraminfo is asked for in one request */
	public static final int PARAMINFO_BATCH_SIZE = 50;

	/** abstraction over {@link Fetcher#getJson} so tests can serve fixtures */
	public interface JsonSource {
		String getJson(String url);
	}

	private final JsonSource src;
	/** siteinfo cache, one entry per config (fetched lazily, once per run) */
	private final Map<Config, APIInfo> siteinfoCache = new LinkedHashMap<>();

	public Generator(JsonSource src) {
		this.src = src;
	}

	public <T> T parseJson(String url, Class<T> type) {
		return Fetcher.parseJson(src.getJson(url), type);
	}

	/**
	 * Fetch siteinfo from all wikis and merge it. The result is cached per
	 * config, so repeated calls (e.g. once per module build) only hit the
	 * network once per wiki per run.
	 */
	public APIInfo fetchSiteinfo(Config cfg) {
		return siteinfoCache.computeIfAbsent(cfg, this::doFetchSiteinfo);
	}

	private APIInfo doFetchSiteinfo(Config cfg) {
		List<DTOs.GenAPIResult> results = new ArrayList<>();
		for (var w : cfg.wikis()) {
			String url = w.actionURL()
				+ "?action=query&meta=siteinfo&siprop=general%7Cextensions%7Cnamespaces%7Cinterwikimap%7Cusergroups"
				+ "&format=json&formatversion=2&utf8=1";
			log.info("Fetching siteinfo from {}", w.name());
			results.add(parseJson(url, DTOs.GenAPIResult.class));
		}
		return APIInfo.create(cfg.wikis(), results);
	}

	/**
	 * Walk paraminfo from {@code main} across all wikis and build the merged
	 * module graph, keyed by module path (e.g. {@code query+info}).
	 *
	 * <p>The walk starts at {@code main}; its submodule parameters pull in the
	 * next level of modules, and so on. Requests are grouped into batches of
	 * up to {@link #PARAMINFO_BATCH_SIZE} module paths per wiki. After every
	 * reachable module has been fetched, submodule references are linked in a
	 * second pass.
	 */
	public Map<String, APIModule> fetchModules(Config cfg) {
		var modules = new LinkedHashMap<String, APIModule>();
		var attempted = new HashSet<String>();
		var pending = new ArrayList<String>();
		pending.add("main");

		while (!pending.isEmpty()) {
			var batch = new ArrayList<String>();
			for (var path : pending)
				if (attempted.add(path))
					batch.add(path);
			pending = new ArrayList<>();
			for (int i = 0; i < batch.size(); i += PARAMINFO_BATCH_SIZE) {
				var chunk = batch.subList(i,
					Math.min(i + PARAMINFO_BATCH_SIZE, batch.size()));
				fetchModuleBatch(cfg, chunk, modules, pending);
			}
		}

		// second pass: link submodule references now that every reachable
		// module exists (or has been determined to be missing/deprecated)
		APIModule.Resolver resolver = modules::get;
		for (var module : modules.values())
			module.resolveSubmodules(resolver);

		// referencedBy is rendered into module constructors; sort it so the
		// output does not depend on module discovery (paraminfo JSON) order
		for (var m : modules.values())
			m.getReferencedBy().sort(java.util.Comparator
				.comparing((APIParam p) -> p.getModule().getJavaName())
				.thenComparing(APIParam::getRawName));
		injectDescriptions(cfg, modules);
		return modules;
	}

	/**
	 * Fetch one batch of module paths from every wiki in one paraminfo request
	 * per wiki, create the merged modules that exist, and queue the submodule
	 * targets they reference.
	 */
	private void fetchModuleBatch(Config cfg, List<String> paths,
			Map<String, APIModule> modules, List<String> pending) {
		var perPath = new LinkedHashMap<String, Map<Config.WikiEntry, DTOs.GenAPIModule>>();
		for (var path : paths)
			perPath.put(path, new LinkedHashMap<>());

		String encodedModules = URLEncoder.encode(
			String.join("|", paths), StandardCharsets.UTF_8);
		for (var w : cfg.wikis()) {
			String url = w.actionURL()
				+ "?action=paraminfo&format=json&modules="
				+ encodedModules
				+ "&formatversion=2&utf8=1";
			log.debug("Fetching paraminfo for {} module(s) from {}", paths.size(), w.name());
			var info = parseJson(url, DTOs.GenAPIResult.class).getParaminfo();
			if (info == null || info.getModules() == null)
				continue;
			for (var m : info.getModules()) {
				var path = m.getPath();
				if (path == null || !perPath.containsKey(path))
					continue;
				// deprecated/internal modules are filtered per wiki: the module
				// is simply not supported on that wiki
				if (m.isDeprecated() || m.isInternal())
					continue;
				// drop deprecated parameters from this wiki's copy so the
				// per-wiki support sets stay accurate
				if (m.getParameters() != null)
					m.getParameters().removeIf(DTOs.GenAPIParameter::isDeprecated);
				perPath.get(path).put(w, m);
			}
		}

		for (var e : perPath.entrySet()) {
			var path = e.getKey();
			var perWiki = e.getValue();
			if (perWiki.isEmpty())
				continue;
			applySpecialCases(cfg, path, perWiki);
			var mod = APIModule.create(perWiki, fetchSiteinfo(cfg));
			dropDegradedSubmoduleParameters(mod);
			modules.put(path, mod);
			for (var param : mod.getParameters()) {
				if (param.getSubmodules() == null)
					continue;
				for (var target : param.getSubmodules().values())
					if (target != null)
						pending.add(target);
			}
		}
	}

	/**
	 * Current MediaWiki paraminfo no longer returns module/parameter
	 * descriptions - the texts live in the wiki's i18n messages
	 * ({@code apihelp-<module>-summary},
	 * {@code apihelp-<module>-param-<name>}) and are fetched here via
	 * {@code meta=allmessages}, batched at the API's limit of 50 keys per
	 * request. Message keys use the unprefixed parameter name.
	 *
	 * <p>Each module's messages are fetched from the first configured wiki
	 * that supports it (each parameter from the first wiki supporting the
	 * parameter): the model merge takes the first non-null description in
	 * config order anyway, so later wikis cannot change the outcome.
	 */
	private void injectDescriptions(Config cfg, Map<String, APIModule> modules) {
		// message keys grouped by the wiki they are fetched from, in
		// deterministic (sorted path) order
		var keysByWiki = new LinkedHashMap<Config.WikiEntry, LinkedHashSet<String>>();
		for (var e : new TreeMap<>(modules).entrySet()) {
			var m = e.getValue();
			var wiki = firstSupportingWiki(cfg, m.getSupportedWikis());
			if (wiki != null)
				addKey(keysByWiki, wiki, "apihelp-" + e.getKey() + "-summary");
			for (var p : m.getParameters()) {
				var pWiki = firstSupportingWiki(cfg, p.getSupportedWikis());
				if (pWiki != null)
					addKey(keysByWiki, pWiki, "apihelp-" + e.getKey() + "-param-" + p.getRawName());
			}
			// the synthetic page parameter (title/page/titles) has a message too
			if (m.getPageSetter() != null && wiki != null)
				addKey(keysByWiki, wiki,
					"apihelp-" + e.getKey() + "-param-" + m.getPageSetter().pageField());
		}
		// fetch: 50 keys per request (the API's limit for normal users)
		var messagesByWiki = new LinkedHashMap<Config.WikiEntry, Map<String, String>>();
		for (var e : keysByWiki.entrySet()) {
			var contents = new LinkedHashMap<String, String>();
			var keys = new ArrayList<>(e.getValue());
			for (int i = 0; i < keys.size(); i += 50) {
				var batch = keys.subList(i, Math.min(i + 50, keys.size()));
				String url = e.getKey().actionURL()
					+ "?action=query&meta=allmessages&format=json&formatversion=2&utf8=1&ammessages="
					+ URLEncoder.encode(String.join("|", batch), StandardCharsets.UTF_8);
				var msgs = parseJson(url, DTOs.GenAPIResult.class)
					.getQuery().getAllmessages();
				if (msgs == null)
					continue;
				for (var msg : msgs)
					if (!Boolean.TRUE.equals(msg.getMissing()) && msg.getContent() != null)
						contents.put(msg.getName(), msg.getContent());
			}
			messagesByWiki.put(e.getKey(), contents);
		}
		// inject: first non-null wins, mirroring the model merge. $1 in the
		// apihelp messages is the parameter-prefix placeholder the help
		// system substitutes; do the same so e.g. "$1pageid" reads "pageid"
		for (var e : new TreeMap<>(modules).entrySet()) {
			var m = e.getValue();
			var msgs = messagesByWiki.get(firstSupportingWiki(cfg, m.getSupportedWikis()));
			if (msgs != null) {
				m.setDescription(javadocSafe(substitutePrefix(
					msgs.get("apihelp-" + e.getKey() + "-summary"), m.getPrefix())));
				if (m.getPageSetter() != null)
					m.setPageSetterDescription(flat(javadocSafe(substitutePrefix(
						msgs.get("apihelp-" + e.getKey() + "-param-" + m.getPageSetter().pageField()),
						m.getPrefix()))));
			}
			for (var p : m.getParameters()) {
				var pMsgs = messagesByWiki.get(firstSupportingWiki(cfg, p.getSupportedWikis()));
				if (pMsgs != null)
					p.setDescription(javadocSafe(substitutePrefix(
						pMsgs.get("apihelp-" + e.getKey() + "-param-" + p.getRawName()), m.getPrefix())));
				p.extractEnumValueDescriptions();
			}
		}
	}

	/** replaces the apihelp $1 parameter-prefix placeholder */
	private static String substitutePrefix(String text, String prefix) {
		return text == null ? null : text.replace("$1", prefix == null ? "" : prefix);
	}

	private static void addKey(Map<Config.WikiEntry, LinkedHashSet<String>> keysByWiki,
			Config.WikiEntry wiki, String key) {
		keysByWiki.computeIfAbsent(wiki, k -> new LinkedHashSet<>()).add(key);
	}

	/** the first configured wiki in the given support set, or null */
	private static Config.WikiEntry firstSupportingWiki(Config cfg, Set<WikiName> supported) {
		for (var wiki : cfg.wikis())
			if (supported.contains(new WikiName(wiki.name())))
				return wiki;
		return null;
	}

	/** trims and neutralizes a star-slash sequence that would end the javadoc early */
	private static String javadocSafe(String text) {
		if (text == null)
			return null;
		return StringUtils.trimToNull(text.replace("*/", "* /"));
	}

	/** collapses to a single line, for use inside an @param tag */
	private static String flat(String text) {
		return text == null ? null : text.replaceAll("\\s*\\n\\s*", " ");
	}

	/**
	 * Build the complete model for the given config. Writing the generated
	 * project to {@code outDir} is wired in a later task (ProjectWriter);
	 * this currently fetches siteinfo and the module graph.
	 */
	public void generate(Config cfg, Path outDir, String datePart) {
		fetchSiteinfo(cfg);
		var modules = fetchModules(cfg);
		log.info("Built {} modules across {} wikis (version {}, target {})",
			modules.size(), cfg.wikis().size(), cfg.version(datePart), outDir);
	}

	/**
	 * Special cases ported from bots-parent {@code handleSpecialCases},
	 * adapted to the multi-wiki merge: they mutate the per-wiki DTOs before
	 * {@link APIModule#create} so the model picks the changes up per wiki.
	 */
	private void applySpecialCases(Config cfg, String path,
			Map<Config.WikiEntry, DTOs.GenAPIModule> perWiki) {
		if ("query+pageprops".equals(path))
			pagePropsEnum(perWiki);
		unifyUserGroups(cfg, perWiki);
	}

	/**
	 * The {@code prop} parameter of {@code query+pageprops} is reported as a
	 * plain string by paraminfo; the actual allowed values are the wiki's
	 * page property names, fetched via {@code list=pagepropnames}. Each
	 * wiki's parameter gets the values that wiki reports, so the model merge
	 * unions them and tracks per-value wiki support.
	 */
	private void pagePropsEnum(Map<Config.WikiEntry, DTOs.GenAPIModule> perWiki) {
		for (var e : perWiki.entrySet()) {
			var prop = parameter(e.getValue(), "prop");
			if (prop == null)
				continue;
			var values = fetchPagePropNames(e.getKey());
			if (values.isEmpty())
				continue;
			var array = JsonNodeFactory.instance.arrayNode();
			values.forEach(v -> array.add(JsonNodeFactory.instance.stringNode(v)));
			prop.setType(array);
		}
	}

	private List<String> fetchPagePropNames(Config.WikiEntry wiki) {
		String url = wiki.actionURL()
			+ "?action=query&list=pagepropnames&ppnlimit=max"
			+ "&format=json&formatversion=2&utf8=1";
		var names = new ArrayList<String>();
		var root = Fetcher.JSON.readTree(src.getJson(url));
		for (var entry : root.path("query").path("pagepropnames"))
			names.add(entry.path("propname").stringValue());
		return names;
	}

	/**
	 * Any parameter whose enum values are all global user group names is
	 * switched to the {@code user-group} type (java type {@code UserGroup})
	 * with its enum values cleared, per wiki before the merge.
	 */
	private void unifyUserGroups(Config cfg, Map<Config.WikiEntry, DTOs.GenAPIModule> perWiki) {
		var groupNames = fetchSiteinfo(cfg).getUsergroups().stream()
			.map(APIInfo.APIUserGroup::getWikiName)
			.collect(Collectors.toCollection(LinkedHashSet::new));
		for (var module : perWiki.values()) {
			if (module.getParameters() == null)
				continue;
			for (var param : module.getParameters()) {
				var values = param.getEnumValues();
				if (values == null || values.isEmpty() || !groupNames.containsAll(values))
					continue;
				param.setType(JsonNodeFactory.instance.stringNode(
					DTOs.GenAPIParameter.GenAPIParameterType.GROUP.getJsonValue()));
				param.setEnumValues(null);
			}
		}
	}

	/**
	 * Submodule-degradation guard: a submodule parameter whose merged type is
	 * not ENUM (e.g. ENUM on one wiki, plain string on another, which the
	 * merge degrades to STRING) has no enum values to link to submodules and
	 * would render broken code, so it is dropped with a warning.
	 */
	private void dropDegradedSubmoduleParameters(APIModule module) {
		for (var param : List.copyOf(module.getParameters())) {
			if (!param.isSubmodule())
				continue;
			if (param.getEnumValues() != null && !param.getEnumValues().isEmpty())
				continue;
			log.warn("Dropping degraded submodule parameter {}.{}: merged type is {} "
				+ "but submodules remain", module.getPath(), param.getRawName(), param.getType());
			module.dropParameter(param);
		}
	}

	private static DTOs.GenAPIParameter parameter(DTOs.GenAPIModule module, String name) {
		if (module.getParameters() == null)
			return null;
		return module.getParameters().stream()
			.filter(p -> name.equals(p.getName()))
			.findFirst().orElse(null);
	}

	/** Build the REST API model from the configured discovery document, if any. */
	public RestApiModel fetchRest(Config cfg) {
		return new RestModelBuilder(cfg, src).build();
	}

	/** production source delegating to {@link Fetcher} */
	public static Generator production() {
		return new Generator(Fetcher::getJson);
	}

	/** production source with an on-disk request cache (used during development). */
	public static Generator productionCached(Path cacheDir) {
		return new Generator(caching(cacheDir, Fetcher::getJson));
	}

	/**
	 * Wraps a source with a simple file cache: each URL maps to a file named by
	 * its SHA-256 hex digest. Only used when explicitly enabled by the caller.
	 */
	public static JsonSource caching(Path cacheDir, JsonSource delegate) {
		return url -> {
			try {
				Files.createDirectories(cacheDir);
				String hash = HexFormat.of().formatHex(
					MessageDigest.getInstance("SHA-256").digest(url.getBytes(StandardCharsets.UTF_8)));
				Path file = cacheDir.resolve(hash + ".json");
				if (Files.exists(file) && Files.size(file) > 0) {
					log.debug("Cache hit {}", url);
					return Files.readString(file, StandardCharsets.UTF_8);
				}
				log.info("Fetching (cache miss) {}", url);
				String body = delegate.getJson(url);
				Path tmp = cacheDir.resolve(hash + ".tmp");
				Files.writeString(tmp, body, StandardCharsets.UTF_8);
				Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
				return body;
			} catch (IOException e) {
				throw new UncheckedIOException("Cache I/O for " + url, e);
			} catch (NoSuchAlgorithmException e) {
				throw new RuntimeException(e);
			}
		};
	}
}
