package {{PACKAGE}}.action.responses;

import {{PACKAGE}}.common.{{PREFIX}}ApiResponse;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

import {{PACKAGE}}.common.{{PREFIX}}AnyJson;
import {{PACKAGE}}.common.{{PREFIX}}ContainsPageRef;
import {{PACKAGE}}.common.{{PREFIX}}NS;
import {{PACKAGE}}.common.{{PREFIX}}PageRef;
import {{PACKAGE}}.common.{{PREFIX}}PageTitle;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import tools.jackson.databind.JsonNode;

/**
 * Response of <a href="https://www.mediawiki.org/wiki/API:Parsing_wikitext">action=parse</a>.
 * See <a href="https://github.com/wikimedia/mediawiki/blob/master/includes/Api/ApiParse.php">includes/Api/ApiParse.php</a>.
 * Which fields are present depends on the requested {@code prop} values;
 * unmodeled ones remain available through {@link {{PREFIX}}AnyJson#get(String)}.
 */
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class {{PREFIX}}ParseResponse extends {{PREFIX}}AnyJson implements {{PREFIX}}ApiResponse, {{PREFIX}}ContainsPageRef {

	@JsonUnwrapped
	private @Nullable {{PREFIX}}PageRef page;
	private @Nullable Long revid;

	private @Nullable String text;
	private @Nullable String wikitext;
	private @Nullable String psttext;
	private @Nullable String parsedsummary;

	/** page properties, e.g. {@code wikibase_item} or {@code page_image_free} */
	private @Nullable Map<String, String> properties;
	private @Nullable List<{{PREFIX}}ParseCategory> categories;
	private @Nullable List<{{PREFIX}}ParseLink> links;
	private @Nullable List<{{PREFIX}}ParseLink> templates;
	private @Nullable List<{{PREFIX}}ParseLangLink> langlinks;
	private @Nullable List<{{PREFIX}}ParseIWLink> iwlinks;
	private @Nullable List<String> images;
	private @Nullable List<String> externallinks;
	private @Nullable List<{{PREFIX}}ParseSection> sections;
	private @Nullable List<{{PREFIX}}ParseHeadItem> headitems;

	private @Nullable String displaytitle;
	private @Nullable String subtitle;
	private @Nullable String headhtml;
	private @Nullable Map<String, JsonNode> jsconfigvars;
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

	@Override
	public @Nullable {{PREFIX}}PageRef toPageRef() {
		return page;
	}

	@Getter
	@Setter
	@ToString
	@EqualsAndHashCode
	public static class {{PREFIX}}ParseCategory {
		private @Nullable String sortkey;
		private @Nullable String category;
		private @Nullable Boolean hidden;
		private @Nullable Boolean missing;
		private @Nullable Boolean known;
	}

	@Getter
	@Setter
	@ToString
	@EqualsAndHashCode
	public static class {{PREFIX}}ParseLink {
		private @Nullable {{PREFIX}}NS ns;
		private @Nullable {{PREFIX}}PageTitle title;
		private @Nullable Boolean exists;
	}

	@Getter
	@Setter
	@ToString
	@EqualsAndHashCode
	public static class {{PREFIX}}ParseLangLink {
		private @Nullable String lang;
		private @Nullable String url;
		private @Nullable String langname;
		private @Nullable String autonym;
		private @Nullable String title;
	}

	@Getter
	@Setter
	@ToString
	@EqualsAndHashCode
	public static class {{PREFIX}}ParseIWLink {
		private @Nullable String prefix;
		private @Nullable String url;
		private @Nullable String title;
	}

	@Getter
	@Setter
	@ToString
	@EqualsAndHashCode
	public static class {{PREFIX}}ParseSection {
		private @Nullable Integer toclevel;
		private @Nullable Integer level;
		private @Nullable String line;
		private @Nullable String number;
		private @Nullable String index;
		private @Nullable Integer byteoffset;
		private @Nullable String anchor;
	}

	@Getter
	@Setter
	@ToString
	@EqualsAndHashCode
	public static class {{PREFIX}}ParseHeadItem {
		private @Nullable String tag;
		private @Nullable String content;
	}
}
