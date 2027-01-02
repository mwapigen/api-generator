package {{PACKAGE}}.action.responses;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonValue;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.jspecify.annotations.Nullable;

/**
 * All values of one property of a Semantic MediaWiki subject, together with
 * the property direction ({@code direct} or {@code inverse}).
 */
@Getter
@Setter
@EqualsAndHashCode
@ToString
public class SMWPropertyData {

	/**
	 * Whether the property points from the subject to its values or from
	 * referencing subjects to this subject.
	 */
	public enum Direction {
		DIRECT("direct"),
		INVERSE("inverse");

		private final String jsonValue;

		Direction(String jsonValue) {
			this.jsonValue = jsonValue;
		}

		@JsonValue
		public String getJsonValue() {
			return jsonValue;
		}

		@JsonCreator
		public static Direction fromJson(@Nullable String value) {
			if(value != null) {
				for(var direction : values())
					if(direction.jsonValue.equalsIgnoreCase(value))
						return direction;
			}
			throw new IllegalArgumentException("Invalid Semantic MediaWiki property direction: "+value);
		}
	}

	private String property = "";
	@JsonProperty("dataitem")
	private List<SMWDataItem> dataItems = new ArrayList<>();
	private Direction direction = Direction.DIRECT;

	public SMWPropertyData() {
	}

	public SMWPropertyData(String property, List<SMWDataItem> dataItems, Direction direction) {
		this.property = property;
		this.dataItems = List.copyOf(dataItems);
		this.direction = direction;
	}

	/**
	 * Convenience alias matching the JSON field name.
	 */
	@JsonIgnore
	public List<SMWDataItem> getDataitem() {
		return dataItems;
	}
}
