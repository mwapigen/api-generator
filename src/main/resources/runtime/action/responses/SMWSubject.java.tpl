package {{PACKAGE}}.action.responses;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;

import {{PACKAGE}}.Site;
import {{PACKAGE}}.common.pageref.PageRef;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;
import tools.jackson.databind.JsonNode;

/**
 * A Semantic MediaWiki subject and its property data. Subobjects declared in
 * the response's {@code sobj} list are inlined as these values instead of
 * leaving references to their subject ids in {@code dataitem} entries.
 */
@Getter
@EqualsAndHashCode
@ToString
public class SMWSubject {

	private final PageRef subject;
	private final List<SMWPropertyData> data;

	public SMWSubject(PageRef subject, List<SMWPropertyData> data) {
		this.subject = Objects.requireNonNull(subject, "subject");
		this.data = List.copyOf(data);
	}

	/**
	 * Deserializes a serialized Semantic Media Wiki subject.
	 */
	public static SMWSubject fromJson(Site site, JsonNode node) {
		var sobj = SmwbrowseResponse.collectSubobjects(node);
		return SmwbrowseResponse.fromSubjectNode(site, node, sobj, new HashSet<>());
	}
}
