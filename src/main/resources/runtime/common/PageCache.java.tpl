package {{PACKAGE}}.common;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

/**
 * Bounded, thread-safe cache for the two directions of page resolution
 * ({@code title -> id} and {@code id -> title}).
 *
 * <p>Each executor owns one cache. The default lifetime and size can be
 * overridden by constructing a cache with {@link #{{PREFIX}}PageCache(Duration, int)}
 * and passing it to the executor/client constructors. A zero or negative
 * lifetime disables time-based expiry; a size of zero disables caching.
 */
public class {{PREFIX}}PageCache {

	public static final Duration DEFAULT_MAX_LIFETIME = Duration.ofHours(1);
	public static final int DEFAULT_MAX_SIZE = 10_000;

	private final Duration maxLifetime;
	private final long maxLifetimeNanos;
	private final int maxSize;

	private final Object lock = new Object();
	private final LinkedHashMap<{{PREFIX}}PageTitle, Entry<Integer>> pageIds =
		new LinkedHashMap<>(16, 0.75f, true);
	private final LinkedHashMap<Integer, Entry<{{PREFIX}}PageTitle>> titles =
		new LinkedHashMap<>(16, 0.75f, true);

	public {{PREFIX}}PageCache() {
		this(DEFAULT_MAX_LIFETIME, DEFAULT_MAX_SIZE);
	}

	public {{PREFIX}}PageCache(Duration maxLifetime, int maxSize) {
		this.maxLifetime = Objects.requireNonNull(maxLifetime, "maxLifetime");
		if(maxSize < 0)
			throw new IllegalArgumentException("maxSize must be >= 0");
		this.maxLifetimeNanos = maxLifetime.isZero() || maxLifetime.isNegative()
			? 0L
			: maxLifetime.toNanos();
		this.maxSize = maxSize;
	}

	public @Nullable Integer getPageId({{PREFIX}}PageTitle title) {
		Objects.requireNonNull(title, "title");
		synchronized(lock) {
			evictExpired();
			var entry = pageIds.get(title);
			if(entry == null)
				return null;
			titles.get(entry.value());
			return entry.value();
		}
	}

	public @Nullable {{PREFIX}}PageTitle getTitle(int id) {
		synchronized(lock) {
			evictExpired();
			var entry = titles.get(id);
			if(entry == null)
				return null;
			pageIds.get(entry.value());
			return entry.value();
		}
	}

	public void put({{PREFIX}}PageTitle title, int id) {
		Objects.requireNonNull(title, "title");
		if(maxSize == 0)
			return;
		synchronized(lock) {
			evictExpired();
			long expiresAt = maxLifetimeNanos == 0L
				? Long.MAX_VALUE
				: System.nanoTime() + maxLifetimeNanos;
			pageIds.put(title, new Entry<>(id, expiresAt));
			titles.put(id, new Entry<>(title, expiresAt));
			trim();
		}
	}

	public void clear() {
		synchronized(lock) {
			pageIds.clear();
			titles.clear();
		}
	}

	/** current number of cached page mappings (after dropping expired entries) */
	public int size() {
		synchronized(lock) {
			evictExpired();
			return pageIds.size();
		}
	}

	public Duration getMaxLifetime() {
		return maxLifetime;
	}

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
				titles.remove(entry.getValue().value());
			}
		}
		var titleIt = titles.entrySet().iterator();
		while(titleIt.hasNext()) {
			var entry = titleIt.next();
			if(entry.getValue().expiresAt() - now <= 0) {
				titleIt.remove();
				pageIds.remove(entry.getValue().value());
			}
		}
	}

	private void trim() {
		while(pageIds.size() > maxSize) {
			var it = pageIds.entrySet().iterator();
			var eldest = it.next();
			it.remove();
			titles.remove(eldest.getValue().value());
		}
	}

	private record Entry<T>(T value, long expiresAt) {}
}
