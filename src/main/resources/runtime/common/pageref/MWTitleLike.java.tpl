package {{PACKAGE}}.common.pageref;

import {{PACKAGE}}.Site;
import {{PACKAGE}}.common.Interwiki;
import {{PACKAGE}}.common.NS;
import org.jspecify.annotations.Nullable;

/**
 * Common interface for title-like values: a site-independent {@link MWTitle}
 * and a site-bound {@link PageTitle}.
 *
 * <p>Generated request parameters and helper methods that only need title
 * information accept this interface.
 */
public sealed interface MWTitleLike extends MWRef, Comparable<MWTitleLike>
		permits MWTitle, PageTitle {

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
	public MWTitleLike withoutHash();

	/**
	 * Returns a copy of this title in a different namespace.
	 *
	 * @param ns the new namespace
	 * @return a title with the given namespace
	 */
	public MWTitleLike withNS(NS ns);
}
