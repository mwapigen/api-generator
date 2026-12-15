package {{PACKAGE}}.action.responses;

import org.jspecify.annotations.Nullable;

import {{PACKAGE}}.common.{{PREFIX}}AnyJson;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/**
 * One protection entry of a page ({@code prop=info&inprop=protection}). The
 * expiry is a String because MediaWiki reports {@code "infinity"} for
 * indefinite protection; see {@code ApiResult::formatExpiry()} and
 * <a href="https://github.com/wikimedia/mediawiki/blob/master/includes/Api/ApiQueryInfo.php">includes/Api/ApiQueryInfo.php</a>.
 */
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class {{PREFIX}}Protection extends {{PREFIX}}AnyJson {

	private @Nullable String type;
	private @Nullable String level;
	/** ISO-8601 timestamp or {@code "infinity"} */
	private @Nullable String expiry;
	private @Nullable Boolean cascade;
}
