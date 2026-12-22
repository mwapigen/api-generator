package {{PACKAGE}}.common.pageref;

import java.util.Objects;

import com.fasterxml.jackson.annotation.JacksonInject;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import {{PACKAGE}}.Site;
import {{PACKAGE}}.common.NS;
import lombok.NonNull;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.JsonNode;

/**
 * A site-bound reference to a wiki page. A reference is either a
 * {@link PageId}, a {@link PageTitle} or a {@link PageRefFull} that carries
 * both a site-bound page id and a title.
 */
public sealed interface PageRef
		extends MWRef
		permits PageId, PageTitle {

	/**
	 * Returns the site this value belongs to.
	 */
	public Site getSite();

	/**
	 * Creates a site-bound page reference.
	 */
	public static PageTitle of(Site site, String title) {
		Objects.requireNonNull(site, "site");
		Objects.requireNonNull(title, "title");
		var parsed = MWTitle.of(title);
		if(parsed.getName().isBlank())
			throw new IllegalArgumentException("Invalid page title: "+title);
		return new PageTitleImpl(site, parsed);
	}

	/**
	 * Creates a site-bound page reference.
	 */
	public static PageTitle of(Site site, NS ns, String name) {
		Objects.requireNonNull(site, "site");
		Objects.requireNonNull(ns, "ns");
		Objects.requireNonNull(name, "name");
		var parsed = MWTitle.of(ns, name);
		if(parsed.getName().isBlank())
			throw new IllegalArgumentException("Invalid page title: "+name);
		return new PageTitleImpl(site, parsed);
	}

	/**
	 * Creates a site-bound page reference.
	 */
	public static PageTitle of(Site site, MWTitle title) {
		Objects.requireNonNull(site, "site");
		Objects.requireNonNull(title, "title");
		if(title.getName().isBlank())
			throw new IllegalArgumentException("Invalid page title: "+title);
		return new PageTitleImpl(site, title);
	}

	/**
	 * Creates a site-bound page reference.
	 */
	public static PageTitle of(PageTitle title) {
		Objects.requireNonNull(title, "title");
		if(title.getName().isBlank())
			throw new IllegalArgumentException("Invalid page title: "+title);
		return title;
	}

	/**
	 * Creates a site-bound page reference.
	 */
	public static PageId of(Site site, int pageid) {
		Objects.requireNonNull(site, "site");
		if(pageid <= 0)
			throw new IllegalArgumentException("Invalid page id: "+pageid);
		return new PageIdImpl(site, pageid);
	}

	/**
	 * Creates a site-bound page reference.
	 */
	public static PageRefFull of(Site site, int pageid, String title) {
		return of(site, pageid, MWTitle.of(title));
	}

	/**
	 * Creates a site-bound page reference.
	 */
	public static PageRefFull of(Site site, int pageid, MWTitle title) {
		Objects.requireNonNull(site, "site");
		Objects.requireNonNull(title, "title");
		if(pageid <= 0)
			throw new IllegalArgumentException("Invalid page id: "+pageid);
		if(title.getName().isBlank())
			throw new IllegalArgumentException("Invalid page title: "+title);
		return new PageRefFullImpl(site, pageid, title);
	}

	/**
	 * Creates a site-bound page reference.
	 */
	public static PageRefFull of(Site site, int pageid, PageTitle title) {
		Objects.requireNonNull(title, "title");
		return of(site, pageid, title.getTitle());
	}

	/**
	 * Creates a site-bound page reference.
	 */
	public static PageRefFull of(PageId pageId, MWTitle title) {
		Objects.requireNonNull(pageId, "pageId");
		Objects.requireNonNull(title, "title");
		return of(pageId.getSite(), pageId.getId(), title);
	}

	/**
	 * Creates a site-bound page reference.
	 */
	public static PageRefFull of(PageId pageId, PageTitle title) {
		Objects.requireNonNull(pageId, "pageId");
		Objects.requireNonNull(title, "title");
		return of(pageId.getSite(), pageId.getId(), title.getTitle());
	}

	/**
	 * Creates a reference when either or both parts are present, returning null
	 * when neither a positive id nor a non-blank title is supplied.
	 */
	public static @Nullable PageRef create(@NonNull Site site,
			@Nullable Integer pageid, @Nullable MWTitle title) {
		var cleanTitle = title;
		if(cleanTitle != null && cleanTitle.getName().isBlank())
			cleanTitle = null;
		Integer cleanId = pageid != null && pageid > 0 ? pageid : null;
		if(cleanId == null && cleanTitle == null)
			return null;
		if(cleanTitle == null)
			return new PageIdImpl(site, Objects.requireNonNull(cleanId, "pageid"));
		if(cleanId == null)
			return new PageTitleImpl(site, cleanTitle);
		return new PageRefFullImpl(site, cleanId, cleanTitle);
	}

	/**
	 * Creates a reference when either or both of id and title are present.
	 */
	public static @Nullable PageRef create(@NonNull Site site,
			@Nullable Integer pageid, @Nullable PageTitle title) {
		return create(site, pageid, title == null ? null : title.getTitle());
	}

	/**
	 * Deserializes a page reference. Returns null when neither a positive id nor
	 * a proper title is present in the JSON.
	 */
	@JsonCreator
	public static @Nullable PageRef fromJson(
			@JacksonInject @NonNull Site site,
			@JsonProperty("pageid") @Nullable Integer pageid,
			@JsonProperty("title") @Nullable JsonNode title) {
		MWTitle parsedTitle = MWTitle.fromJson(title);
		return create(site, pageid, parsedTitle);
	}

	/**
	 * Returns the non-site-specific title, resolving it through the given
	 * site-bound resolver/cache when this reference only carries an id.
	 */
	@Override
	default MWTitle toMWTitle(PageIdResolver client) {
		Objects.requireNonNull(client, "client");
		return toTitle(client).getTitle();
	}

	/**
	 * Returns the page title, resolving it through the given site-bound
	 * resolver/cache when this reference only carries an id.
	 */
	public PageTitle toTitle(PageIdResolver client);

	/**
	 * Returns the page id, resolving it through the given site-bound
	 * resolver/cache when this reference only carries a title. Returns null
	 * when a title-only reference cannot be resolved.
	 */
	public @Nullable PageId toId(PageIdResolver client);

	/**
	 * Resolves the missing half (id or title) through the given site-bound
	 * resolver/cache and returns a full reference, or null when not found.
	 */
	public @Nullable PageRefFull toFull(PageIdResolver client);
}
