package {{PACKAGE}}.action.responses;

import org.jspecify.annotations.Nullable;

import java.time.Instant;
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
 * One page object as returned by {@code action=query}. The same class is used
 * for {@code query.pages}, {@code list=allpages}, {@code list=imageusage} and
 * the sub-items of {@code prop=linkshere}/{@code prop=transcludedin}.
 *
 * <p>Fields follow <a href="https://github.com/wikimedia/mediawiki/blob/master/includes/Api/ApiQueryInfo.php">includes/Api/ApiQueryInfo.php</a>
 * and the individual prop/list modules. Data for a prop that is not modeled
 * here is still available through {@link AnyJson#get(String)}.
 */
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class Page extends AnyJson {

	@JsonUnwrapped
	private PageRefFull page;
	private @Nullable NS ns;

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

	private @Nullable List<Protection> protection;
	private @Nullable List<String> restrictiontypes;
	private @Nullable Boolean watched;
	private @Nullable Integer watchers;
	private @Nullable Integer visitingwatchers;
	/** empty string or an ISO-8601 timestamp */
	private @Nullable String notificationtimestamp;
	private @Nullable PageId talkid;
	private @Nullable PageId subjectid;

	private @Nullable String fullurl;
	private @Nullable String editurl;
	private @Nullable String canonicalurl;
	private @Nullable Boolean readable;
	private @Nullable String displaytitle;
	private @Nullable Map<String, String> varianttitles;
	private @Nullable Map<String, String> pageprops;

	private @Nullable List<Category> categories;
	private @Nullable List<Revision> revisions;
	private @Nullable String imagerepository;
	private @Nullable List<ImageInfo> imageinfo;
	private @Nullable List<Page> linkshere;
	private @Nullable List<Page> transcludedin;

	/** {@code list=querypage} result value (a timestamp or a number as string) */
	private @Nullable String value;
	private @Nullable Instant timestamp;
	/** {@code list=querypage} database row columns not mapped to standard fields */
	private @Nullable DatabaseResult databaseResult;

	/**
	 * Extra database columns returned by {@code list=querypage}. The standard
	 * querycache columns and common page columns are typed; any other column
	 * remains available through {@link AnyJson#get(String)}.
	 */
	@Getter
	@Setter
	@EqualsAndHashCode(callSuper = true)
	@ToString(callSuper = true)
	public static class DatabaseResult extends AnyJson {
		/** querycache type name */
		@JsonProperty("qc_type")
		private @Nullable String qcType;
		@JsonProperty("qc_namespace")
		private @Nullable Integer qcNamespace;
		@JsonProperty("qc_title")
		private @Nullable PageTitle qcTitle;
		@JsonProperty("qc_value")
		private @Nullable Long qcValue;
		/** page table columns exposed by some special QueryPage queries */
		@JsonProperty("page_id")
		private @Nullable PageId pageId;
		@JsonProperty("page_namespace")
		private @Nullable Integer pageNamespace;
		@JsonProperty("page_title")
		private @Nullable PageTitle pageTitle;
		@JsonProperty("page_len")
		private @Nullable Long pageLen;
		@JsonProperty("page_is_redirect")
		private @Nullable Boolean pageIsRedirect;
	}
}
