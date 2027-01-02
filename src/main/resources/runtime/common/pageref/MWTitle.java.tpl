package {{PACKAGE}}.common.pageref;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import org.apache.commons.lang3.StringUtils;

import {{PACKAGE}}.Site;
import {{PACKAGE}}.common.Interwiki;
import {{PACKAGE}}.common.NS;
import lombok.NonNull;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/**
 * A parsed, site-independent MediaWiki page title consisting of an optional
 * interwiki prefix, a namespace, a name and an optional fragment ({@code hash}).
 *
 * <p>Use {@link PageTitle} for a title bound to a specific {@code Site}.
 * Titles are naturally ordered by interwiki prefix, namespace id, name
 * (case-insensitively on the first character) and fragment.
 */
public final class MWTitle implements MWTitleLike {

	private final @Nullable Interwiki interwiki;
	private final @NonNull NS ns;
	private final @NonNull String name;
	private final @Nullable String hash;

	private MWTitle(@Nullable Interwiki interwiki, @NonNull NS ns,
			@NonNull String name, @Nullable String hash) {
		this.interwiki = interwiki;
		this.ns = ns;
		this.name = name;
		this.hash = hash;
	}

	/**
	 * Parses a title in wiki syntax, including optional interwiki prefix,
	 * namespace prefix and {@code #fragment}. Underscores in the name are
	 * normalized to spaces.
	 *
	 * <p>If the text contains exactly three {@code #} characters, it is parsed
	 * as a Semantic MediaWiki object ID via {@link #fromSemanticId(String)}.
	 *
	 * @param txt the title text to parse
	 * @return the parsed title
	 */
	public static MWTitle of(String txt) {
		// typical wiki form
		NS ns = NS.MAIN;
		String name = Objects.requireNonNull(txt, "txt").strip();
		int hashCount = StringUtils.countMatches(name, '#');
		if(hashCount == 3)
			return fromSemanticId(name);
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
			hash = name.substring(ind+1).strip();
			name = name.substring(0, ind);
		}
		return new MWTitle(interwiki, ns, normalizeName(name), hash);
	}

	/**
	 * Creates a title in the given namespace.
	 *
	 * @param ns the namespace
	 * @param title the title text, optionally including a {@code #fragment}
	 * @return the parsed title
	 */
	public static MWTitle of(NS ns, String title) {
		Objects.requireNonNull(ns, "ns");
		var text = Objects.requireNonNull(title, "title");
		String hash = null;
		int ind = text.indexOf('#');
		if(ind != -1) {
			hash = text.substring(ind+1).strip();
			text = text.substring(0, ind);
		}
		return new MWTitle(null, ns, normalizeName(text), hash);
	}

	/**
	 * Creates a title from its parsed components.
	 *
	 * @param interwiki the interwiki prefix, or {@code null} for a local title
	 * @param ns the namespace
	 * @param name the title name
	 * @param hash the fragment, or {@code null} when absent
	 * @return the created title
	 */
	public static MWTitle of(@Nullable Interwiki interwiki, NS ns, String name,
			@Nullable String hash) {
		Objects.requireNonNull(ns, "ns");
		Objects.requireNonNull(name, "name");
		return new MWTitle(interwiki, ns, normalizeName(name), hash);
	}

	/**
	 * Parses a Semantic MediaWiki object ID of the form
	 * {@code TITLE#NAMESPACE_ID#INTERWIKI#HASH} (see {@code SMW\HashBuilder}).
	 * The title and hash use database-key underscores, which are normalized to
	 * spaces in the title name.
	 *
	 * @param semanticId the Semantic MediaWiki object ID
	 * @return the parsed title
	 */
	public static MWTitle fromSemanticId(String semanticId) {
		var id = Objects.requireNonNull(semanticId, "semanticId");
		var parts = StringUtils.splitPreserveAllTokens(id, "#", 4);
		if(parts.length != 4)
			throw new IllegalArgumentException("Invalid semantic ID: "+id);
		NS ns;
		try {
			ns = NS.fromId(Integer.parseInt(parts[1].strip()));
		} catch(NumberFormatException e) {
			throw new IllegalArgumentException("Invalid namespace id in semantic ID: "+id, e);
		}
		var interwikiPrefix = parts[2].strip();
		var interwiki = interwikiPrefix.isEmpty() ? null : Interwiki.fromPrefix(interwikiPrefix);
		var hash = parts[3].strip();
		return of(interwiki, ns, parts[0], hash.isEmpty() ? null : hash);
	}

	/**
	 * Accepts both JSON representations used by MediaWiki: a plain string with
	 * namespace prefix (e.g. {@code "Category:Foo"}) and an object with the
	 * namespace in a separate field (e.g. {@code {"ns":14,"title":"Foo"}}).
	 *
	 * @param item the JSON value to deserialize
	 * @return the parsed title, or {@code null} when the value is absent
	 */
	@JsonCreator
	public static @Nullable MWTitle fromJson(@Nullable JsonNode item) {
		if(item == null || item.isNull() || item.isMissingNode())
			return null;
		if(item.isString())
			return of(item.stringValue());
		if(!item.isObject())
			throw new IllegalArgumentException("Invalid page title JSON: "+item);

		JsonNode titleNode = item.has("title") ? item.get("title") : item.get("name");
		if(titleNode == null || titleNode.isNull())
			return null;
		String text = titleNode.stringValue();
		JsonNode nsNode = item.has("ns") ? item.get("ns") : item.get("namespace");
		NS explicitNs = nsNode == null || nsNode.isNull() ? null : parseNamespace(nsNode);
		JsonNode hashNode = item.get("hash");
		if(hashNode != null && !hashNode.isNull() && text.indexOf('#') == -1)
			text = text + "#" + hashNode.stringValue();
		JsonNode iwNode = item.get("interwiki");
		if(iwNode != null && !iwNode.isNull() && text.indexOf(':') == -1)
			text = iwNode.stringValue() + ":" + text;
		if(explicitNs == null)
			return of(text);
		var parsed = of(text);
		// If the title string already carries a namespace or interwiki prefix,
		// keep it; otherwise apply the separate namespace field.
		if(parsed.ns != NS.MAIN || parsed.interwiki != null)
			return parsed;
		return of(explicitNs, text);
	}

	private static NS parseNamespace(@NonNull JsonNode node) {
		if(node.isNumber())
			return NS.fromId(node.intValue());
		var text = node.stringValue().strip();
		if(!text.isEmpty()) {
			try {
				return NS.fromId(Integer.parseInt(text));
			} catch(NumberFormatException e) {
				// not a numeric namespace id; try its name below
			}
		}
		var name = text.endsWith(":") ? text.substring(0, text.length()-1) : text;
		var ns = NS.fromNameOrNull(name);
		if(ns == null)
			throw new IllegalArgumentException("Unknown namespace: "+node.stringValue());
		return ns;
	}

	private static String normalizeName(String name) {
		return name.replace('_', ' ').strip();
	}

	/** {@inheritDoc} */
	@Override
	@JsonValue
	public String toFullTitle() {
		var sb = new StringBuilder();
		if(interwiki != null)
			sb.append(interwiki.getPrefix()).append(":");
		sb.append(ns.getPrefix()).append(name);
		if(hash != null)
			sb.append("#").append(hash);
		return sb.toString();
	}

	/** {@inheritDoc} */
	@Override
	public String toString() {
		return toFullTitle();
	}

	/** {@inheritDoc} */
	@Override
	public String toWikitextLink(boolean withNamespacePrefix) {
		var sb = new StringBuilder()
				.append("[[");
		if(ns == NS.CATEGORY)
			sb.append(":"); // for Category links
		sb.append(this.toFullTitle());
		if(!withNamespacePrefix) {
			sb.append("|");
			sb.append(name);
		}
		sb.append("]]");
		return sb.toString();
	}

	/** {@inheritDoc} */
	@Override
	public String toLink(Site site) {
		Objects.requireNonNull(site, "site");
		return site.getBaseURL()
				+"/wiki/"
				+URLEncoder.encode(toFullTitle().replace(' ', '_'), StandardCharsets.UTF_8)
					.replace("%3A", ":");
	}

	/** {@inheritDoc} */
	@Override
	public String toDisplayName() {
		if(name.contains("(")) {
			return name.replaceFirst(" *\\(.*", "");
		}
		return name;
	}

	/** {@inheritDoc} */
	@Override
	public @Nullable Interwiki getInterwiki() {
		return interwiki;
	}

	/** {@inheritDoc} */
	@Override
	public NS getNs() {
		return ns;
	}

	/** {@inheritDoc} */
	@Override
	public String getName() {
		return name;
	}

	/** {@inheritDoc} */
	@Override
	public @Nullable String getHash() {
		return hash;
	}

	/** {@inheritDoc} */
	@Override
	public MWTitle withoutHash() {
		if(hash == null)
			return this;
		return new MWTitle(interwiki, ns, name, null);
	}

	/** {@inheritDoc} */
	@Override
	public MWTitle withNS(NS ns) {
		return new MWTitle(interwiki, ns, name, hash);
	}

	/** {@inheritDoc} */
	@Override
	public MWTitle toMWTitle(PageIdResolver client) {
		Objects.requireNonNull(client, "client");
		return this;
	}

	/** compares by interwiki, namespace id, then title with the first character case-insensitive */
	@Override
	public int compareTo(MWTitleLike o) {
		Objects.requireNonNull(o, "o");
		var oInterwiki = o.getInterwiki();
		var aIw = interwiki == null ? "" : interwiki.getPrefix();
		var bIw = oInterwiki == null ? "" : oInterwiki.getPrefix();
		int res = aIw.compareTo(bIw);
		if(res != 0)
			return res;
		res = Integer.compare(ns.getId(), o.getNs().getId());
		if(res != 0)
			return res;
		var a = name;
		var b = o.getName();
		if(a.isEmpty() || b.isEmpty()) {
			res = a.compareTo(b);
		}
		else {
			res = Character.compare(Character.toLowerCase(a.charAt(0)), Character.toLowerCase(b.charAt(0)));
			if(res == 0)
				res = a.substring(1).compareTo(b.substring(1));
		}
		if(res != 0)
			return res;
		var aHash = hash == null ? "" : hash;
		var oHash = o.getHash();
		var bHash = oHash == null ? "" : oHash;
		return aHash.compareTo(bHash);
	}

	/** {@inheritDoc} */
	@Override
	public boolean equals(@Nullable Object obj) {
		if(this == obj)
			return true;
		if(obj instanceof PageTitle)
			return false;
		if(!(obj instanceof MWTitle p))
			return false;
		return interwiki == p.getInterwiki() && ns == p.getNs()
			&& name.equals(p.getName()) && Objects.equals(hash, p.getHash());
	}

	/** {@inheritDoc} */
	@Override
	public int hashCode() {
		return Objects.hash(interwiki, ns, name, hash);
	}
}
