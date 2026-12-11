package {{PACKAGE}}.api.model;

import org.apache.commons.lang3.StringUtils;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import {{PACKAGE}}.api.generated.params.Interwiki;
import {{PACKAGE}}.api.generated.params.NS;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import tools.jackson.databind.JsonNode;

@Getter
@EqualsAndHashCode
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public class PageTitle implements Comparable<PageTitle>, ContainsPageRef {
	private final Interwiki interwiki;
	private final NS ns;
	private final String name;
	private final String hash;

	public static PageTitle of(JsonNode item) {
		var txt = item.stringValue();
		return of(txt);
	}

	@JsonCreator
	public static PageTitle of(String txt) {
		//typical wiki form
		NS ns = NS.MAIN;
		String name = txt;
		String hash = null;
		Interwiki interwiki = null;

		int ind = name.indexOf(':');
		if(ind != -1) {
			interwiki = Interwiki.fromPrefixOrNull(name.substring(0, ind));
			if(interwiki != null) {
				name = name.substring(ind+1);
				ind = name.indexOf(':');
			}
		}
		if(ind != -1) {
			var potNs = NS.fromNameOrNull(name.substring(0, ind));
			if(potNs != null) {
				name = name.substring(ind+1);
				ns = potNs;
			}
		}
		ind = name.indexOf('#');
		if(ind != -1) {
			hash = name.substring(ind+1);
			name = name.substring(0, ind);
		}
		return new PageTitle(interwiki, ns, name, hash);
	}

	public static PageTitle of(NS ns, String title) {
		return new PageTitle(null, ns, title.replace('_', ' '), null);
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
		if(ns==NS.CATEGORY)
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
	public int compareTo(PageTitle o) {
		int res = ns.compareTo(o.ns);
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

	public PageTitle withoutHash() {
		if(hash == null) return this;
		return new PageTitle(interwiki, ns, name, null);
	}

	@Override
	public PageRef toPageRef() {
		return PageRef.of(this);
	}

	@Override
	public PageTitle toPageTitle() {
		return this;
	}
}
