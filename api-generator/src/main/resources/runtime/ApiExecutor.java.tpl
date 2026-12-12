package {{PACKAGE}};

import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicBoolean;

import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.support.ClassicRequestBuilder;

import {{PACKAGE}}.Site;
import {{PACKAGE}}.endpoints.{{PREFIX}}Json;
import {{PACKAGE}}.endpoints.{{PREFIX}}Main;
import {{PACKAGE}}.endpoints.{{PREFIX}}Query;
import {{PACKAGE}}.endpoints.{{PREFIX}}QueryTokens;
import {{PACKAGE}}.parameters.{{PREFIX}}JsonFormatversion;
import {{PACKAGE}}.parameters.{{PREFIX}}MainAction.{{PREFIX}}MainActionModule;
import {{PACKAGE}}.parameters.{{PREFIX}}MainErrorformat;
import {{PACKAGE}}.parameters.{{PREFIX}}MainFormat.{{PREFIX}}MainFormatModule;
import {{PACKAGE}}.parameters.{{PREFIX}}QueryTokensType;
import {{PACKAGE}}.common.AAPIExceptions;
import {{PACKAGE}}.common.AAPIExceptions.AAPIException;
import {{PACKAGE}}.common.AAPIExceptions.AAPIMissingPageException;
import {{PACKAGE}}.common.AAPIExceptions.AAPIRuntimeException;
import {{PACKAGE}}.common.AAPIModule;
import {{PACKAGE}}.common.Retry;
import {{PACKAGE}}.common.Retry.RetryException;
import {{PACKAGE}}.responses.AAPIWrappedResponse;
import {{PACKAGE}}.responses.IResponse;
import {{PACKAGE}}.responses.QueryResponse;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
@RequiredArgsConstructor
public class ApiExecutor {

	private final Site site;
	private final String oauthToken;

