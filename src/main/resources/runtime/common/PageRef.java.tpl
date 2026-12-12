package {{PACKAGE}}.common;

import com.fasterxml.jackson.annotation.JsonCreator;

import lombok.AccessLevel;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.deser.std.StdScalarDeserializer;

@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public class {{PREFIX}}PageRef implements {{PREFIX}}ContainsPageRef, Comparable<{{PREFIX}}PageRef> {

	private final {{PREFIX}}PageTitle title;

	public static {{PREFIX}}PageRef of(@NonNull {{PREFIX}}PageTitle title) {
		return new {{PREFIX}}PageRef(title);
	}

	public static {{PREFIX}}PageRef of(@NonNull String title) {
		return new {{PREFIX}}PageRef({{PREFIX}}PageTitle.of(title));
	}

	public static {{PREFIX}}PageRef of(int pageid, @NonNull {{PREFIX}}PageTitle title) {
		return new {{PREFIX}}PageRef.WithId(pageid, title);
	}

	public static {{PREFIX}}PageRef of(@NonNull {{PREFIX}}NS ns, @NonNull String name) {
		return new {{PREFIX}}PageRef({{PREFIX}}PageTitle.of(ns, name));
	}

	public static {{PREFIX}}PageRef of(int pageid, @NonNull String title) {
		return new {{PREFIX}}PageRef.WithId(pageid, {{PREFIX}}PageTitle.of(title));
	}

	@JsonCreator
	public static {{PREFIX}}PageRef of(Integer pageid, @NonNull String title) {
		if(pageid == null)
			return of(title);
		else
			return of(pageid.intValue(), title);
	}

	public boolean hasId() {
		return false;
	}

	public int getId() {
		throw new UnsupportedOperationException("Page ID is not defined for "+title);
	}

	public {{PREFIX}}PageRef toPageRef() {
		return this;
	}

	public {{PREFIX}}PageTitle getTitle() {
		return title;
	}

	@Override
	public boolean equals(Object obj) {
		if(obj == null || !(obj instanceof {{PREFIX}}PageRef p)) return false;

		if(hasId() && p.hasId()) return getId()==p.getId();
		return title.equals(p.title);
	}

	@Override
	public int hashCode() {
		return title.hashCode();
	}

	@Override
	public int compareTo({{PREFIX}}PageRef o) {
		return title.compareTo(o.title);
	}

	@Override
	public String toString() {
		return title.toString();
	}

	private static class WithId extends {{PREFIX}}PageRef {
		private final int id;

		private WithId(int id, {{PREFIX}}PageTitle title) {
			super(title);
			this.id = id;
		}

		public boolean hasId() {
			return true;
		}

		public int getId() {
			return id;
		}
	}

	public static class FromString extends StdScalarDeserializer<{{PREFIX}}PageRef> {

		protected FromString() {
			super({{PREFIX}}PageRef.class);
		}

		@Override
		public {{PREFIX}}PageRef deserialize(JsonParser p, DeserializationContext ctxt) throws JacksonException {
			return {{PREFIX}}PageRef.of(p.getString());
		}

	}

	public {{PREFIX}}PageRef withNS({{PREFIX}}NS ns) {
		return new {{PREFIX}}PageRef({{PREFIX}}PageTitle.of(ns, title.getName()));
	}
}
