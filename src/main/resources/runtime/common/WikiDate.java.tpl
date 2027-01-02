package {{PACKAGE}}.common;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Year;
import java.time.YearMonth;
import java.time.temporal.Temporal;
import java.util.Objects;

import org.apache.commons.lang3.StringUtils;

/**
 * Parses the time serialization used by Semantic MediaWiki
 * ({@code MODEL/+YEAR/MONTH/DAY/HOUR/MINUTE/SECOND/TIMEZONE}).
 *
 * <p>The returned type reflects the precision stored in the serialization:
 * {@link Year}, {@link YearMonth}, {@link LocalDate} or
 * {@link LocalDateTime}. Calendar models and timezone offsets are not
 * converted; the components are exposed as stored.
 */
public final class WikiDate {

	private WikiDate() {
	}

	/**
	 * Parses a Semantic MediaWiki time serialization.
	 *
	 * @param raw the serialized time value
	 * @return the parsed temporal value at the stored precision
	 */
	public static Temporal parseRaw(String raw) {
		var parts = StringUtils.splitPreserveAllTokens(Objects.requireNonNull(raw, "raw"), "/", 8);
		if(parts.length < 2)
			throw new IllegalArgumentException("Invalid Semantic MediaWiki date: "+raw);
		try {
			Integer.parseInt(parts[0]);
			int year = Integer.parseInt(parts[1]);
			if(parts.length == 2)
				return Year.of(year);
			int month = Integer.parseInt(parts[2]);
			if(parts.length == 3)
				return YearMonth.of(year, month);
			int day = Integer.parseInt(parts[3]);
			if(parts.length == 4)
				return LocalDate.of(year, month, day);
			int hour = parts[4].isEmpty() ? 0 : Integer.parseInt(parts[4]);
			int minute = parts.length > 5 && !parts[5].isEmpty() ? Integer.parseInt(parts[5]) : 0;
			var seconds = parts.length > 6 && !parts[6].isEmpty()
				? new BigDecimal(parts[6])
				: BigDecimal.ZERO;
			int second = seconds.intValue();
			int nanos = seconds.subtract(BigDecimal.valueOf(second))
				.movePointRight(9)
				.setScale(0, RoundingMode.HALF_UP)
				.intValue();
			return LocalDateTime.of(year, month, day, hour, minute, second, nanos);
		} catch(NumberFormatException | java.time.DateTimeException e) {
			throw new IllegalArgumentException("Invalid Semantic MediaWiki date: "+raw, e);
		}
	}
}
