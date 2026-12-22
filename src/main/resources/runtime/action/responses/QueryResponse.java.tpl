package {{PACKAGE}}.action.responses;

import {{PACKAGE}}.common.ApiResponse;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import {{PACKAGE}}.common.AnyJson;
import {{PACKAGE}}.common.pageref.PageId;
import {{PACKAGE}}.common.pageref.PageTitle;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/**
 * Response body of <a href="https://www.mediawiki.org/wiki/API:Query">action=query</a>.
 * It models the stable query envelope; the page/prop-specific data lives in
 * {@link Page} and its nested types, and unknown props remain
 * available through {@link AnyJson#get(String)}.
 *
 * <p>See <a href="https://github.com/wikimedia/mediawiki/blob/master/includes/Api/ApiQuery.php">includes/Api/ApiQuery.php</a>
 * and <a href="https://github.com/wikimedia/mediawiki/blob/master/includes/Api/ApiPageSet.php">includes/Api/ApiPageSet.php</a>.
 */
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class QueryResponse extends AnyJson implements ApiResponse {

	private @Nullable List<Page> pages;
	private @Nullable Map<String, String> tokens;
	private @Nullable List<User> allusers;
	private @Nullable List<LogEvent> logevents;
	private @Nullable List<RecentChange> recentchanges;
	private @Nullable List<Page> allpages;
	private @Nullable List<Page> imageusage;
	private @Nullable QueryPage querypage;

	// title normalization / redirect resolution / language conversion
	private @Nullable List<Normalized> normalized;
	private @Nullable List<Redirect> redirects;
	private @Nullable List<Converted> converted;
	private @Nullable List<InterwikiTitle> interwiki;
	private @Nullable List<BadRevId> badrevids;
	private @Nullable List<PageId> pageids;

	/** {@code list=querypage} wrapper; the special page columns are per-page. */
	@Getter
	@Setter
	@EqualsAndHashCode(callSuper = true)
	@ToString(callSuper = true)
	public static class QueryPage extends AnyJson {
		private @Nullable String name;
		private @Nullable Boolean disabled;
		private @Nullable Boolean cached;
		private @Nullable Instant cachedtimestamp;
		private @Nullable Integer maxresults;
		private @Nullable List<Page> results;
	}

	/** maps the title as requested to the normalized title */
	@Getter
	@Setter
	@ToString
	@EqualsAndHashCode
	public static class Normalized {
		private PageTitle from;
		private PageTitle to;
		private @Nullable Boolean fromencoded;
	}

	/** maps a redirect title to its target */
	@Getter
	@Setter
	@ToString
	@EqualsAndHashCode
	public static class Redirect {
		private PageTitle from;
		private PageTitle to;
		private @Nullable String tofragment;
		private @Nullable String tointerwiki;
	}

	/** maps a title converted by the language converter */
	@Getter
	@Setter
	@ToString
	@EqualsAndHashCode
	public static class Converted {
		private PageTitle from;
		private PageTitle to;
	}

	/** one interwiki title from the request */
	@Getter
	@Setter
	@ToString
	@EqualsAndHashCode
	public static class InterwikiTitle {
		private PageTitle title;
		private String iw;
		private String url;
	}

	/** a revid that could not be found */
	@Getter
	@Setter
	@ToString
	@EqualsAndHashCode
	public static class BadRevId {
		private Long revid;
		private Boolean missing;
	}
}
