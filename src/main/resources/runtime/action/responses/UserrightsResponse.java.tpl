package {{PACKAGE}}.action.responses;

import {{PACKAGE}}.common.{{PREFIX}}ApiResponse;
import org.jspecify.annotations.Nullable;

import java.util.List;

import {{PACKAGE}}.common.{{PREFIX}}AnyJson;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/**
 * Response of <a href="https://www.mediawiki.org/wiki/API:Userrights">action=userrights</a>.
 * See <a href="https://github.com/wikimedia/mediawiki/blob/master/includes/Api/ApiUserrights.php">includes/Api/ApiUserrights.php</a>.
 */
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class {{PREFIX}}UserrightsResponse extends {{PREFIX}}AnyJson implements {{PREFIX}}ApiResponse {

	private @Nullable String user;
	private @Nullable Long userid;
	private @Nullable List<String> added;
	private @Nullable List<String> removed;
	private @Nullable Boolean watchuser;
	/** ISO-8601 timestamp or {@code "infinity"} */
	private @Nullable String watchlistexpiry;
}
