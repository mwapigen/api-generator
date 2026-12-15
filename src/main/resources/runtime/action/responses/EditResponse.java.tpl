package {{PACKAGE}}.action.responses;

import {{PACKAGE}}.common.{{PREFIX}}ApiResponse;
import org.jspecify.annotations.Nullable;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonUnwrapped;

import {{PACKAGE}}.common.{{PREFIX}}AnyJson;
import {{PACKAGE}}.common.{{PREFIX}}ContainsPageRef;
import {{PACKAGE}}.common.{{PREFIX}}Exceptions;
import {{PACKAGE}}.common.{{PREFIX}}PageRef;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/**
 * Response of <a href="https://www.mediawiki.org/wiki/API:Edit">action=edit</a>.
 * See <a href="https://github.com/wikimedia/mediawiki/blob/master/includes/Api/ApiEditPage.php">includes/Api/ApiEditPage.php</a>.
 * Optional numeric/boolean fields are boxed so that {@code null} means
 * "not returned", which matters for {@code nochange} edits.
 */
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class {{PREFIX}}EditResponse extends {{PREFIX}}AnyJson implements {{PREFIX}}ApiResponse, {{PREFIX}}ContainsPageRef {

	public enum {{PREFIX}}Result {
		Success,
		Failure
	}

	private @Nullable {{PREFIX}}Result result;
	@JsonUnwrapped
	private @Nullable {{PREFIX}}PageRef page;
	private @Nullable String contentmodel;
	private @Nullable Long oldrevid;
	private @Nullable Long newrevid;
	private @Nullable Instant newtimestamp;
	private @Nullable Boolean watched;
	/** ISO-8601 timestamp or {@code "infinity"} */
	private @Nullable String watchlistexpiry;
	@JsonProperty("new")
	private @Nullable Boolean isNew;
	private @Nullable Boolean nochange;
	private @Nullable Boolean tempusercreated;
	private @Nullable String tempusercreatedredirect;

	@Override
	public void validate() {
		if(result != {{PREFIX}}Result.Success) {
			throw new {{PREFIX}}Exceptions.{{PREFIX}}ValidationException("Unsuccessful edit", this);
		}
	}

	@Override
	public @Nullable {{PREFIX}}PageRef toPageRef() {
		return page;
	}
}
