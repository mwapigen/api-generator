package {{PACKAGE}}.action.responses;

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
 * One revision, from {@code prop=revisions} or {@code list=allrevisions}.
 * See <a href="https://github.com/wikimedia/mediawiki/blob/master/includes/Api/ApiQueryRevisionsBase.php">includes/Api/ApiQueryRevisionsBase.php</a>.
 */
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class {{PREFIX}}Revision extends {{PREFIX}}AnyJson {

	private @Nullable Long revid;
	private @Nullable Long parentid;
	private @Nullable Boolean minor;
	private @Nullable Boolean anon;
	private @Nullable Boolean temp;
	private @Nullable Boolean suppressed;
	private @Nullable Boolean userhidden;
	private @Nullable Boolean commenthidden;
	private @Nullable Boolean texthidden;
	private @Nullable String user;
	private @Nullable Long userid;
	private @Nullable Instant timestamp;
	private @Nullable Integer size;
	private @Nullable String sha1;
	private @Nullable String contentmodel;
	private @Nullable String comment;
	private @Nullable List<String> tags;
	private @Nullable List<String> roles;
	private @Nullable Map<String, {{PREFIX}}Slot> slots;

	/** deprecated pre-MCR content fields, still returned by some installs */
	private @Nullable String content;
	private @Nullable String contentformat;

	@Getter
	@Setter
	@EqualsAndHashCode(callSuper = true)
	@ToString(callSuper = true)
	public static class {{PREFIX}}Slot extends {{PREFIX}}AnyJson {
		private @Nullable String contentmodel;
		private @Nullable String contentformat;
		private @Nullable String content;
		private @Nullable Boolean missing;
		private @Nullable Boolean badcontentformat;
	}
}
