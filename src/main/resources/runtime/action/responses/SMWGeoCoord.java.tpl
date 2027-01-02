package {{PACKAGE}}.action.responses;

import java.util.Objects;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.ToString;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.Nullable;

/**
 * A Semantic MediaWiki geographic coordinate value
 * ({@code LATITUDE,LONGITUDE[,ALTITUDE]}).
 */
@Getter
@EqualsAndHashCode
@ToString
@RequiredArgsConstructor
public final class SMWGeoCoord {

	private final double latitude;
	private final double longitude;
	private final @Nullable Double altitude;

	/**
	 * Parses a serialized coordinate value.
	 *
	 * @param raw the serialized coordinate
	 * @return the parsed coordinate
	 */
	public static SMWGeoCoord parse(String raw) {
		var parts = StringUtils.splitPreserveAllTokens(Objects.requireNonNull(raw, "raw"), ",", 3);
		if(parts.length < 2 || parts.length > 3)
			throw new IllegalArgumentException("Invalid Semantic MediaWiki coordinates: "+raw);
		try {
			double latitude = Double.parseDouble(parts[0].strip());
			double longitude = Double.parseDouble(parts[1].strip());
			Double altitude = parts.length == 3
				? Double.valueOf(parts[2].strip())
				: null;
			return new SMWGeoCoord(latitude, longitude, altitude);
		} catch(NumberFormatException e) {
			throw new IllegalArgumentException("Invalid Semantic MediaWiki coordinates: "+raw, e);
		}
	}
}
