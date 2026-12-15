package {{PACKAGE}}.action.responses;

import {{PACKAGE}}.common.{{PREFIX}}ApiResponse;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import {{PACKAGE}}.common.{{PREFIX}}AnyJson;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/**
 * Response body of <a href="https://www.mediawiki.org/wiki/API:Query">action=query</a>.
 * It models the stable query envelope; the page/prop-specific data lives in
 * {@link {{PREFIX}}Page} and its nested types, and unknown props remain
 * available through {@link {{PREFIX}}AnyJson#get(String)}.
 *
 * <p>See <a href="https://github.com/wikimedia/mediawiki/blob/master/includes/Api/ApiQuery.php">includes/Api/ApiQuery.php</a>
 * and <a href="https://github.com/wikimedia/mediawiki/blob/master/includes/Api/ApiPageSet.php">includes/Api/ApiPageSet.php</a>.
 */
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class {{PREFIX}}QueryResponse extends {{PREFIX}}AnyJson implements {{PREFIX}}ApiResponse {

	private @Nullable List<{{PREFIX}}Page> pages;
	private @Nullable Map<String, String> tokens;
	private @Nullable List<{{PREFIX}}User> allusers;
	private @Nullable List<{{PREFIX}}LogEvent> logevents;
	private @Nullable List<{{PREFIX}}RecentChange> recentchanges;
	private @Nullable List<{{PREFIX}}Page> allpages;
	private @Nullable List<{{PREFIX}}Page> imageusage;
	private @Nullable {{PREFIX}}QueryPage querypage;

	// title normalization / redirect resolution / language conversion
	private @Nullable List<{{PREFIX}}Normalized> normalized;
	private @Nullable List<{{PREFIX}}Redirect> redirects;
	private @Nullable List<{{PREFIX}}Converted> converted;
	private @Nullable List<{{PREFIX}}InterwikiTitle> interwiki;
	private @Nullable List<{{PREFIX}}BadRevId> badrevids;
	private @Nullable List<String> pageids;

	/** {@code list=querypage} wrapper; the special page columns are per-page. */
	@Getter
	@Setter
	@EqualsAndHashCode(callSuper = true)
	@ToString(callSuper = true)
	public static class {{PREFIX}}QueryPage extends {{PREFIX}}AnyJson {
		private @Nullable String name;
		private @Nullable Boolean disabled;
		private @Nullable Boolean cached;
		private @Nullable Instant cachedtimestamp;
		private @Nullable Integer maxresults;
		private @Nullable List<{{PREFIX}}Page> results;
	}

	/** maps the title as requested to the normalized title */
	@Getter
	@Setter
	@ToString
	@EqualsAndHashCode
	public static class {{PREFIX}}Normalized {
		private @Nullable String from;
		private @Nullable String to;
		private @Nullable Boolean fromencoded;
	}

	/** maps a redirect title to its target */
	@Getter
	@Setter
	@ToString
	@EqualsAndHashCode
	public static class {{PREFIX}}Redirect {
		private @Nullable String from;
		private @Nullable String to;
		private @Nullable String tofragment;
		private @Nullable String tointerwiki;
	}

	/** maps a title converted by the language converter */
	@Getter
	@Setter
	@ToString
	@EqualsAndHashCode
	public static class {{PREFIX}}Converted {
		private @Nullable String from;
		private @Nullable String to;
	}

	/** one interwiki title from the request */
	@Getter
	@Setter
	@ToString
	@EqualsAndHashCode
	public static class {{PREFIX}}InterwikiTitle {
		private @Nullable String title;
		private @Nullable String iw;
		private @Nullable String url;
	}

	/** a revid that could not be found */
	@Getter
	@Setter
	@ToString
	@EqualsAndHashCode
	public static class {{PREFIX}}BadRevId {
		private @Nullable Long revid;
		private @Nullable Boolean missing;
	}
}
