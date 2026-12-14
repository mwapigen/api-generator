package {{PACKAGE}}.responses;

import org.jspecify.annotations.Nullable;

import java.util.Map;

import {{PACKAGE}}.common.{{PREFIX}}AnyJson;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import tools.jackson.databind.JsonNode;

/**
 * One API error or warning ("api message"). See
 * <a href="https://github.com/wikimedia/mediawiki/blob/master/includes/Api/ApiErrorFormatter.php">includes/Api/ApiErrorFormatter.php</a>.
 * The same shape is used for both lists; {@code module} names the module that
 * emitted the message and {@code data} carries machine-readable error data.
 */
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class {{PREFIX}}ApiMessage extends {{PREFIX}}AnyJson {

	private @Nullable String code;
	private @Nullable String text;
	private @Nullable String module;
	private @Nullable Map<String, JsonNode> data;
}
