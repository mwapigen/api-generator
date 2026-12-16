package online.hegner.mwapigen.apigen.project;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.apache.commons.io.FileUtils;

import com.fizzed.rocker.runtime.StringBuilderOutput;
import com.google.googlejavaformat.java.Formatter;
import com.google.googlejavaformat.java.FormatterException;
import com.google.googlejavaformat.java.JavaFormatterOptions;

import online.hegner.mwapigen.apigen.Config;
import online.hegner.mwapigen.apigen.model.APIModule;
import online.hegner.mwapigen.apigen.model.APIInfo;
import online.hegner.mwapigen.apigen.rest.RestApiModel;
import online.hegner.mwapigen.apigen.rest.RestModelClass;
import online.hegner.mwapigen.apigen.rest.RestModule;
import online.hegner.mwapigen.apigen.rest.RestOperation;
import online.hegner.mwapigen.apigen.templates.GenInterwiki;
import online.hegner.mwapigen.apigen.templates.GenModule;
import online.hegner.mwapigen.apigen.templates.GenNS;
import online.hegner.mwapigen.apigen.templates.GenRestModel;
import online.hegner.mwapigen.apigen.templates.GenRestOperation;
import online.hegner.mwapigen.apigen.templates.GenParam;
import online.hegner.mwapigen.apigen.templates.GenReadme;
import online.hegner.mwapigen.apigen.templates.GenSite;
import online.hegner.mwapigen.apigen.templates.GenUserGroup;

import lombok.extern.slf4j.Slf4j;

/**
 * Writes the complete generated client project to an output directory: the
 * Maven pom (from a build-time filtered template), the static runtime
 * classes (substituted but not reformatted), the generated enums and module
 * classes (rendered via the Rocker templates and run through
 * google-java-format), and the README.
 *
 * <p>Ported from bots-parent {@code ProjectWriter}. Differences:
 * <ul>
 * <li>resources are loaded from the classpath instead of relative file
 * paths, so the writer works from the shaded jar as well as from the build
 * directory; the runtime template list is a hardcoded manifest because
 * classpath directories cannot be listed portably;</li>
 * <li>the generated pom keeps only the dependencies the client needs
 * (jackson, httpclient5, lombok, commons-lang3, slf4j) with versions
 * resolved from the generator pom at generator build time, so Dependabot
 * bumps on the generator propagate to the generated clients;</li>
 * <li>modules are written in sorted path order for deterministic output.</li>
 * </ul>
 */
@Slf4j
public class ProjectWriter {

	/**
	 * Manifest of the runtime templates under {@code src/main/resources/runtime}.
	 * Classpath directories cannot be listed portably, and the set of runtime
	 * files is stable, so the list is hardcoded; it only changes when the
	 * runtime templates themselves change.
	 */
	public static final List<String> RUNTIME_TEMPLATES = List.of(
		"runtime/MediaWikiClient.java.tpl",
		"runtime/action/ActionClient.java.tpl",
		"runtime/action/ActionExecutor.java.tpl",
		"runtime/action/common/ActionExceptions.java.tpl",
		"runtime/action/common/JsonMerge.java.tpl",
		"runtime/action/common/Module.java.tpl",
		"runtime/action/common/Submodule.java.tpl",
		"runtime/action/common/TokenModule.java.tpl",
		"runtime/action/responses/Category.java.tpl",
		"runtime/action/responses/ContinuableResponse.java.tpl",
		"runtime/action/responses/DeleteResponse.java.tpl",
		"runtime/action/responses/EditResponse.java.tpl",
		"runtime/action/responses/ImageInfo.java.tpl",
		"runtime/action/responses/LogEvent.java.tpl",
		"runtime/action/responses/Page.java.tpl",
		"runtime/action/responses/ParseResponse.java.tpl",
		"runtime/action/responses/Protection.java.tpl",
		"runtime/action/responses/QueryResponse.java.tpl",
		"runtime/action/responses/RecentChange.java.tpl",
		"runtime/action/responses/Revision.java.tpl",
		"runtime/action/responses/UploadResponse.java.tpl",
		"runtime/action/responses/User.java.tpl",
		"runtime/action/responses/UserrightsResponse.java.tpl",
		"runtime/action/responses/WrappedResponse.java.tpl",
		"runtime/common/AnyJson.java.tpl",
		"runtime/common/ApiMessage.java.tpl",
		"runtime/common/ApiResponse.java.tpl",
		"runtime/common/ContainsPageRef.java.tpl",
		"runtime/common/Exceptions.java.tpl",
		"runtime/common/HttpTransport.java.tpl",
		"runtime/common/PageCache.java.tpl",
		"runtime/common/PageIdResolver.java.tpl",
		"runtime/common/PageRef.java.tpl",
		"runtime/common/PageRefCreator.java.tpl",
		"runtime/common/PageTitle.java.tpl",
		"runtime/common/Retry.java.tpl",
		"runtime/common/RetryStrategy.java.tpl",
		"runtime/rest/RestAction.java.tpl",
		"runtime/rest/RestClient.java.tpl",
		"runtime/rest/RestException.java.tpl",
		"runtime/rest/RestExecutor.java.tpl",
		"runtime/rest/RestRequestContext.java.tpl",
		"runtime/rest/RestResponseContext.java.tpl",
		"runtime/rest/RestUnsupportedOperationException.java.tpl",
		"runtime/rest/RestUri.java.tpl"
	);

