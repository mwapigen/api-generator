package {{PACKAGE}}.common;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Objects;

import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

@Getter
@EqualsAndHashCode
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public class {{PREFIX}}PageTitle implements Comparable<{{PREFIX}}PageTitle> {
	private final @Nullable {{PREFIX}}Interwiki interwiki;
	private final {{PREFIX}}NS ns;
	private final String name;
	private final @Nullable String hash;

	public static {{PREFIX}}PageTitle of(JsonNode item) {
		var txt = item.stringValue();
		return of(txt);
	}

	@JsonCreator
	public static {{PREFIX}}PageTitle of(String txt) {
		//typical wiki form
		{{PREFIX}}NS ns = {{PREFIX}}NS.MAIN;
		String name = Objects.requireNonNull(txt, "txt").strip();
		String hash = null;
		{{PREFIX}}Interwiki interwiki = null;

		int ind = name.indexOf(':');
		if(ind != -1) {
			interwiki = {{PREFIX}}Interwiki.fromPrefixOrNull(name.substring(0, ind));
			if(interwiki != null) {
				name = name.substring(ind+1);
				ind = name.indexOf(':');
			}
		}
		if(ind != -1) {
			var potNs = {{PREFIX}}NS.fromNameOrNull(name.substring(0, ind));
			if(potNs != null) {
				name = name.substring(ind+1);
				ns = potNs;
			}
		}
		ind = name.indexOf('#');
		if(ind != -1) {
			hash = name.substring(ind+1).strip();
			name = name.substring(0, ind);
		}
		return new {{PREFIX}}PageTitle(interwiki, ns, normalizeName(name), hash);
	}

	public static {{PREFIX}}PageTitle of({{PREFIX}}NS ns, String title) {
		Objects.requireNonNull(ns, "ns");
		var text = Objects.requireNonNull(title, "title");
		String hash = null;
		int ind = text.indexOf('#');
		if(ind != -1) {
			hash = text.substring(ind+1).strip();
			text = text.substring(0, ind);
		}
		return new {{PREFIX}}PageTitle(null, ns, normalizeName(text), hash);
	}

	private static String normalizeName(String name) {
		return name.replace('_', ' ').strip();
	}

	@JsonValue
	public String toFullTitle() {
		var sb = new StringBuilder();
		if(interwiki!=null) sb.append(interwiki.getPrefix()).append(":");
		sb.append(ns.getPrefix()).append(name);
		if(hash!=null) sb.append("#").append(hash);
		return sb.toString();
	}

	@Override
	public String toString() {
		return toFullTitle();
	}

	public String toWikitextLink(boolean withNamespacePrefix) {
		var sb = new StringBuilder()
				.append("[[");
		if(ns=={{PREFIX}}NS.CATEGORY)
			sb.append(":"); //for Category links
		sb.append(this.toFullTitle());
		if(!withNamespacePrefix) {
			sb.append("|");
			sb.append(name);
		}
		sb.append("]]");
		return sb.toString();
	}

	@Override
	public int compareTo({{PREFIX}}PageTitle o) {
		int res = compareInterwiki(interwiki, o.interwiki);
		if(res != 0) return res;
		res = ns.compareTo(o.ns);
		if(res != 0) return res;
		res = name.compareTo(o.name);
		if(res != 0) return res;

		if(hash == null) {
			if(o.hash == null)
				return 0;
			else
				return -1;
		}
		else {
			if(o.hash == null)
				return 1;
			else
				return hash.compareTo(o.hash);
		}
	}

	private static int compareInterwiki(@Nullable {{PREFIX}}Interwiki a, @Nullable {{PREFIX}}Interwiki b) {
		if(a == b)
			return 0;
		if(a == null)
			return -1;
		if(b == null)
			return 1;
		return a.getPrefix().compareTo(b.getPrefix());
	}

	public {{PREFIX}}PageTitle withoutHash() {
		if(hash == null) return this;
		return new {{PREFIX}}PageTitle(interwiki, ns, name, null);
	}

}
