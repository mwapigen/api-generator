package online.hegner.mwapigen.apigen.rest;

import lombok.Getter;

@Getter
public class RestResponse {

	public enum Kind { VOID, TEXT, BINARY, JSON_OBJECT, JSON_ARRAY, JSON_PRIMITIVE, JSON_NODE }

	private final Kind kind;
	private final String javaType;
	private final String contentType;

	public RestResponse(Kind kind, String javaType, String contentType) {
		this.kind = kind;
		this.javaType = javaType;
		this.contentType = contentType;
	}

	public String getNullableJavaType() {
		return RestNaming.nullableType(javaType);
	}

	public boolean isJsonObject() { return kind == Kind.JSON_OBJECT; }
	public boolean isJsonArray() { return kind == Kind.JSON_ARRAY; }
	public boolean isJsonPrimitive() { return kind == Kind.JSON_PRIMITIVE; }
	public boolean isJsonNode() { return kind == Kind.JSON_NODE; }
	public boolean isText() { return kind == Kind.TEXT; }
	public boolean isBinary() { return kind == Kind.BINARY; }
	public boolean isVoid() { return kind == Kind.VOID; }
}