	/** replaces the runtime template tokens {{PACKAGE}} and {{PREFIX}} */
	public static String substitute(String content, String pkg, String prefix) {
		return content.replace("{{PACKAGE}}", pkg).replace("{{PREFIX}}", prefix);
	}

	/** formats Java source with google-java-format (AOSP, tabs); passthrough on failure */
	public static String formatJava(String source) {
		try {
			return new Formatter(JavaFormatterOptions.builder()
				.style(JavaFormatterOptions.Style.AOSP)
				.build())
				.formatSource(stripWhitespaceOnlyLines(source))
				.replace("    ", "\t");
		} catch (FormatterException e) {
			log.warn("Failed formatting, emitting unformatted: {}", e.getMessage());
			return source;
		}
	}

	/**
	 * Drops lines that contain only whitespace. The rocker templates are
	 * written for readability, so block headers and loop bodies leave
	 * indent-only lines in the raw render even when the block itself emits
	 * nothing; google-java-format would preserve the resulting blank lines
	 * (and even moves one after a joined parameter list). All real
	 * formatting comes from google-java-format, so the noise goes before
	 * it - this replaces the old rocker template post-processor module.
	 */
	static String stripWhitespaceOnlyLines(String source) {
		return source.replaceAll("(?m)^[ \\t]*\\r?\\n", "");
	}

	public void write(Config cfg, Path outDir, String datePart,
			APIInfo info, Map<String, APIModule> modules) throws IOException {
		write(cfg, outDir, datePart, info, modules, RestApiModel.empty());
	}

