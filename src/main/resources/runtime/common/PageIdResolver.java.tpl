package {{PACKAGE}}.common;

import {{PACKAGE}}.{{PREFIX}}Site;
import org.jspecify.annotations.Nullable;

/**
 * A site-bound resolver for page ids and titles. Implemented by the generated
 * executor, which is created for one {@link {{PREFIX}}Site}; a
 * {@link {{PREFIX}}PageRef} therefore only needs to hold the resolver.
 * Implementations must be thread-safe; resolution may be requested from
 * multiple threads at once.
 */
public interface {{PREFIX}}PageIdResolver {

	/** the site this resolver belongs to */
	public {{PREFIX}}Site getSite();

	/** the id, or null when the page does not exist */
	public @Nullable Integer resolvePageId(@Nullable {{PREFIX}}PageTitle title);

	/** the title, or null when the page does not exist */
	public @Nullable {{PREFIX}}PageTitle resolveTitle(int pageid);

	/** seeds both directions of the site cache */
	public void cache({{PREFIX}}PageTitle title, int id);

	public default @Nullable {{PREFIX}}PageRef createPageRef(@Nullable Integer pageid, @Nullable String title) {
		return {{PREFIX}}PageRef.create(this, pageid, title == null ? null : {{PREFIX}}PageTitle.of(title));
	}

	public default @Nullable {{PREFIX}}PageRef createPageRef(@Nullable Integer pageid, @Nullable {{PREFIX}}PageTitle title) {
		return {{PREFIX}}PageRef.create(this, pageid, title);
	}

	public default @Nullable {{PREFIX}}PageRef createPageRef(@Nullable String title) {
		return {{PREFIX}}PageRef.create(this, null, title == null ? null : {{PREFIX}}PageTitle.of(title));
	}

	public default @Nullable {{PREFIX}}PageRef createPageRef(int pageid) {
		return {{PREFIX}}PageRef.create(this, pageid, null);
	}

	public default @Nullable {{PREFIX}}PageRef createPageRef(@Nullable {{PREFIX}}PageTitle title) {
		return {{PREFIX}}PageRef.create(this, null, title);
	}

	public default @Nullable {{PREFIX}}PageRef createPageRef({{PREFIX}}NS ns, @Nullable String name) {
		if(name == null)
			return null;
		return {{PREFIX}}PageRef.create(this, null, {{PREFIX}}PageTitle.of(ns, name));
	}
}
