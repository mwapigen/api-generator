package {{PACKAGE}}.common;

import java.util.function.BinaryOperator;
import java.util.function.Consumer;
import java.util.function.Function;

import org.apache.hc.core5.http.io.support.ClassicRequestBuilder;

import {{PACKAGE}}.{{PREFIX}}ApiExecutor;
import {{PACKAGE}}.parameters.{{PREFIX}}QueryTokensType;

public interface {{PREFIX}}Module {

	public void buildRequest(RequestContext ctx);

	public Builder builder();

	public java.util.Set<{{PACKAGE}}.{{PREFIX}}Site> supportedSites();

	public static record RequestContext({{PREFIX}}ApiExecutor api, ClassicRequestBuilder req, String paramPrefix, boolean forceNewToken) {

		public void addParameter(String key, Object val) {
			if(val != null)
				req.addParameter(paramPrefix+key, val.toString());
		}

		public String requestToken({{PREFIX}}QueryTokensType type) {
			return api.requestToken(type, forceNewToken);
		}

		public RequestContext appendParamPrefix(String app) {
			return new RequestContext(api, req, paramPrefix+app, forceNewToken);
		}
	}

	public abstract class Builder {

		public abstract void forEachModule(Consumer<{{PREFIX}}Module> c);

		public java.util.List<{{PREFIX}}Module> listModules() {
			var list = new java.util.ArrayList<{{PREFIX}}Module>();
			forEachModule(list::add);
			return list;
		}

		public abstract <T> T mapReduce(Function<{{PREFIX}}Module, T> map, BinaryOperator<T> reduce);


		public boolean requiresPost() {
			return mapReduce(m->m.builder().internalRequiresPost(), (a,b)->a||b);
		}

		public boolean requiresPagination() {
			return mapReduce(m->m.builder().internalRequiresPagination(), (a,b)->a&&b);
		}

		protected abstract boolean internalRequiresPost();

		protected abstract boolean internalRequiresPagination();
	}
}
