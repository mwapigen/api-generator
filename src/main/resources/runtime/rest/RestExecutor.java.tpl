package {{PACKAGE}}.rest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.Callable;

import org.apache.hc.client5.http.entity.mime.MultipartEntityBuilder;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.HttpClientResponseHandler;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.support.ClassicRequestBuilder;
import org.jspecify.annotations.Nullable;

import {{PACKAGE}}.Site;
import {{PACKAGE}}.common.HttpTransport;
import {{PACKAGE}}.common.Retry.RetryException;
import tools.jackson.databind.JsonNode;

/** Executes generated typed REST actions over the shared HTTP transport. */
public class RestExecutor {

	private final HttpTransport transport;
	private final Site site;

	/**
	 * Creates a REST executor over the given transport.
	 */
	public RestExecutor(HttpTransport transport) {
		this.transport = transport;
		this.site = transport.site();
	}

	/**
	 * Executes the given action using this retry policy.
	 */
	public <T> @Nullable T execute(RestAction<T> action) throws IOException {
		if(!action.supportedSites().contains(site))
			throw new RestUnsupportedOperationException(action.operation(), site);

		var ctx = new RestRequestContext(action.pathTemplate());
		action.configure(ctx);

		var base = action.base();
		var baseUrl = base.startsWith("http://") || base.startsWith("https://")
			? base
			: site.getRestURL() + base;
		baseUrl = baseUrl.replaceAll("/+$", "");
		var path = ctx.path();
		if(!path.startsWith("/"))
			path = "/"+path;
		var url = new StringBuilder(baseUrl).append(path);
		var separator = '?';
		for(var entry : ctx.query().entrySet()) {
			for(var value : entry.getValue()) {
				url.append(separator)
					.append(RestUri.encodeQuery(entry.getKey()))
					.append('=')
					.append(RestUri.encodeQuery(value));
				separator = '&';
			}
		}

		var builder = ClassicRequestBuilder.create(action.method().name())
			.setUri(url.toString());
		transport.applyDefaults(builder);
		for(var header : ctx.headers().entrySet())
			builder.setHeader(header.getKey(), header.getValue());

		var jsonBody = ctx.jsonBody();
		if(jsonBody != null) {
			builder.setEntity(transport.json().writeValueAsString(jsonBody), ContentType.APPLICATION_JSON);
		}
		else if(!ctx.files().isEmpty() || ctx.isMultipart()) {
			var multipart = MultipartEntityBuilder.create();
			for(var field : ctx.formFields())
				multipart.addTextBody(field.name(), field.value(), ContentType.TEXT_PLAIN);
			for(var file : ctx.files())
				multipart.addBinaryBody(file.name(), file.data(),
					ContentType.APPLICATION_OCTET_STREAM, file.filename());
			builder.setEntity(multipart.build());
		}
		else if(!ctx.formFields().isEmpty()) {
			var form = new StringBuilder();
			for(var field : ctx.formFields()) {
				if(!form.isEmpty())
					form.append('&');
				form.append(RestUri.encodeQuery(field.name()))
					.append('=')
					.append(RestUri.encodeQuery(field.value()));
			}
			builder.setEntity(form.toString(), ContentType.APPLICATION_FORM_URLENCODED);
		}

		Callable<RestResponseContext> act = () -> {
			var completeRequest = builder.build();
			HttpClientResponseHandler<RestResponseContext> handler = resp -> {
				var entity = resp.getEntity();
				byte[] body = entity == null ? new byte[0]
					: EntityUtils.toByteArray(entity, Integer.MAX_VALUE);
				@Nullable String contentType = entity == null ? null : entity.getContentType();
				if(resp.getCode() >= 400)
					throw error(resp.getCode(), body);
				return new RestResponseContext(resp.getCode(), contentType, body, transport.json());
			};
			return transport.send(completeRequest, handler);
		};

		try {
			var result = transport.execute(act, retryCtx -> {
				var exception = retryCtx.getException();
				if(exception instanceof RestException rest) {
					if(rest.getStatus() != 429 && rest.getStatus() < 500)
						retryCtx.setRetry(false);
				}
				else if(!(exception instanceof IOException)) {
					retryCtx.setRetry(false);
				}
			});
			if(result == null)
				throw new RestException(0, null, "REST returned no response", null);
			return action.decode(result);
		} catch(RetryException e) {
			var cause = e.getCause();
			if(cause == null)
				throw e;
			if(cause instanceof IOException io)
				throw io;
			if(cause instanceof RuntimeException runtime)
				throw runtime;
			if(cause instanceof Error error)
				throw error;
			throw new IOException(cause);
		} catch(IOException e) {
			throw e;
		} catch(RuntimeException e) {
			throw e;
		} catch(Exception e) {
			throw new IOException(e);
		}
	}

	private RestException error(int status, byte[] body) {
		var text = new String(body, StandardCharsets.UTF_8);
		@Nullable String errorKey = null;
		@Nullable String message = null;
		try {
			if(body.length > 0) {
				JsonNode node = transport.json().readTree(body);
				if(node.has("errorKey") && !node.get("errorKey").isNull())
					errorKey = node.get("errorKey").stringValue();
				if(node.has("message") && !node.get("message").isNull())
					message = node.get("message").stringValue();
				else if(node.path("messageTranslations").path("en").isString())
					message = node.path("messageTranslations").path("en").stringValue();
				else if(node.has("detail") && !node.get("detail").isNull())
					message = node.get("detail").stringValue();
				else if(node.has("httpReason") && !node.get("httpReason").isNull())
					message = node.get("httpReason").stringValue();
			}
		} catch(RuntimeException ignored) {
			// non-JSON error response
		}
		String msg = message;
		if(msg == null || msg.isBlank())
			msg = "HTTP "+status;
		return new RestException(status, errorKey, msg, text);
	}
}
