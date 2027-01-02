package {{PACKAGE}}.action.responses;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.fasterxml.jackson.annotation.JacksonInject;
import com.fasterxml.jackson.annotation.JsonCreator;

import {{PACKAGE}}.Site;
import {{PACKAGE}}.common.AnyJson;
import {{PACKAGE}}.common.ApiResponse;
import {{PACKAGE}}.common.pageref.MWTitle;
import {{PACKAGE}}.common.pageref.PageRef;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/**
 * Result of Semantic MediaWiki's {@code action=smwbrowse}. For
 * {@code browse=subject} this is the serialized subject query; the
 * {@code sobj} subobjects are resolved and inlined wherever a data item
 * references their subject id, and every data item value is converted to its
 * Java representation based on its {@link SMWPropertyType}. For the other
 * browse modes the query value is exposed as {@link #getValue()} because its
 * shape depends on the browse mode.
 *
 * @see <a href="https://www.semantic-mediawiki.org/wiki/Help:API">Help:API</a>
 * @see <a href="https://github.com/SemanticMediaWiki/SemanticMediaWiki/blob/master/src/MediaWiki/Api/Browse/SubjectLookup.php">SubjectLookup.php</a>
 */
@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class SmwbrowseResponse extends AnyJson implements ApiResponse {

	private @Nullable PageRef subject;
	private @Nullable List<SMWPropertyData> data;
	private @Nullable JsonNode value;
	private @Nullable String serializer;
	private @Nullable Integer version;

	/**
	 * Deserializes and normalizes a smwbrowse query result.
	 */
	@JsonCreator
	public static SmwbrowseResponse fromJson(@JacksonInject Site site, @Nullable JsonNode root) {
		var response = new SmwbrowseResponse();
		if(root == null || root.isNull() || root.isMissingNode())
			return response;
		if(!root.isObject()) {
			response.value = root.deepCopy();
			return response;
		}
		if(!root.has("data") && !root.has("subject")) {
			response.value = root.deepCopy();
			return response;
		}
		var sobj = collectSubobjects(root);
		var subjectNode = root.get("subject");
		if(subjectNode != null && !subjectNode.isNull()) {
			if(!subjectNode.isString())
				throw new IllegalArgumentException("Invalid Semantic MediaWiki subject: "+subjectNode);
			response.subject = parsePage(site, subjectNode.stringValue());
		}
		var dataNode = root.get("data");
		if(dataNode != null && !dataNode.isNull())
			response.data = parsePropertyData(site, dataNode, sobj, new HashSet<>());
		var serializerNode = root.get("serializer");
		if(serializerNode != null && serializerNode.isString())
			response.serializer = serializerNode.stringValue();
		var versionNode = root.get("version");
		if(versionNode != null && versionNode.isNumber())
			response.version = versionNode.intValue();
		return response;
	}

	private static PageRef parsePage(Site site, String semanticId) {
		return PageRef.of(site, MWTitle.fromSemanticId(semanticId));
	}

	static Map<String, JsonNode> collectSubobjects(JsonNode root) {
		var map = new LinkedHashMap<String, JsonNode>();
		var stack = new ArrayDeque<JsonNode>();
		stack.push(root);
		while(!stack.isEmpty()) {
			var node = stack.pop();
			if(!node.isObject())
				continue;
			var sobjNode = node.get("sobj");
			if(sobjNode == null || !sobjNode.isArray())
				continue;
			for(var sobj : sobjNode) {
				if(!sobj.isObject())
					continue;
				var subjectNode = sobj.get("subject");
				if(subjectNode == null || !subjectNode.isString())
					continue;
				map.put(subjectNode.stringValue(), sobj);
				stack.push(sobj);
			}
		}
		return map;
	}

	static SMWSubject fromSubjectNode(Site site, JsonNode node,
			Map<String, JsonNode> sobj, Set<String> resolving) {
		Objects.requireNonNull(site, "site");
		var subjectNode = node.get("subject");
		if(subjectNode == null || !subjectNode.isString())
			throw new IllegalArgumentException("Invalid Semantic MediaWiki subobject: "+node);
		var subject = parsePage(site, subjectNode.stringValue());
		var dataNode = node.get("data");
		var data = dataNode == null || dataNode.isNull()
			? List.<SMWPropertyData>of()
			: parsePropertyData(site, dataNode, sobj, resolving);
		return new SMWSubject(subject, data);
	}



	private static List<SMWPropertyData> parsePropertyData(Site site, JsonNode array,
			Map<String, JsonNode> sobj, Set<String> resolving) {
		if(!array.isArray())
			throw new IllegalArgumentException("Invalid Semantic MediaWiki property data: "+array);
		var result = new ArrayList<SMWPropertyData>();
		for(var property : array) {
			if(!property.isObject())
				throw new IllegalArgumentException("Invalid Semantic MediaWiki property entry: "+property);
			var propertyNode = property.get("property");
			if(propertyNode == null || !propertyNode.isString())
				throw new IllegalArgumentException("Missing Semantic MediaWiki property name: "+property);
			var itemsNode = property.get("dataitem");
			var items = new ArrayList<SMWDataItem>();
			if(itemsNode != null && !itemsNode.isNull()) {
				if(!itemsNode.isArray())
					throw new IllegalArgumentException("Invalid Semantic MediaWiki data items: "+itemsNode);
				for(var item : itemsNode)
					items.add(parseDataItem(site, item, sobj, resolving));
			}
			var directionNode = property.get("direction");
			var direction = directionNode == null || directionNode.isNull()
				? SMWPropertyData.Direction.DIRECT
				: SMWPropertyData.Direction.fromJson(directionNode.stringValue());
			result.add(new SMWPropertyData(propertyNode.stringValue(), items, direction));
		}
		return result;
	}

	private static SMWDataItem parseDataItem(Site site, JsonNode node,
			Map<String, JsonNode> sobj, Set<String> resolving) {
		if(!node.isObject())
			throw new IllegalArgumentException("Invalid Semantic Media Wiki data item: "+node);
		var type = SMWPropertyType.of(node.get("type"));
		var itemNode = node.get("item");
		Object value = null;
		if(itemNode != null && !itemNode.isNull() && !itemNode.isMissingNode()) {
			if(type == SMWPropertyType.PAGE && itemNode.isString()) {
				var key = itemNode.stringValue();
				var subobject = sobj.get(key);
				if(subobject == null)
					value = type.convertToJava(site, itemNode);
				else if(!resolving.add(key))
					value = type.convertToJava(site, itemNode);
				else {
					try {
						value = fromSubjectNode(site, subobject, sobj, resolving);
					} finally {
						resolving.remove(key);
					}
				}
			}
			else if(type == SMWPropertyType.PAGE && itemNode.isObject()) {
				value = fromSubjectNode(site, itemNode, sobj, resolving);
			}
			else {
				value = type.convertToJava(site, itemNode);
			}
		}
		return new SMWDataItem(type, value);
	}
}
