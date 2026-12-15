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
import {{PACKAGE}}.common.{{PREFIX}}PageRef;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import tools.jackson.databind.JsonNode;

/**
 * One entry of {@code list=recentchanges}; see
 * <a href="https://github.com/wikimedia/mediawiki/blob/master/includes/Api/ApiQueryRecentChanges.php">includes/Api/ApiQueryRecentChanges.php</a>.
 * The page reference may carry only an id, only a title, or both, depending
 * on the requested {@code rcprop} values.
 */
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class {{PREFIX}}RecentChange extends {{PREFIX}}AnyJson implements {{PREFIX}}ContainsPageRef {

	private @Nullable String type;
	/** integer, not NS: log entries may refer to outdated namespaces */
	private @Nullable Integer ns;
	@JsonUnwrapped
	private @Nullable {{PREFIX}}PageRef page;

	private @Nullable Long revid;
	@JsonProperty("old_revid")
	private @Nullable Long oldRevid;
	private @Nullable Long rcid;
	private @Nullable Instant timestamp;
	private @Nullable String user;
	private @Nullable Long userid;
	private @Nullable Boolean anon;
	private @Nullable Boolean temp;
	private @Nullable Boolean bot;
	private @Nullable Boolean minor;
	@JsonProperty("new")
	private @Nullable Boolean isNew;
	private @Nullable Boolean patrolled;
	private @Nullable Boolean unpatrolled;
	private @Nullable Boolean autopatrolled;
	private @Nullable Boolean redirect;
	private @Nullable Integer oldlen;
	private @Nullable Integer newlen;
	private @Nullable String comment;
	private @Nullable List<String> tags;

	private @Nullable String logtype;
	private @Nullable String logaction;
	private @Nullable Long logid;
	private @Nullable Map<String, JsonNode> logparams;

	private @Nullable Boolean actionhidden;
	private @Nullable Boolean userhidden;
	private @Nullable Boolean commenthidden;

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
