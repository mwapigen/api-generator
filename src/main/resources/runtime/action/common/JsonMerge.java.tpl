package {{PACKAGE}}.action.common;

import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Structural merge for continuation batches (MediaWiki's {@code continue}
 * protocol). Arrays are concatenated, objects are merged recursively, and
 * {@code query.pages} is merged by page id (or title for missing pages) so a
 * generator restart cannot create duplicate page entries.
 */
public final class JsonMerge {

	private JsonMerge() {
	}

	/**
	 * Structurally merges two JSON response batches.
	 */
	public static @Nullable JsonNode merge(@Nullable JsonNode left, @Nullable JsonNode right) {
		if(left == null || left.isNull() || left.isMissingNode())
			return right == null || right.isNull() || right.isMissingNode() ? null : right.deepCopy();
		if(right == null || right.isNull() || right.isMissingNode())
			return left;
		if(left.isObject() && right.isObject())
			return mergeObjects((ObjectNode) left, (ObjectNode) right);
		if(left.isArray() && right.isArray())
			return mergeArrays((ArrayNode) left, (ArrayNode) right);
		return left;
	}

	private static JsonNode mergeObjects(ObjectNode left, ObjectNode right) {
		var result = left.deepCopy();
		for(var e : right.properties()) {
			var key = e.getKey();
			var existing = result.get(key);
			if(existing == null) {
				result.set(key, e.getValue().deepCopy());
			}
			else if("pages".equals(key) && existing.isArray() && e.getValue().isArray()) {
				result.set(key, mergePages((ArrayNode) existing, (ArrayNode) e.getValue()));
			}
			else {
				var merged = merge(existing, e.getValue());
				if(merged != null)
					result.set(key, merged);
			}
		}
		return result;
	}

	private static JsonNode mergeArrays(ArrayNode left, ArrayNode right) {
		var result = left.deepCopy();
		for(var value : right)
			result.add(value.deepCopy());
		return result;
	}

	private static JsonNode mergePages(ArrayNode left, ArrayNode right) {
		var result = left.deepCopy();
		for(var page : right) {
			int index = findPage(result, page);
			if(index < 0)
				result.add(page.deepCopy());
			else {
				var merged = merge(result.get(index), page);
				if(merged != null)
					result.set(index, merged);
			}
		}
		return result;
	}

	private static int findPage(ArrayNode pages, JsonNode page) {
		var id = page.get("pageid");
		if(id != null && !id.isNull() && id.intValue() > 0) {
			for(int i = 0; i < pages.size(); i++) {
				var candidate = pages.get(i).get("pageid");
				if(candidate != null && !candidate.isNull() && candidate.intValue() == id.intValue())
					return i;
			}
			return -1;
		}
		var title = page.get("title");
		if(title == null || title.isNull())
			return -1;
		var ns = page.get("ns");
		for(int i = 0; i < pages.size(); i++) {
			var candidate = pages.get(i);
			var candidateTitle = candidate.get("title");
			if(candidateTitle == null || candidateTitle.isNull())
				continue;
			if(!title.stringValue().equals(candidateTitle.stringValue()))
				continue;
			var candidateNs = candidate.get("ns");
			if(ns == null || candidateNs == null || ns.intValue() == candidateNs.intValue())
				return i;
		}
		return -1;
	}
}