	public void write(Config cfg, Path outDir, String datePart,
			APIInfo info, Map<String, APIModule> modules, RestApiModel rest) throws IOException {
		var pkg = cfg.pkg();
		var version = cfg.version(datePart);
		Files.createDirectories(outDir);
		// Keep Eclipse's project metadata across regenerations; delete
		// everything else so removed generated files do not linger.
		try (var children = Files.list(outDir)) {
			for (var child : children.toList()) {
				var name = child.getFileName().toString();
				if (".settings".equals(name) || ".classpath".equals(name))
					continue;
				FileUtils.deleteQuietly(child.toFile());
			}
		}

		// pom: {{...}} tokens are substituted at generation time, ${...}
		// version properties were resolved by Maven filtering at generator
		// build time (the Dependabot loop)
		Files.writeString(outDir.resolve("pom.xml"),
			readResource("/templates/pom.xml.tpl")
				.replace("{{GROUP_ID}}", cfg.groupId())
				.replace("{{ARTIFACT_ID}}", cfg.artifactId())
				.replace("{{VERSION}}", version));

		Files.writeString(outDir.resolve("LICENSE"),
			readResource("/templates/LICENSE"));

		var workflowsDir = outDir.resolve(".github/workflows");
		Files.createDirectories(workflowsDir);
		Files.writeString(workflowsDir.resolve("publish.yml"),
			readResource("/templates/publish.yml.tpl"));

		// Let Lombok copy JSpecify nullness annotations from fields to the
		// getters/setters/constructor parameters it generates.
		Files.writeString(outDir.resolve("lombok.config"), """
			config.stopBubbling = true
			lombok.copyableAnnotations += org.jspecify.annotations.Nullable
			lombok.copyableAnnotations += org.jspecify.annotations.NonNull
			""");

		var srcRoot = outDir.resolve("src/main/java");
		var pkgDir = srcRoot.resolve(pkg.replace('.', '/') + "/");
		Files.createDirectories(pkgDir);

		// static runtime classes: substituted, NOT formatted (pre-formatted).
		// The resource subdirectories map 1:1 to the output packages
		// (common/, responses/); ApiExecutor and MediaWikiClient land in the
		// root package next to the generated Site enum. Every class name is
		// <classPrefix><Base>, so the prefix goes on the output file name.
		var prefix = cfg.classPrefix();
		for (var tpl : RUNTIME_TEMPLATES) {
			var rel = tpl.substring("runtime/".length()).replace(".tpl", "");
			var slash = rel.lastIndexOf('/');
			var target = pkgDir.resolve(
				rel.substring(0, slash + 1) + prefix + rel.substring(slash + 1));
			Files.createDirectories(target.getParent());
			Files.writeString(target,
				substitute(readResource("/" + tpl), pkg, prefix));
		}

		// generated enums and modules: rendered + formatted. The templates
		// take the ROOT package and emit their own package declarations
		// (modules in <pkg>.modules, parameter enums in <pkg>.parameters,
		// NS/Interwiki/UserGroup in <pkg>.common, Site in <pkg>) and prefix
		// every class name with the classPrefix.
		var commonDir = pkgDir.resolve("common/");
		Files.createDirectories(commonDir);
		var actionDir = pkgDir.resolve("action/");
		var actionCommonDir = actionDir.resolve("common/");
		var actionParamsDir = actionDir.resolve("parameters/");
		var actionModulesDir = actionDir.resolve("modules/");
		var actionResponsesDir = actionDir.resolve("responses/");
		Files.createDirectories(actionDir);
		Files.createDirectories(actionCommonDir);
		Files.createDirectories(actionParamsDir);
		Files.createDirectories(actionModulesDir);
		Files.createDirectories(actionResponsesDir);

		// JSpecify: every generated package is @NullMarked, so unannotated
		// parameters/returns are non-null by default and @Nullable marks the
		// genuinely optional values.
		var restDir = pkgDir.resolve("rest/");
		Files.createDirectories(restDir);
		for (var dir : List.of(pkgDir, commonDir, actionDir, actionCommonDir,
				actionParamsDir, actionModulesDir, actionResponsesDir, restDir)) {
			var rel = pkgDir.relativize(dir).toString().replace('\\', '.');
			var pkgName = rel.isEmpty() ? pkg : pkg + "." + rel.replace('/', '.');
			Files.createDirectories(dir);
			Files.writeString(dir.resolve("package-info.java"), """
				@NullMarked
				package %s;

				import org.jspecify.annotations.NullMarked;
				""".formatted(pkgName));
		}

		writeFormatted(commonDir.resolve(prefix + "NS.java"),
			GenNS.template(info, pkg, prefix));
		writeFormatted(commonDir.resolve(prefix + "Interwiki.java"),
			GenInterwiki.template(info, pkg, prefix));
		writeFormatted(commonDir.resolve(prefix + "UserGroup.java"),
			GenUserGroup.template(info, pkg, prefix));
		writeFormatted(pkgDir.resolve(prefix + "Site.java"),
			GenSite.template(cfg, pkg));

		// sorted module paths for deterministic output (Part 2 hardens this,
		// but the writer does it right from the start)
		var sorted = new TreeMap<>(modules);
		for (var m : sorted.values()) {
			writeFormatted(actionModulesDir.resolve(m.getJavaName() + ".java"),
				GenModule.template(cfg, m, pkg));
			for (var p : m.getParameters()) {
				if (p.requiresEnum())
					writeFormatted(actionParamsDir.resolve(p.getJavaType() + ".java"),
						GenParam.template(cfg, p, pkg));
			}
		}

		// REST API generated endpoints/models
		if(rest != null) {
			var writtenModels = new java.util.HashSet<String>();
			var writtenPackages = new java.util.HashSet<String>();
			for (var rm : rest.getModules()) {
				var restEndpointDir = pkgDir.resolve("rest/endpoints/" + rm.getPackageSuffix().replace('.', '/') + "/");
				var source = new java.util.ArrayList<Path>();
				source.add(restEndpointDir);
				for (var model : rm.getModels()) {
					var modelSuffix = model.getPackageSuffix() == null || model.getPackageSuffix().isBlank()
						? rm.getPackageSuffix() : model.getPackageSuffix();
					source.add(pkgDir.resolve("rest/models/" + modelSuffix.replace('.', '/') + "/"));
				}
				for (var dir : source) {
					if(!writtenPackages.add(dir.toString()))
						continue;
					var rel = pkgDir.relativize(dir).toString().replace('\\', '.');
					var pkgName = rel.isEmpty() ? pkg : pkg + "." + rel.replace('/', '.');
					Files.createDirectories(dir);
					Files.writeString(dir.resolve("package-info.java"), """
						@NullMarked
						package %s;

						import org.jspecify.annotations.NullMarked;
						""".formatted(pkgName));
				}
				for (var model : rm.getModels()) {
					var modelSuffix = model.getPackageSuffix() == null || model.getPackageSuffix().isBlank()
						? rm.getPackageSuffix() : model.getPackageSuffix();
					if(!writtenModels.add(modelSuffix + "/" + model.getName()))
						continue;
					var restModelDir = pkgDir.resolve("rest/models/" + modelSuffix.replace('.', '/') + "/");
					writeFormatted(restModelDir.resolve(model.getName() + ".java"),
						GenRestModel.template(model, pkg, prefix));
				}
				for (var op : rm.getOperations())
					writeFormatted(restEndpointDir.resolve(op.getClassName() + ".java"),
						GenRestOperation.template(cfg, op, pkg, prefix));
			}
		}

		// README: rendered markdown, NOT formatted (and not whitespace-collapsed;
		// the post-processor skips GenReadme). Rocker emits the newline after
		// the @args line, so strip the leading blank lines it produces.
		Files.writeString(outDir.resolve("README.md"),
			GenReadme.template(cfg, pkg, version)
				.render(StringBuilderOutput.FACTORY)
				.toString().stripLeading());
	}

	private void writeFormatted(Path target, com.fizzed.rocker.RockerModel model)
			throws IOException {
		Files.writeString(target,
			formatJava(model.render(StringBuilderOutput.FACTORY).toString()));
	}

	private static String readResource(String path) {
		try (InputStream in = ProjectWriter.class.getResourceAsStream(path)) {
			if (in == null)
				throw new IOException("Resource not found on classpath: " + path);
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