	private final static CloseableHttpClient client = HttpClients.custom()
			.setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create()
				.setMaxConnTotal(20)
				.build())
			.build();
	private final EnumMap<{{PREFIX}}QueryTokensType, String> tokens = new EnumMap<>({{PREFIX}}QueryTokensType.class);


	private static final ObjectMapper JSON = JsonMapper.builder().build();

	private static final {{PREFIX}}MainFormatModule FORMAT = {{PREFIX}}Json.create()
			.utf8(true)
			.formatversion({{PREFIX}}JsonFormatversion.V_2);

	@SneakyThrows
	public <T extends IResponse<T>> T run({{PREFIX}}MainActionModule action, Class<T> model) {
		var res = jsonRequest(action, null, null);
		try {
			var result = JSON.treeToValue(res.result, model);
			if(result == null)
				return null;
			result.validate();

			if(action.builder().requiresPagination()) {
				var continueMap = res.response.getContinueMap();
				while(continueMap != null && !continueMap.isEmpty()) {
					var moreResults = this.jsonRequest(action, null, res.response.getContinueMap());
					var more = JSON.treeToValue(moreResults.result, model);
					more.validate();
					result.addContinuedResults(more);
					continueMap = moreResults.response.getContinueMap();
				}
			}

			return result;
		} catch(MismatchedInputException e) {
			throw new AAPIException("Failed to parse JSON:\n"+res.result, e);
		}
	}

	@SneakyThrows
	public <T> RequestResult<T> complexRun({{PREFIX}}MainActionModule action, String mappedField, JavaType model) {

		var res = jsonRequest(action, mappedField, null);
		try {
			T result = JSON.treeToValue(res.result, model);
			return new RequestResult<T>(res.response, result);
		} catch(MismatchedInputException e) {
			throw new AAPIException("Failed to parse JSON:\n"+res.result, e);
		}
	}

	@SneakyThrows
	private RawRequestResult jsonRequest({{PREFIX}}MainActionModule action, String mappedField, Map<String, String> continueMap) {
		if(log.isDebugEnabled()) {
			log.debug(action.toString());
		}

		for(var module : action.builder().listModules()) {
			if(!module.supportedSites().contains(site))
				throw new UnsupportedEndpointException(module.getClass().getSimpleName(), site);
		}

		AtomicBoolean forceNewToken = new AtomicBoolean(false);
		Callable<RawRequestResult> act = () -> {
			var request = (action.builder().requiresPost()?ClassicRequestBuilder.post():ClassicRequestBuilder.get())
					.setUri(site.getApiURL())
					.setCharset(StandardCharsets.UTF_8)
					.setHeader("Authorization", "Bearer "+oauthToken);
			var main ={{PREFIX}}Main.create().action(action)
				.format(FORMAT)
				.errorformat({{PREFIX}}MainErrorformat.PLAINTEXT);

			main.buildRequest(new AAPIModule.RequestContext(this, request, "", forceNewToken.get()));
			forceNewToken.set(false);

			if(continueMap != null) {
				continueMap.forEach(request::addParameter);
			}
			var completeRequest = request.build();

			return client.execute(completeRequest, resp->{


				String content = EntityUtils.toString(resp.getEntity(), StandardCharsets.UTF_8);
				if(resp.getCode()>=300)
					throw new AAPIException("Status "+resp.getCode()+", Content:\n"+content);

				var wrapper = JSON.readValue(content, AAPIWrappedResponse.class);

				//print warnings
				if(wrapper.getWarnings() != null) {
					for(var w:wrapper.getWarnings()) {
						log.warn(w.getCode()+": "+w.getText());
					}
				}
				//if there are errors we fail
				if(wrapper.getErrors() != null && !wrapper.getErrors().isEmpty()) {
					if(wrapper.getErrors().size() == 1) {
						var err = wrapper.getErrors().getFirst();
						throw AAPIExceptions.from(err);
					}
					else {
						throw new AAPIExceptions.AAPIMultipleExceptions(wrapper.getErrors().stream().map(AAPIExceptions::from).toList());
					}
				}
				var result = wrapper.getOtherFields().get(mappedField==null?main.getAction().getKey().getJsonValue():mappedField);
				return new RawRequestResult(wrapper, result);
			});
		};

		try {
			return Retry.times(act, 10, 30, ctx -> {
				if(ctx.getException() instanceof AAPIException aex && "badtoken".equals(aex.getAapiError().getCode())) {
					forceNewToken.set(true);
					ctx.setDoWait(false);
				}
				if(ctx.getException() instanceof AAPIMissingPageException) {
					ctx.setRetry(false);
				}
			});
		} catch(RetryException e) {
			if(!(e.getCause() instanceof AAPIMissingPageException))
				log.error("Failed AAPI request with retry", e);
			throw e.getCause();
		}
	}

	private static record RawRequestResult(AAPIWrappedResponse response, JsonNode result) {}
	public static record RequestResult<T>(AAPIWrappedResponse response, T result) {}

	public String requestToken({{PREFIX}}QueryTokensType token, boolean forceNewToken) {
		synchronized(tokens) {
			if(forceNewToken)
				return tokens.compute(token, (a,b)->internalRequestToken(token));
			else
				return tokens.computeIfAbsent(token, a->internalRequestToken(token));
		}
	}

	private String internalRequestToken({{PREFIX}}QueryTokensType token) {
			try {
				var resp = jsonRequest(
						{{PREFIX}}Query.create()
							.meta({{PREFIX}}QueryTokens.create()
									.type(token)
							),
						null,
						null
					);

				return Objects.requireNonNull(JSON.treeToValue(resp.result, QueryResponse.class)
						.getTokens()
						.get(token.getJsonValue()+"token"));
			} catch(Exception e) {
				throw new AAPIRuntimeException(e);
			}
	}

	@Getter
	public static class UnsupportedEndpointException extends AAPIRuntimeException {
		private final String module;
		private final Site site;

		public UnsupportedEndpointException(String module, Site site) {
			super("Module "+module+" is not supported by site "+site);
			this.module = module;
			this.site = site;
		}
	}
}
