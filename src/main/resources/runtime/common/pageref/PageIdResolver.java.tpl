package {{PACKAGE}}.common.pageref;

import {{PACKAGE}}.Site;
import org.jspecify.annotations.Nullable;

/**
 * A site-bound resolver for page ids and titles. Implemented by the generated
 * executor, which is created for one {@link Site}; resolution uses the
 * per-site cache owned by that executor. Implementations must be thread-safe.
 */
public interface PageIdResolver {

	/** the site this resolver belongs to */
	public Site getSite();

	/** the id, or null when the page does not exist */
	public @Nullable PageId resolvePageId(@Nullable PageTitle title);

	/** the title, or null when the page does not exist */
	public @Nullable PageTitle resolveTitle(@Nullable PageId pageid);

	/** seeds both directions of the site cache */
	public void cache(PageTitle title, PageId id);
}
