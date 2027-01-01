package {{PACKAGE}}.common.pageref;

/**
 * Common super interface of a site-bound {@link PageRef} and a title-like
 * value ({@link MWTitle} or {@link PageTitle}). Generated request classes
 * accept this type so callers can pass either a site-bound reference or a
 * plain title.
 */
public interface MWRef {

	/**
	 * Returns the non-site-specific title represented by this value.
	 *
	 * <p>For a {@link PageTitle} or {@link MWTitle} this does not require
	 * resolution. For an id-only {@link PageRef} the title is resolved through
	 * the supplied site-bound resolver and its cache.
	 *
	 * @param client the resolver used when this value only carries a page id
	 * @return the resolved site-independent title
	 */
	public MWTitle toMWTitle(PageIdResolver client);

	/**
	 * Returns the full title when this value directly carries a title.
	 *
	 * @return the full title, including interwiki, namespace and fragment
	 * @throws IllegalArgumentException when this is an id-only reference that
	 *     must be resolved through {@link #toMWTitle(PageIdResolver)} first
	 */
	public default String toFullTitle() {
		if(this instanceof MWTitleLike title)
			return title.toFullTitle();
		throw new IllegalArgumentException(getClass().getSimpleName()+" has no page title");
	}
}
