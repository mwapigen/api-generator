package {{PACKAGE}}.common.pageref;

import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonSerialize;

import {{PACKAGE}}.Site;
import {{PACKAGE}}.common.Interwiki;
import {{PACKAGE}}.common.NS;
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
@JsonDeserialize(as = MWTitleImpl.class)
@JsonSerialize(as = MWTitleImpl.class)
public sealed interface MWTitle extends MWRef, Comparable<MWTitle>
		permits MWTitleImpl, PageTitle {

	/**
	 * Parses a title in wiki syntax, including optional interwiki prefix,
	 * namespace prefix and {@code #fragment}. Underscores in the name are
	 * normalized to spaces.
	 *
	 * @param txt the title text to parse
	 * @return the parsed title
	 */
	public static MWTitle of(String txt) {
		return MWTitleImpl.of(txt);
	}

	/**
	 * Creates a title in the given namespace.
	 *
	 * @param ns the namespace
	 * @param title the title text, optionally including a {@code #fragment}
	 * @return the parsed title
	 */
	public static MWTitle of(NS ns, String title) {
		return MWTitleImpl.of(ns, title);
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
		return MWTitleImpl.of(interwiki, ns, name, hash);
	}

	/**
	 * Parses a Semantic MediaWiki object ID of the form
	 * {@code TITLE#NAMESPACE_ID#INTERWIKI#HASH}. The title and hash are stored
	 * in database-key form, with underscores instead of spaces.
	 *
	 * @param semanticId the Semantic MediaWiki object ID
	 * @return the parsed title
	 */
	public static MWTitle fromSemanticId(String semanticId) {
		return MWTitleImpl.fromSemanticId(semanticId);
	}

	/**
	 * Accepts both JSON representations used by MediaWiki: a plain string with
	 * namespace prefix (e.g. {@code "Category:Foo"}) and an object with the
	 * namespace in a separate field (e.g. {@code {"ns":14,"title":"Foo"}}).
	 *
	 * @param item the JSON value to deserialize
	 * @return the parsed title, or {@code null} when the value is absent
	 */
	public static @Nullable MWTitle fromJson(@Nullable JsonNode item) {
		return MWTitleImpl.fromJson(item);
	}

	/**
	 * Returns the interwiki prefix, if any.
	 *
	 * @return the interwiki prefix or {@code null} for a local title
	 */
	public @Nullable Interwiki getInterwiki();

	/**
	 * Returns the namespace of this title.
	 *
	 * @return the namespace
	 */
	public NS getNs();

	/**
	 * Returns the normalized title name without namespace or fragment.
	 *
	 * @return the title name
	 */
	public String getName();

	/**
	 * Returns the fragment (the part after {@code #}), if any.
	 *
	 * @return the fragment or {@code null} when absent
	 */
	public @Nullable String getHash();

	/**
	 * Returns the title in full wiki form, including interwiki and namespace
	 * prefixes and the fragment when present.
	 *
	 * @return the full title text
	 */
	public String toFullTitle();

	/**
	 * Formats this title as a MediaWiki wikitext link.
	 *
	 * @param withNamespacePrefix whether to display the full title as the link
	 *     label instead of just the name
	 * @return the wikitext link, e.g. {@code [[Category:Foo|Foo]]}
	 */
	public String toWikitextLink(boolean withNamespacePrefix);

	/**
	 * Returns the canonical page URL for this title on the given site.
	 *
	 * @param site the site whose base URL should be used
	 * @return the page URL
	 */
	public String toLink(Site site);

	/**
	 * Returns the human-readable display name, stripping a trailing
	 * disambiguation suffix such as {@code " (disambiguation)"}.
	 *
	 * @return the display name
	 */
	public String toDisplayName();

	/**
	 * Returns this title without its fragment.
	 *
	 * @return a title without a hash, or {@code this} when it has none
	 */
	public MWTitle withoutHash();

	/**
	 * Returns a copy of this title in a different namespace.
	 *
	 * @param ns the new namespace
	 * @return a title with the given namespace
	 */
	public MWTitle withNS(NS ns);
}
