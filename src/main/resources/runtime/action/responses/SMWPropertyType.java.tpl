package {{PACKAGE}}.action.responses;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;

import {{PACKAGE}}.Site;
import {{PACKAGE}}.common.WikiDate;
import {{PACKAGE}}.common.pageref.MWTitle;
import {{PACKAGE}}.common.pageref.PageRef;
import lombok.Getter;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/**
 * The Semantic MediaWiki data item and property types. The type id is the
 * numeric {@code type} of a serialized data item; the URI-style id is the
 * Semantic MediaWiki type URI ({@code http://semantic-mediawiki.org/swivt/1.0#...}).
 *
 * @see <a href="https://github.com/SemanticMediaWiki/SemanticMediaWiki/blob/master/src/DataItems/DataItem.php">DataItem.php</a>
 * @see <a href="https://github.com/SemanticMediaWiki/SemanticMediaWiki/blob/master/src/DataTypeRegistry.php">DataTypeRegistry.php</a>
 */
public enum SMWPropertyType {
	ANNOTATION_URI(null, "http://semantic-mediawiki.org/swivt/1.0#_anu", "Annotation URI"),
	BOOLEAN(4, "http://semantic-mediawiki.org/swivt/1.0#_boo", "Boolean") {
		@Override
		public @Nullable Object convertToJava(Site site, JsonNode v) {
			if(v.isBoolean())
				return v.booleanValue();
			var text = v.stringValue();
			if("t".equals(text) || "true".equalsIgnoreCase(text))
				return Boolean.TRUE;
			if("f".equals(text) || "false".equalsIgnoreCase(text))
				return Boolean.FALSE;
			throw new IllegalArgumentException("Invalid Semantic MediaWiki boolean: "+v);
		}
	},
	CODE(null, "http://semantic-mediawiki.org/swivt/1.0#_cod", "Code"),
	CONCEPT(10, "http://semantic-mediawiki.org/swivt/1.0#__con", "Concept"),
	DATE(6, "http://semantic-mediawiki.org/swivt/1.0#_dat", "Date") {
		@Override
		public @Nullable Object convertToJava(Site site, JsonNode v) {
			return WikiDate.parseRaw(v.stringValue());
		}
	},
	EMAIL(null, "http://semantic-mediawiki.org/swivt/1.0#_ema", "Email"),
	ERROR(12, "http://semantic-mediawiki.org/swivt/1.0#_err", "Error"),
	EXTERNAL_IDENTIFIER(null, "http://semantic-mediawiki.org/swivt/1.0#_eid", "External identifier"),
	GEOGRAPHIC_COORDINATES(7, "http://semantic-mediawiki.org/swivt/1.0#_geo", "Geographic coordinates") {
		@Override
		public @Nullable Object convertToJava(Site site, JsonNode v) {
			return SMWGeoCoord.parse(v.stringValue());
		}
	},
	KEYWORD(null, "http://semantic-mediawiki.org/swivt/1.0#_keyw", "Keyword"),
	MONOLINGUAL_TEXT(null, "http://semantic-mediawiki.org/swivt/1.0#_mlt_rec", "Monolingual text"),
	NUMBER(1, "http://semantic-mediawiki.org/swivt/1.0#_num", "Number") {
		@Override
		public @Nullable Object convertToJava(Site site, JsonNode v) {
			if(v.isString()) {
				var dec = new BigDecimal(v.stringValue().strip()).stripTrailingZeros();
				if(dec.scale() <= 0) {
					try {
						return dec.intValueExact();
					} catch(ArithmeticException ignored) {
						// try long and then fall back to BigDecimal below
					}
					try {
						return dec.longValueExact();
					} catch(ArithmeticException ignored) {
						// fall through to BigDecimal
					}
				}
				return dec;
			}
			if(v.isNumber()) {
				if(v.canConvertToInt())
					return v.intValue();
				if(v.canConvertToLong())
					return v.longValue();
				return v.decimalValue();
			}
			throw new IllegalArgumentException("Invalid Semantic MediaWiki number: "+v);
		}
	},
	PAGE(9, "http://semantic-mediawiki.org/swivt/1.0#_wpg", "Page") {
		@Override
		public @Nullable Object convertToJava(Site site, JsonNode v) {
			if(v == null || v.isNull() || v.isMissingNode())
				return null;
			if(!v.isString())
				throw new IllegalArgumentException("Can't deserialize "+v+" as a page");
			return PageRef.of(site, MWTitle.fromSemanticId(v.stringValue()));
		}
	},
	PROPERTY(11, "http://semantic-mediawiki.org/swivt/1.0#__pro", "Property"),
	QUANTITY(null, "http://semantic-mediawiki.org/swivt/1.0#_qty", "Quantity"),
	RECORD(8, "http://semantic-mediawiki.org/swivt/1.0#_rec", "Record"),
	REFERENCE(null, "http://semantic-mediawiki.org/swivt/1.0#_ref_rec", "Reference"),
	TELEPHONE_NUMBER(null, "http://semantic-mediawiki.org/swivt/1.0#_tel", "Telephone number"),
	TEMPERATURE(null, "http://semantic-mediawiki.org/swivt/1.0#_tem", "Temperature"),
	TEXT(2, "http://semantic-mediawiki.org/swivt/1.0#_txt", "Text"),
	URL(5, "http://semantic-mediawiki.org/swivt/1.0#_uri", "URL");

