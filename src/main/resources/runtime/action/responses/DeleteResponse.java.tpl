package {{PACKAGE}}.action.responses;

import {{PACKAGE}}.common.{{PREFIX}}ApiResponse;
import org.jspecify.annotations.Nullable;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

import {{PACKAGE}}.common.{{PREFIX}}AnyJson;
import {{PACKAGE}}.common.{{PREFIX}}ContainsPageRef;
import {{PACKAGE}}.common.{{PREFIX}}PageRef;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/**
 * Response of <a href="https://www.mediawiki.org/wiki/API:Delete">action=delete</a>.
 * See <a href="https://github.com/wikimedia/mediawiki/blob/master/includes/Api/ApiDelete.php">includes/Api/ApiDelete.php</a>.
 */
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class {{PREFIX}}DeleteResponse extends {{PREFIX}}AnyJson implements {{PREFIX}}ApiResponse, {{PREFIX}}ContainsPageRef {

	@JsonUnwrapped
	private @Nullable {{PREFIX}}PageRef page;
	private @Nullable String reason;
	private @Nullable Long logid;
	/** true when the deletion was scheduled instead of performed */
	private @Nullable Boolean scheduled;

	@Override
	public @Nullable {{PREFIX}}PageRef toPageRef() {
		return page;
	}
}
