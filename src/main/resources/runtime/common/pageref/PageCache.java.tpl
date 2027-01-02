package {{PACKAGE}}.common.pageref;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

/**
 * Bounded, thread-safe cache for the two directions of page resolution
 * ({@code title -> id} and {@code id -> title}).
 *
 * <p>Each executor owns one cache. The default lifetime and size can be
 * overridden by constructing a cache with {@link #PageCache(Duration, int)}
 * and passing it to the executor/client constructors. A zero or negative
 * lifetime disables time-based expiry; a size of zero disables caching.
 */
public class PageCache {

	/**
	 * Default maximum cache entry lifetime.
	 */
	public static final Duration DEFAULT_MAX_LIFETIME = Duration.ofHours(1);
	/**
	 * Default maximum number of cache entries.
	 */
	public static final int DEFAULT_MAX_SIZE = 10_000;

	private final Duration maxLifetime;
	private final long maxLifetimeNanos;
	private final int maxSize;

	private final Object lock = new Object();
	private final LinkedHashMap<PageTitle, Entry<PageId>> pageIds =
		new LinkedHashMap<>(16, 0.75f, true);
	private final LinkedHashMap<PageId, Entry<PageTitle>> titles =
		new LinkedHashMap<>(16, 0.75f, true);
	private final LinkedHashMap<Object, DisplayTitleEntry> displayTitles =
		new LinkedHashMap<>(16, 0.75f, true);

	/**
	 * Creates a page cache.
	 */
	public PageCache() {
		this(DEFAULT_MAX_LIFETIME, DEFAULT_MAX_SIZE);
	}

	/**
	 * Creates a page cache.
	 */
	public PageCache(Duration maxLifetime, int maxSize) {
		this.maxLifetime = Objects.requireNonNull(maxLifetime, "maxLifetime");
		if(maxSize < 0)
			throw new IllegalArgumentException("maxSize must be >= 0");
		this.maxLifetimeNanos = maxLifetime.isZero() || maxLifetime.isNegative()
			? 0L
			: maxLifetime.toNanos();
		this.maxSize = maxSize;
	}

	/**
	 * Returns the cached page id for the given title, or null.
	 */
	public @Nullable PageId getPageId(PageTitle title) {
		var key = normalize(title);
		synchronized(lock) {
			evictExpired();
			var entry = pageIds.get(key);
			if(entry == null)
				return null;
			titles.get(entry.value());
			return entry.value();
		}
	}

	/**
	 * Returns the cached title for the given page id, or null.
	 */
	public @Nullable PageTitle getTitle(PageId id) {
		Objects.requireNonNull(id, "id");
		synchronized(lock) {
			evictExpired();
			var entry = titles.get(id);
			if(entry == null)
				return null;
			pageIds.get(entry.value());
			return entry.value();
		}
	}

	/**
	 * Stores a title/id mapping in both cache directions.
	 */
	public void put(PageTitle title, PageId id) {
		var key = normalize(title);
		Objects.requireNonNull(id, "id");
		if(maxSize == 0)
			return;
		synchronized(lock) {
			evictExpired();
			long expiresAt = maxLifetimeNanos == 0L
				? Long.MAX_VALUE
				: System.nanoTime() + maxLifetimeNanos;
			// Drop stale reverse mappings so both directions stay consistent
			// and neither map can grow past maxSize.
			var previousId = pageIds.get(key);
			if(previousId != null && !previousId.value().equals(id))
				removeTitleMapping(previousId.value(), key);
			var previousTitle = titles.get(id);
			if(previousTitle != null && !key.equals(previousTitle.value()))
				removeIdMapping(previousTitle.value(), id);
			pageIds.put(key, new Entry<>(id, expiresAt));
			titles.put(id, new Entry<>(key, expiresAt));
			trim();
		}
	}

	/**
	 * Normalizes a title reference to its site-bound title value so that
	 * lookups and cache entries agree on identity even for full references.
	 */
	private static PageTitle normalize(PageTitle title) {
		Objects.requireNonNull(title, "title");
		return PageRef.of(title.getSite(), title.getTitle());
	}

	/**
	 * Returns true when a display title (possibly {@code null} for a missing
	 * page) is cached for the given title.
	 */
	public boolean hasDisplayTitle(PageTitle title) {
		var key = displayTitleTitleKey(title);
		synchronized(lock) {
			evictExpired();
			return displayTitles.containsKey(key);
		}
	}

	/**
	 * Returns the cached display title for the given title, or null. Use
	 * {@link #hasDisplayTitle(PageTitle)} to distinguish a missing page from
	 * an uncached entry.
	 */
	public @Nullable String getDisplayTitle(PageTitle title) {
		var key = displayTitleTitleKey(title);
		synchronized(lock) {
			evictExpired();
			var entry = displayTitles.get(key);
			return entry == null ? null : entry.value();
		}
	}

