package {{PACKAGE}}.action.responses;

import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

import {{PACKAGE}}.common.{{PREFIX}}AnyJson;
import {{PACKAGE}}.common.{{PREFIX}}ContainsPageRef;
import {{PACKAGE}}.common.{{PREFIX}}NS;
import {{PACKAGE}}.common.{{PREFIX}}PageRef;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import tools.jackson.databind.JsonNode;

/**
 * One page object as returned by {@code action=query}. The same class is used
 * for {@code query.pages}, {@code list=allpages}, {@code list=imageusage} and
 * the sub-items of {@code prop=linkshere}/{@code prop=transcludedin}.
 *
 * <p>Fields follow <a href="https://github.com/wikimedia/mediawiki/blob/master/includes/Api/ApiQueryInfo.php">includes/Api/ApiQueryInfo.php</a>
 * and the individual prop/list modules. Data for a prop that is not modeled
 * here is still available through {@link {{PREFIX}}AnyJson#get(String)}.
 */
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class {{PREFIX}}Page extends {{PREFIX}}AnyJson implements {{PREFIX}}ContainsPageRef {

	@JsonUnwrapped
	private @Nullable {{PREFIX}}PageRef page;
	private @Nullable {{PREFIX}}NS ns;

	private @Nullable Boolean missing;
	private @Nullable Boolean known;
	private @Nullable Boolean invalid;
	private @Nullable Boolean special;
	private @Nullable Boolean redirect;
	@JsonProperty("new")
	private @Nullable Boolean isNew;

	private @Nullable String contentmodel;
	private @Nullable String pagelanguage;
	private @Nullable String pagelanguagehtmlcode;
	private @Nullable String pagelanguagedir;
	private @Nullable Instant touched;
	private @Nullable Long lastrevid;
	private @Nullable Integer length;

	private @Nullable List<{{PREFIX}}Protection> protection;
	private @Nullable List<String> restrictiontypes;
	private @Nullable Boolean watched;
	private @Nullable Integer watchers;
	private @Nullable Integer visitingwatchers;
	/** empty string or an ISO-8601 timestamp */
	private @Nullable String notificationtimestamp;
	private @Nullable Long talkid;
	private @Nullable Long subjectid;

	private @Nullable String fullurl;
	private @Nullable String editurl;
	private @Nullable String canonicalurl;
	private @Nullable Boolean readable;
	private @Nullable String displaytitle;
	private @Nullable Map<String, String> varianttitles;
	private @Nullable Map<String, String> pageprops;

	private @Nullable List<{{PREFIX}}Category> categories;
	private @Nullable List<{{PREFIX}}Revision> revisions;
	private @Nullable String imagerepository;
	private @Nullable List<{{PREFIX}}ImageInfo> imageinfo;
	private @Nullable List<{{PREFIX}}Page> linkshere;
	private @Nullable List<{{PREFIX}}Page> transcludedin;

	/** {@code list=querypage} result value (a timestamp or a number as string) */
	private @Nullable String value;
	private @Nullable Instant timestamp;
	/** {@code list=querypage} special-page columns, keyed by column name */
	private @Nullable Map<String, JsonNode> databaseResult;

	/** the known page id, or null when the response only carried a title */
	@JsonIgnore
	public @Nullable Integer getPageid() {
		var ref = page;
		return ref == null ? null : ref.getPageid();
	}

	/** the title as a prefixed string, or null when the response only carried an id */
	@JsonIgnore
	public @Nullable String getTitle() {
		var ref = page;
		if(ref == null)
			return null;
		var title = ref.getTitle();
		return title == null ? null : title.toFullTitle();
	}

	@Override
	public @Nullable {{PREFIX}}PageRef toPageRef() {
		return page;
	}
}
