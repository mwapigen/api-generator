package {{PACKAGE}}.action.responses;

import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

import {{PACKAGE}}.common.AnyJson;
import {{PACKAGE}}.common.pageref.PageRef;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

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
public class RecentChange extends AnyJson {

	private @Nullable String type;
	/** integer, not NS: log entries may refer to outdated namespaces */
	private @Nullable Integer ns;
	@JsonUnwrapped
	private @Nullable PageRef page;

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
	private LogEvent.@Nullable LogParams logparams;

	private @Nullable Boolean actionhidden;
	private @Nullable Boolean userhidden;
	private @Nullable Boolean commenthidden;


}
