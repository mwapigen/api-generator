package {{PACKAGE}}.common.pageref;

import java.util.Objects;

import {{PACKAGE}}.Site;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonSerialize;

/**
 * A site-bound MediaWiki page id.
 *
 * <p>A page id alone identifies a page on one site; use the resolver-aware
 * {@link #toTitle(PageIdResolver)} or {@link #toFull(PageIdResolver)} methods
 * to resolve its title and obtain a {@link PageRefFull}.
 */
@JsonDeserialize(as = PageIdImpl.class)
@JsonSerialize(as = PageIdImpl.class)
public sealed interface PageId extends PageRef
		permits PageIdImpl, PageRefFull {

	/**
	 * {@inheritDoc}
	 */
	@Override
	public Site getSite();

	/**
	 * Returns the positive MediaWiki page id.
	 *
	 * @return the page id
	 */
	public int getId();

	/**
	 * {@inheritDoc}
	 */
	@Override
	default PageId toId(PageIdResolver client) {
		Objects.requireNonNull(client, "client");
		return this;
	}

	/**
	 * Resolves the title for this id through the site-bound resolver/cache and
	 * returns a full reference. Throws when the title cannot be resolved.
	 *
	 * @param client the site-bound resolver/cache
	 * @return the full page reference
	 * @throws IllegalStateException when no title can be resolved for this id
	 */
	@Override
	default PageRefFull toTitle(PageIdResolver client) {
		Objects.requireNonNull(client, "client");
		var title = client.resolveTitle(this);
		if(title == null)
			throw new IllegalStateException("Could not resolve title for page id "+getId()+" on "+getSite());
		return PageRef.of(getSite(), getId(), title);
	}

	/**
	 * {@inheritDoc}
	 */
	@Override
	default PageRefFull toFull(PageIdResolver client) {
		return toTitle(client);
	}
}
