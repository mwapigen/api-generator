package {{PACKAGE}}.action.responses;

import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

import {{PACKAGE}}.common.{{PREFIX}}AnyJson;
import {{PACKAGE}}.common.{{PREFIX}}ContainsPageRef;
import {{PACKAGE}}.common.{{PREFIX}}PageRef;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import tools.jackson.databind.JsonNode;

/**
 * One entry of {@code list=logevents}; see
 * <a href="https://github.com/wikimedia/mediawiki/blob/master/includes/Api/ApiQueryLogEvents.php">includes/Api/ApiQueryLogEvents.php</a>.
 * {@code params} is log-type-specific and therefore kept generic; the page
 * reference may carry only an id, only a title, or both.
 */
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class {{PREFIX}}LogEvent extends {{PREFIX}}AnyJson implements {{PREFIX}}ContainsPageRef {

	/** integer, not NS: log entries may refer to outdated namespaces */
	private @Nullable Integer ns;
	private @Nullable Long logid;
	@JsonUnwrapped
	private @Nullable {{PREFIX}}PageRef page;
	private @Nullable Long logpage;
	private @Nullable Long revid;
	private @Nullable Map<String, JsonNode> params;
	private @Nullable String type;
	private @Nullable String action;
	private @Nullable String user;
	private @Nullable Long userid;
	private @Nullable Instant timestamp;
	private @Nullable String comment;
	private @Nullable Boolean anon;
	private @Nullable Boolean deleted;
	private @Nullable Boolean suppressed;
	private @Nullable Boolean actionhidden;
	private @Nullable Boolean userhidden;
	private @Nullable Boolean commenthidden;
	private @Nullable List<String> tags;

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
