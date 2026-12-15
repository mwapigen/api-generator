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

import {{PACKAGE}}.{{PREFIX}}Site;
import {{PACKAGE}}.common.{{PREFIX}}HttpTransport;
import {{PACKAGE}}.common.{{PREFIX}}Retry.RetryException;
import lombok.SneakyThrows;
import tools.jackson.databind.JsonNode;

/** Executes generated typed REST actions over the shared HTTP transport. */
public class {{PREFIX}}RestExecutor {

	private final {{PREFIX}}HttpTransport transport;
	private final {{PREFIX}}Site site;

	public {{PREFIX}}RestExecutor({{PREFIX}}HttpTransport transport) {
		this.transport = transport;
		this.site = transport.site();
	}

	@SneakyThrows
	public <T> @Nullable T execute({{PREFIX}}RestAction<T> action) {
		if(!action.supportedSites().contains(site))
			throw new {{PREFIX}}RestUnsupportedOperationException(action.operation(), site);

		var ctx = new {{PREFIX}}RestRequestContext(action.pathTemplate());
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
					.append({{PREFIX}}RestUri.encodeQuery(entry.getKey()))
					.append('=')
					.append({{PREFIX}}RestUri.encodeQuery(value));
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
				form.append({{PREFIX}}RestUri.encodeQuery(field.name()))
					.append('=')
					.append({{PREFIX}}RestUri.encodeQuery(field.value()));
			}
			builder.setEntity(form.toString(), ContentType.APPLICATION_FORM_URLENCODED);
		}

		Callable<{{PREFIX}}RestResponseContext> act = () -> {
			var completeRequest = builder.build();
			HttpClientResponseHandler<{{PREFIX}}RestResponseContext> handler = resp -> {
				var entity = resp.getEntity();
				byte[] body = entity == null ? new byte[0] : EntityUtils.toByteArray(entity);
				@Nullable String contentType = entity == null ? null : entity.getContentType();
				if(resp.getCode() >= 400)
					throw error(resp.getCode(), body);
				return new {{PREFIX}}RestResponseContext(resp.getCode(), contentType, body, transport.json());
			};
			return transport.send(completeRequest, handler);
		};

		try {
			var result = transport.execute(act, retryCtx -> {
				var exception = retryCtx.getException();
				if(exception instanceof {{PREFIX}}RestException rest) {
					if(rest.getStatus() != 429 && rest.getStatus() < 500)
						retryCtx.setRetry(false);
				}
				else if(!(exception instanceof IOException)) {
					retryCtx.setRetry(false);
				}
			});
			if(result == null)
				throw new {{PREFIX}}RestException(0, null, "REST returned no response", null);
			return action.decode(result);
		} catch(RetryException e) {
			var cause = e.getCause();
			if(cause == null)
				throw e;
			throw cause;
		}
	}

	private {{PREFIX}}RestException error(int status, byte[] body) {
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
		return new {{PREFIX}}RestException(status, errorKey, msg, text);
	}
}
