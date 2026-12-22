package {{PACKAGE}}.action.responses;

import org.jspecify.annotations.Nullable;

import java.time.Instant;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

import {{PACKAGE}}.common.AnyJson;
import {{PACKAGE}}.common.NS;
import {{PACKAGE}}.common.pageref.PageTitle;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/**
 * One category entry of {@code prop=categories}; see
 * <a href="https://github.com/wikimedia/mediawiki/blob/master/includes/Api/ApiQueryCategories.php">includes/Api/ApiQueryCategories.php</a>.
 * The {@code title} field (with the category namespace prefix) is unwrapped
 * into {@link #page}; parse categories are a different shape and live in
 * {@link ParseResponse}.
 */
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class Category extends AnyJson {

	@Getter(AccessLevel.NONE)
	@Setter(AccessLevel.NONE)
	@JsonProperty("title")
	private PageTitle page;
	private @Nullable NS ns;
	/** hex-encoded binary sort key */
	private @Nullable String sortkey;
	private @Nullable String sortkeyprefix;
	private @Nullable Instant timestamp;
	private @Nullable Boolean hidden;
	private @Nullable Boolean missing;
	private @Nullable Boolean known;

	/**
	 * Returns the referenced page.
	 */
	@JsonIgnore
	public PageTitle getPage() {
		return page;
	}

	/**
	 * Sets the referenced page.
	 */
	public void setPage(PageTitle page) {
		this.page = page;
	}

}
