package {{PACKAGE}}.action.responses;

import org.jspecify.annotations.Nullable;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

import {{PACKAGE}}.common.{{PREFIX}}AnyJson;
import {{PACKAGE}}.common.{{PREFIX}}ContainsPageRef;
import {{PACKAGE}}.common.{{PREFIX}}NS;
import {{PACKAGE}}.common.{{PREFIX}}PageRef;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/**
 * One category entry of {@code prop=categories}; see
 * <a href="https://github.com/wikimedia/mediawiki/blob/master/includes/Api/ApiQueryCategories.php">includes/Api/ApiQueryCategories.php</a>.
 * The {@code title} field (with the category namespace prefix) is unwrapped
 * into {@link #page}; parse categories are a different shape and live in
 * {@link {{PREFIX}}ParseResponse}.
 */
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class {{PREFIX}}Category extends {{PREFIX}}AnyJson implements {{PREFIX}}ContainsPageRef {

	@JsonUnwrapped
	private @Nullable {{PREFIX}}PageRef page;
	private @Nullable {{PREFIX}}NS ns;
	/** hex-encoded binary sort key */
	private @Nullable String sortkey;
	private @Nullable String sortkeyprefix;
	private @Nullable Instant timestamp;
	private @Nullable Boolean hidden;
	private @Nullable Boolean missing;
	private @Nullable Boolean known;

	@Override
	public @Nullable {{PREFIX}}PageRef toPageRef() {
		return page;
	}
}