	private static final Map<String, SMWPropertyType> MAP = new LinkedHashMap<>();
	private static final Map<Integer, SMWPropertyType> INT_MAP = new LinkedHashMap<>();

	static {
		for(var type : values()) {
			MAP.put(type.id, type);
			int hash = type.id.indexOf('#');
			if(hash >= 0)
				MAP.put(type.id.substring(hash+1), type);
			MAP.put(type.name(), type);
			if(type.intId != null) {
				MAP.put(type.intId.toString(), type);
				INT_MAP.put(type.intId, type);
			}
		}
	}

	private final @Nullable Integer intId;
	private final String id;
	@Getter
	private final String wikiName;

	SMWPropertyType(@Nullable Integer intId, String id, String wikiName) {
		this.intId = intId;
		this.id = id;
		this.wikiName = wikiName;
	}

	/**
	 * Returns the numeric data item type id, or {@code null} for types that
	 * have no numeric data item representation.
	 */
	public @Nullable Integer getIntId() {
		return intId;
	}

	/**
	 * Returns the Semantic MediaWiki swivt type URI.
	 */
	public String getId() {
		return id;
	}

	/**
	 * Looks up a type by its swivt URI, short swivt id (for example
	 * {@code _wpg}), enum name or numeric id string.
	 */
	public static SMWPropertyType of(String id) {
		var res = MAP.get(Objects.requireNonNull(id, "id"));
		if(res == null)
			throw new NoSuchElementException("Unknown Semantic MediaWiki type '"+id+"'");
		return res;
	}

	/**
	 * Looks up a type by its numeric data item type id.
	 */
	public static SMWPropertyType of(int id) {
		var res = INT_MAP.get(id);
		if(res == null)
			throw new NoSuchElementException("Unknown Semantic MediaWiki type '"+id+"'");
		return res;
	}

	/**
	 * Looks up a type from its JSON representation (either a numeric id or a
	 * string id).
	 */
	public static SMWPropertyType of(@Nullable JsonNode type) {
		if(type == null || type.isNull() || type.isMissingNode())
			throw new IllegalArgumentException("Missing Semantic MediaWiki type");
		if(type.isNumber())
			return of(type.intValue());
		if(type.isString()) {
			var text = type.stringValue().strip();
			try {
				return of(Integer.parseInt(text));
			} catch(NumberFormatException ignored) {
				return of(text);
			}
		}
		throw new IllegalArgumentException("Invalid Semantic MediaWiki type: "+type);
	}

	/**
	 * Converts a serialized data item value to its Java representation.
	 */
	public @Nullable Object convertToJava(Site site, @Nullable JsonNode v) {
		if(v == null || v.isNull() || v.isMissingNode())
			return null;
		return v.isString() ? v.stringValue() : v.toString();
	}
}
