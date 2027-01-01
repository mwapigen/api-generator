package {{PACKAGE}}.common.pageref;

import java.util.Objects;

import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonSerialize;

import {{PACKAGE}}.Site;
import {{PACKAGE}}.common.Interwiki;
import {{PACKAGE}}.common.NS;
import org.jspecify.annotations.Nullable;

/**
 * A parsed MediaWiki page title bound to a specific site. The non-site-specific
 * interwiki, namespace, name and hash live in {@link #getTitle()}.
 */
@JsonDeserialize(as = PageTitleImpl.class)
@JsonSerialize(as = PageTitleImpl.class)
public sealed interface PageTitle extends PageRef, MWTitleLike
		permits PageTitleImpl, PageRefFull {

	/**
	 * Parses a title and binds it to the given site.
	 *
	 * @param site the site the title belongs to
	 * @param title the title text to parse
	 * @return the site-bound title
	 */
	public static PageTitle of(Site site, String title) {
		return PageRef.of(site, title);
	}

	/**
	 * Creates a title in the given namespace and binds it to the given site.
	 *
	 * @param site the site the title belongs to
	 * @param ns the namespace
	 * @param name the title name, optionally including a {@code #fragment}
	 * @return the site-bound title
	 */
	public static PageTitle of(Site site, NS ns, String name) {
		return PageRef.of(site, ns, name);
	}

	/**
	 * Binds an existing site-independent title to the given site.
	 *
	 * @param site the site the title belongs to
	 * @param title the site-independent title
	 * @return the site-bound title
	 */
	public static PageTitle of(Site site, MWTitle title) {
		return PageRef.of(site, title);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Site getSite();

	/**
	 * Returns the site-independent part of this title.
	 *
	 * @return the wrapped title
	 */
	public MWTitle getTitle();

	/** {@inheritDoc} */
	@Override
	public default @Nullable Interwiki getInterwiki() {
		return getTitle().getInterwiki();
	}

	/** {@inheritDoc} */
	@Override
	public default NS getNs() {
		return getTitle().getNs();
	}

	/** {@inheritDoc} */
	@Override
	public default String getName() {
		return getTitle().getName();
	}

	/** {@inheritDoc} */
	@Override
	public default @Nullable String getHash() {
		return getTitle().getHash();
	}

	/** {@inheritDoc} */
	@Override
	public default String toFullTitle() {
		return getTitle().toFullTitle();
	}

	/** {@inheritDoc} */
	@Override
	public default String toWikitextLink(boolean withNamespacePrefix) {
		return getTitle().toWikitextLink(withNamespacePrefix);
	}

	/** {@inheritDoc} */
	@Override
	public default String toLink(Site site) {
		return getTitle().toLink(site);
	}

	/** {@inheritDoc} */
	@Override
	public default String toDisplayName() {
		return getTitle().toDisplayName();
	}

	/**
	 * Returns the canonical page URL for this title on its bound site.
	 *
	 * @return the page URL
	 */
	public default String toLink() {
		return getTitle().toLink(getSite());
	}

	/** {@inheritDoc} */
	@Override
	public PageTitle withoutHash();

	/** {@inheritDoc} */
	@Override
	public PageTitle withNS(NS ns);

	/**
	 * {@inheritDoc}
	 *
	 * <p>When both titles are site-bound, the site is compared before the
	 * natural title order.
	 */
	@Override
	default int compareTo(MWTitleLike o) {
		Objects.requireNonNull(o, "o");
		if(o instanceof PageTitle p) {
			int res = Integer.compare(getSite().ordinal(), p.getSite().ordinal());
			if(res != 0)
				return res;
			return getTitle().compareTo(p.getTitle());
		}
		return getTitle().compareTo(o);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	default MWTitle toMWTitle(PageIdResolver client) {
		Objects.requireNonNull(client, "client");
		return getTitle();
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	default PageTitle toTitle(PageIdResolver client) {
		Objects.requireNonNull(client, "client");
		return this;
	}

	/**
	 * Resolves the page id for this title through the site-bound resolver/cache
	 * and returns a full reference.
	 *
	 * @param client the site-bound resolver/cache
	 * @return the full reference, or {@code null} when the page does not exist
	 */
	@Override
	default @Nullable PageRefFull toId(PageIdResolver client) {
		Objects.requireNonNull(client, "client");
		var pageId = client.resolvePageId(this);
		if(pageId == null)
			return null;
		return PageRef.of(pageId, getTitle());
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	default @Nullable PageRefFull toFull(PageIdResolver client) {
		return toId(client);
	}
}
