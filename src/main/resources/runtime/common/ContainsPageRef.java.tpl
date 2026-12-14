package {{PACKAGE}}.common;

import org.jspecify.annotations.Nullable;

public interface {{PREFIX}}ContainsPageRef {
	public @Nullable {{PREFIX}}PageRef toPageRef();

	public default @Nullable {{PREFIX}}PageTitle toPageTitle() {
		var ref = toPageRef();
		return ref == null ? null : ref.getTitle();
	}

	/** the page reference, failing clearly when this value has none */
	public default {{PREFIX}}PageRef requirePageRef() {
		var ref = toPageRef();
		if(ref == null)
			throw new IllegalArgumentException(getClass().getSimpleName()+" has no page reference");
		return ref;
	}

	/** the page title, failing clearly when it cannot be determined */
	public default {{PREFIX}}PageTitle requirePageTitle() {
		var title = toPageTitle();
		if(title == null)
			throw new IllegalArgumentException(getClass().getSimpleName()+" has no page title");
		return title;
	}
}
