package {{PACKAGE}}.action.responses;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonProperty;

import {{PACKAGE}}.common.{{PREFIX}}AnyJson;
import {{PACKAGE}}.common.{{PREFIX}}ApiMessage;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/**
 * The top-level API envelope shared by every request. The module result is one
 * of the unmodeled fields (e.g. {@code query}, {@code parse}, {@code edit}) and
 * is read with {@link #get(String)}.
 *
 * <p>See <a href="https://github.com/wikimedia/mediawiki/blob/master/includes/Api/ApiMain.php">includes/Api/ApiMain.php</a>
 * for errors/warnings, {@code includes/Api/ApiContinuationManager.php} for
 * {@code continue}/{@code batchcomplete}, and
 * {@code includes/Api/ApiResult.php} for {@code limits}.
 */
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class {{PREFIX}}WrappedResponse extends {{PREFIX}}AnyJson {

	private @Nullable Boolean batchcomplete;
	@JsonProperty("query-continue-offset")
	private @Nullable Integer queryContinueOffset;
	private @Nullable List<{{PREFIX}}ApiMessage> warnings;
	private @Nullable List<{{PREFIX}}ApiMessage> errors;
	@JsonProperty("continue")
	private @Nullable Map<String, String> continueMap;
	/** effective limits when a request used {@code limit=max} */
	private @Nullable Map<String, Integer> limits;
}
