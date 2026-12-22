package {{PACKAGE}}.action.responses;

import {{PACKAGE}}.common.ApiResponse;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

import {{PACKAGE}}.common.AnyJson;
import {{PACKAGE}}.common.NS;
import {{PACKAGE}}.common.pageref.PageId;
import {{PACKAGE}}.common.pageref.PageRefFull;
import {{PACKAGE}}.common.pageref.PageTitle;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import tools.jackson.databind.JsonNode;

/**
 * Response of <a href="https://www.mediawiki.org/wiki/API:Parsing_wikitext">action=parse</a>.
 * See <a href="https://github.com/wikimedia/mediawiki/blob/master/includes/Api/ApiParse.php">includes/Api/ApiParse.php</a>.
 * Which fields are present depends on the requested {@code prop} values;
 * unmodeled ones remain available through {@link AnyJson#get(String)}.
 */
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ParseResponse extends AnyJson implements ApiResponse {

	@JsonUnwrapped
	private @Nullable PageRefFull page;
	private @Nullable Long revid;

	private @Nullable String text;
	private @Nullable String wikitext;
	private @Nullable String psttext;
	private @Nullable String parsedsummary;

	/** page properties, e.g. {@code wikibase_item} or {@code page_image_free} */
	private @Nullable Map<String, String> properties;
	private @Nullable List<ParseCategory> categories;
	private @Nullable List<ParseLink> links;
	private @Nullable List<ParseLink> templates;
	private @Nullable List<ParseLangLink> langlinks;
	private @Nullable List<ParseIWLink> iwlinks;
	private @Nullable List<String> images;
	private @Nullable List<String> externallinks;
	private @Nullable List<ParseSection> sections;
	private @Nullable List<ParseHeadItem> headitems;

	private @Nullable String displaytitle;
	private @Nullable String subtitle;
	private @Nullable String headhtml;
	private @Nullable JsConfigVars jsconfigvars;
	private @Nullable String encodedjsconfigvars;
	private @Nullable Map<String, String> indicators;
	private @Nullable List<String> modules;
	private @Nullable List<String> modulescripts;
	private @Nullable List<String> modulestyles;
	private @Nullable JsonNode limitreportdata;
	private @Nullable String limitreporthtml;
	private @Nullable JsonNode tocdata;
	private @Nullable Boolean showtoc;
	private @Nullable List<String> parsewarnings;
	private @Nullable List<String> parsewarningshtml;
	private @Nullable String parsetree;
	private @Nullable String categorieshtml;

	private @Nullable Boolean textdeleted;
	private @Nullable Boolean textsuppressed;


	/**
	 * One category entry returned by {@code action=parse}.
	 */
	@Getter
	@Setter
	@ToString
	@EqualsAndHashCode
	public static class ParseCategory {
		private @Nullable String sortkey;
		private PageTitle category;
		private @Nullable Boolean hidden;
		private @Nullable Boolean missing;
		private @Nullable Boolean known;
	}

	/**
	 * One internal or template link returned by {@code action=parse}.
	 */
	@Getter
	@Setter
	@ToString
	@EqualsAndHashCode
	public static class ParseLink {
		private @Nullable NS ns;
		private PageTitle title;
		private @Nullable Boolean exists;
	}

	/**
	 * One language link returned by {@code action=parse}.
	 */
	@Getter
	@Setter
	@ToString
	@EqualsAndHashCode
	public static class ParseLangLink {
		private String lang;
		private String url;
		private String langname;
		private String autonym;
		private PageTitle title;
	}

	/**
	 * One interwiki link returned by {@code action=parse}.
	 */
	@Getter
	@Setter
	@ToString
	@EqualsAndHashCode
	public static class ParseIWLink {
		private String prefix;
		private String url;
		private PageTitle title;
	}

	/**
	 * One section entry returned by {@code action=parse}.
	 */
	@Getter
	@Setter
	@ToString
	@EqualsAndHashCode
	public static class ParseSection {
		private Integer toclevel;
		private Integer level;
		private String line;
		private String number;
		private String index;
		private Integer byteoffset;
		private String anchor;
	}

	/**
	 * One head item entry returned by {@code action=parse}.
	 */
	@Getter
	@Setter
	@ToString
	@EqualsAndHashCode
	public static class ParseHeadItem {
		private String tag;
		private String content;
	}

	/** Common MediaWiki JS config variables; unknown keys remain in AnyJson. */
	@Getter
	@Setter
	@EqualsAndHashCode(callSuper = true)
	@ToString(callSuper = true)
	public static class JsConfigVars extends AnyJson {
		@JsonProperty("wgPageName")
		private @Nullable String wgPageName;
		@JsonProperty("wgTitle")
		private @Nullable String wgTitle;
		@JsonProperty("wgNamespaceNumber")
		private @Nullable Integer wgNamespaceNumber;
		@JsonProperty("wgArticleId")
		private @Nullable Long wgArticleId;
		@JsonProperty("wgCurRevisionId")
		private @Nullable Long wgCurRevisionId;
		@JsonProperty("wgRevisionId")
		private @Nullable Long wgRevisionId;
		@JsonProperty("wgIsArticle")
		private @Nullable Boolean wgIsArticle;
		@JsonProperty("wgIsRedirect")
		private @Nullable Boolean wgIsRedirect;
		@JsonProperty("wgPageContentLanguage")
		private @Nullable String wgPageContentLanguage;
		@JsonProperty("wgPageContentModel")
		private @Nullable String wgPageContentModel;
		@JsonProperty("wgCanonicalNamespace")
		private @Nullable String wgCanonicalNamespace;
		@JsonProperty("wgAction")
		private @Nullable String wgAction;
		@JsonProperty("wgUserName")
		private @Nullable String wgUserName;
		@JsonProperty("wgUserGroups")
		private @Nullable List<String> wgUserGroups;
		@JsonProperty("wgCategories")
		private @Nullable List<String> wgCategories;
		@JsonProperty("wgServer")
		private @Nullable String wgServer;
		@JsonProperty("wgScriptPath")
		private @Nullable String wgScriptPath;
		@JsonProperty("wgSiteName")
		private @Nullable String wgSiteName;
		@JsonProperty("wgDBname")
		private @Nullable String wgDBname;
	}
}