	/**
	 * Stores the display title (or {@code null} for a missing page) for a title.
	 */
	public void putDisplayTitle(PageTitle title, @Nullable String displayTitle) {
		putDisplayTitle(displayTitleTitleKey(title), displayTitle);
	}

	/**
	 * Returns true when a display title (possibly {@code null} for a missing
	 * page) is cached for the given page id.
	 */
	public boolean hasDisplayTitle(PageId id) {
		var key = displayTitleIdKey(id);
		synchronized(lock) {
			evictExpired();
			return displayTitles.containsKey(key);
		}
	}

	/**
	 * Returns the cached display title for the given page id, or null. Use
	 * {@link #hasDisplayTitle(PageId)} to distinguish a missing page from an
	 * uncached entry.
	 */
	public @Nullable String getDisplayTitle(PageId id) {
		var key = displayTitleIdKey(id);
		synchronized(lock) {
			evictExpired();
			var entry = displayTitles.get(key);
			return entry == null ? null : entry.value();
		}
	}

	/**
	 * Stores the display title (or {@code null} for a missing page) for a page id.
	 */
	public void putDisplayTitle(PageId id, @Nullable String displayTitle) {
		putDisplayTitle(displayTitleIdKey(id), displayTitle);
	}

	private static PageTitle displayTitleTitleKey(PageTitle title) {
		Objects.requireNonNull(title, "title");
		return PageRef.of(title.getSite(), title.getTitle().withoutHash());
	}

	private static PageId displayTitleIdKey(PageId id) {
		Objects.requireNonNull(id, "id");
		return PageRef.of(id.getSite(), id.getId());
	}

	private void putDisplayTitle(Object key, @Nullable String displayTitle) {
		if(maxSize == 0)
			return;
		synchronized(lock) {
			evictExpired();
			long expiresAt = maxLifetimeNanos == 0L
				? Long.MAX_VALUE
				: System.nanoTime() + maxLifetimeNanos;
			displayTitles.put(key, new DisplayTitleEntry(displayTitle, expiresAt));
			trimDisplayTitles();
		}
	}

	/**
	 * Removes all cached mappings.
	 */
	public void clear() {
		synchronized(lock) {
			pageIds.clear();
			titles.clear();
			displayTitles.clear();
		}
	}

	/** current number of cached page mappings (after dropping expired entries) */
	public int size() {
		synchronized(lock) {
			evictExpired();
			return pageIds.size();
		}
	}

	/**
	 * Returns the maximum lifetime of cache entries.
	 */
	public Duration getMaxLifetime() {
		return maxLifetime;
	}

	/**
	 * Returns the maximum number of cached mappings.
	 */
	public int getMaxSize() {
		return maxSize;
	}

	private void evictExpired() {
		if(maxLifetimeNanos == 0L)
			return;
		long now = System.nanoTime();
		var idIt = pageIds.entrySet().iterator();
		while(idIt.hasNext()) {
			var entry = idIt.next();
			if(entry.getValue().expiresAt() - now <= 0) {
				idIt.remove();
				removeTitleMapping(entry.getValue().value(), entry.getKey());
			}
		}
		var titleIt = titles.entrySet().iterator();
		while(titleIt.hasNext()) {
			var entry = titleIt.next();
			if(entry.getValue().expiresAt() - now <= 0) {
				titleIt.remove();
				removeIdMapping(entry.getValue().value(), entry.getKey());
			}
		}
		var displayTitleIt = displayTitles.entrySet().iterator();
		while(displayTitleIt.hasNext()) {
			var entry = displayTitleIt.next();
			if(entry.getValue().expiresAt() - now <= 0)
				displayTitleIt.remove();
		}
	}

	private void removeTitleMapping(PageId id, PageTitle expectedTitle) {
		var reverse = titles.get(id);
		if(reverse != null && expectedTitle.equals(reverse.value()))
			titles.remove(id);
	}

	private void removeIdMapping(PageTitle title, PageId expectedId) {
		var reverse = pageIds.get(title);
		if(reverse != null && reverse.value().equals(expectedId))
			pageIds.remove(title);
	}

	private void trim() {
		while(pageIds.size() > maxSize) {
			var it = pageIds.entrySet().iterator();
			var eldest = it.next();
			it.remove();
			removeTitleMapping(eldest.getValue().value(), eldest.getKey());
		}
	}

	private void trimDisplayTitles() {
		while(displayTitles.size() > maxSize) {
			var it = displayTitles.entrySet().iterator();
			it.next();
			it.remove();
		}
	}

	private record Entry<T>(T value, long expiresAt) {}

	private record DisplayTitleEntry(@Nullable String value, long expiresAt) {}
}
