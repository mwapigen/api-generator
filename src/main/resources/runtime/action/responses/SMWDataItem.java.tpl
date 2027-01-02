package {{PACKAGE}}.action.responses;

import java.util.Objects;

import com.fasterxml.jackson.annotation.JacksonInject;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

import {{PACKAGE}}.Site;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/**
 * One Semantic Media Wiki data item: the declared {@link SMWPropertyType} and
 * its value converted to the corresponding Java type.
 */
@Getter
@EqualsAndHashCode
@ToString
public class SMWDataItem {

	private final SMWPropertyType type;
	private final @Nullable Object item;

	public SMWDataItem(SMWPropertyType type, @Nullable Object item) {
		this.type = Objects.requireNonNull(type, "type");
		this.item = item;
	}

	/**
	 * Deserializes one data item, converting its value according to the type.
	 */
	@JsonCreator
	public static SMWDataItem fromJson(@JacksonInject Site site,
			@JsonProperty("type") @Nullable JsonNode type,
			@JsonProperty("item") @Nullable JsonNode item) {
		var resolvedType = SMWPropertyType.of(type);
		if(resolvedType == SMWPropertyType.PAGE && item != null && item.isObject())
			return new SMWDataItem(resolvedType, SMWSubject.fromJson(site, item));
		return new SMWDataItem(resolvedType, resolvedType.convertToJava(site, item));
	}

	/**
	 * Convenience alias for {@link #getItem()}.
	 */
	@JsonIgnore
	public @Nullable Object getValue() {
		return item;
	}
}
