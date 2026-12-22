package {{PACKAGE}}.common.pageref;

import tools.jackson.databind.annotation.JsonDeserialize;
import tools.jackson.databind.annotation.JsonSerialize;

/**
 * A full page reference that carries both site-bound page id and title data.
 */
@JsonDeserialize(as = PageRefFullImpl.class)
@JsonSerialize(as = PageRefFullImpl.class)
public sealed interface PageRefFull extends PageId, PageTitle
		permits PageRefFullImpl {

	/**
	 * Returns this full reference as a title.
	 *
	 * @return this reference
	 */
	default PageRefFull toTitle() {
		return this;
	}

	/**
	 * Returns this full reference as a page id.
	 *
	 * @return this reference
	 */
	default PageRefFull toId() {
		return this;
	}

	/** {@inheritDoc} */
	@Override
	default PageRefFull toId(PageIdResolver client) {
		return this;
	}

	/** {@inheritDoc} */
	@Override
	default PageRefFull toTitle(PageIdResolver client) {
		return this;
	}

	/** {@inheritDoc} */
	@Override
	default PageRefFull toFull(PageIdResolver client) {
		return this;
	}
}
