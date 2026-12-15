package online.hegner.mwapigen.apigen.rest;

import java.util.Locale;

public final class RestNaming {

	private static final java.util.Set<String> KEYWORDS = java.util.Set.of(
		"abstract", "assert", "boolean", "break", "byte", "case", "catch", "char",
		"class", "const", "continue", "default", "do", "double", "else", "enum",
		"extends", "final", "finally", "float", "for", "goto", "if", "implements",
		"import", "instanceof", "int", "interface", "long", "native", "new",
		"package", "private", "protected", "public", "return", "short", "static",
		"strictfp", "super", "switch", "synchronized", "this", "throw", "throws",
		"transient", "try", "void", "volatile", "while", "true", "false", "null", "_");

	private RestNaming() {}

	public static String nullableType(String type) {
		if(type.endsWith("[]"))
			return type.substring(0, type.length() - 2) + " @Nullable []";
		return "@Nullable " + type;
	}

	public static String packageSuffix(String moduleId) {
		if(moduleId == null || moduleId.isBlank())
			return "core";
		var parts = moduleId.replace('/', '.').split("\\.");
		var sb = new StringBuilder();
		for(var part : parts) {
			if(part.isBlank())
				continue;
			var cleaned = part.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
			if(cleaned.isEmpty() || Character.isDigit(cleaned.charAt(0)))
				cleaned = "_" + cleaned;
			if(!sb.isEmpty())
				sb.append('.');
			sb.append(cleaned);
		}
		return sb.isEmpty() ? "core" : sb.toString();
	}

	public static String operationId(String operationId, String method, String path) {
		if(operationId != null && !operationId.isBlank())
			return operationId;
		return method.toLowerCase(Locale.ROOT) + path.replaceAll("[^A-Za-z0-9]+", "_");
	}

	public static String operationClassName(String prefix, String operationId) {
		var cleaned = operationId.replaceFirst("(?i)^(get|post|put|patch|delete)V\\d+", "$1");
		return prefix + classify(cleaned, "Operation");
	}

	public static String modelClassName(String prefix, String raw) {
		return prefix + classify(raw, "Model");
	}

	private static String classify(String raw, String fallback) {
		if(raw == null)
			return fallback;
		var cleaned = raw.replaceAll("[^A-Za-z0-9]+", " ").trim();
		if(cleaned.isEmpty())
			return fallback;
		var sb = new StringBuilder();
		for(var part : cleaned.split("\\s+")) {
			if(part.isEmpty())
				continue;
			sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
		}
		if(sb.isEmpty())
			return fallback;
		if(Character.isDigit(sb.charAt(0)))
			sb.insert(0, 'X');
		return sb.toString();
	}

	public static String javaName(String raw) {
		if(raw == null || raw.isBlank())
			return "_value";
		var cleaned = raw.replaceAll("[^A-Za-z0-9]+", " ").trim();
		if(cleaned.isEmpty())
			return "_value";
		var parts = cleaned.split("\\s+");
		var sb = new StringBuilder();
		for(int i = 0; i < parts.length; i++) {
			var part = parts[i];
			if(part.isEmpty())
				continue;
			if(sb.isEmpty()) {
				sb.append(Character.toLowerCase(part.charAt(0))).append(part.substring(1));
			}
			else {
				sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
			}
		}
		var name = sb.toString();
		if(name.isEmpty() || Character.isDigit(name.charAt(0)))
			name = "_" + name;
		if(KEYWORDS.contains(name))
			name = "_" + name;
		return name;
	}

	public static String pascal(String raw) {
		return classify(raw, "Value");
	}

	public static String safeJavadoc(String text) {
		return text == null ? null : text.replace("*/", "* /");
	}
}
