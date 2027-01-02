package online.hegner.mwapigen.apigen;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fizzed.rocker.runtime.StringBuilderOutput;

import online.hegner.mwapigen.apigen.fetch.DTOs;
import online.hegner.mwapigen.apigen.model.APIInfo;

/**
 * The generated README must carry the four required sections — wiki
 * coverage, bot user + owner-only OAuth setup, usage examples, module
 * restriction note — and stamp the version into the Maven coordinates
 * (Part 2 Task 13).
 */
class ReadmeTest {

	@Test
	void readmeTemplateCoversRequiredSections() throws Exception {
		var cfg = Config.load(Path.of("src/test/resources/config-valid.yaml"));
		var siteinfo = siteinfo();
		var info = APIInfo.create(cfg.wikis(), List.of(siteinfo, siteinfo));
		var readme = online.hegner.mwapigen.apigen.templates.GenReadme
			.template(
				cfg,
				"online.hegner.mwapigen.testwiki",
				"1.0.0.20261210",
				info)
			.render(StringBuilderOutput.FACTORY).toString();
		assertTrue(readme.contains("OAuthConsumerRegistration"), "bot setup section");
		assertTrue(readme.contains("MediaWikiClient("), "usage example");
		assertTrue(readme.contains("online.hegner.mwapigen:testwiki-api:1.0.0.20261210"),
			"coordinates with version");
		assertTrue(readme.contains("UnsupportedModuleException"), "module restriction note");
		assertTrue(readme.contains("pathfinderwiki.com"), "wiki coverage");
		assertTrue(readme.contains("| MediaWiki version |"), "MediaWiki version column");
		assertTrue(readme.contains("1.43.13"), "MediaWiki version value");
		assertTrue(readme.contains("## Extensions"), "extensions section");
		assertTrue(readme.contains("SemanticMediaWiki"));
		assertTrue(readme.contains("7.4.1"));
		assertTrue(readme.contains("unknown"), "extensions without version are shown");
		// template-level polish: no accidental double blank lines (the leading
		// newline after @args is stripped by ProjectWriter, asserted there)
		assertFalse(readme.contains("\n\n\n"), "no double blank lines");
	}

	private DTOs.GenAPIResult siteinfo() {
		var res = new DTOs.GenAPIResult();
		var q = new DTOs.GenAPIQuery();
		q.setNamespaces(new LinkedHashMap<>());
		q.setInterwikimap(List.of());
		q.setUsergroups(new ArrayList<>());
		var general = new DTOs.GenAPIQuery.GenAPIGeneral();
		general.setGenerator("MediaWiki 1.43.13");
		q.setGeneral(general);
		var smw = new DTOs.GenAPIQuery.GenAPIExtension();
		smw.setName("SemanticMediaWiki");
		smw.setVersion("7.4.1");
		var noversion = new DTOs.GenAPIQuery.GenAPIExtension();
		noversion.setName("NoVersionExtension");
		q.setExtensions(List.of(smw, noversion));
		res.setQuery(q);
		return res;
	}
}
