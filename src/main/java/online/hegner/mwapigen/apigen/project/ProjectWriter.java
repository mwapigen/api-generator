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

import io.github.classgraph.ClassGraph;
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
 * directory; runtime templates are discovered with ClassGraph;</li>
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
	 * Runtime templates under {@code src/main/resources/runtime}, discovered
	 * from the classpath and returned in deterministic path order.
	 */
	public static List<String> runtimeTemplates() {
		try (var scan = new ClassGraph().acceptPaths("runtime").scan()) {
			return scan.getAllResources().getPaths().stream()
				.filter(path -> path.startsWith("runtime/") && path.endsWith(".java.tpl"))
				.distinct()
				.sorted()
				.toList();
		}
	}

	/** replaces the runtime template token {{PACKAGE}} */
	public static String substitute(String content, String pkg) {
		return content.replace("{{PACKAGE}}", pkg);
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
		cleanOutputDirectory(outDir);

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

		Files.writeString(outDir.resolve("CHANGELOG.md"),
			readResource("/templates/CHANGELOG.md"));

		var workflowsDir = outDir.resolve(".github/workflows");
		Files.createDirectories(workflowsDir);
		Files.writeString(workflowsDir.resolve("publish.yml"),
			readResource("/templates/publish.yml.tpl"));
		Files.writeString(workflowsDir.resolve("regenerate.yml"),
			readResource("/templates/regenerate.yml.tpl"));

		// Let Lombok copy JSpecify nullness annotations from fields to the
		// getters/setters/constructor parameters it generates.
		Files.writeString(outDir.resolve("lombok.config"), """
			config.stopBubbling = true
			lombok.copyableAnnotations += org.jspecify.annotations.Nullable
			lombok.copyableAnnotations += org.jspecify.annotations.NonNull
			""");

		Files.writeString(outDir.resolve(".gitignore"), """
			/target/
			/.settings
			.classpath
			.project
			""");

		var srcRoot = outDir.resolve("src/main/java");
		var pkgDir = srcRoot.resolve(pkg.replace('.', '/') + "/");
		Files.createDirectories(pkgDir);

		// static runtime classes: substituted, NOT formatted (pre-formatted).
		// The resource subdirectories map 1:1 to the output packages
		// (common/, responses/); ApiExecutor and MediaWikiClient land in the
		// root package next to the generated Site enum.
		for (var tpl : runtimeTemplates()) {
			var rel = tpl.substring("runtime/".length()).replace(".tpl", "");
			var target = pkgDir.resolve(rel);
			Files.createDirectories(target.getParent());
			Files.writeString(target, substitute(readResource("/" + tpl), pkg));
		}

		// generated enums and modules: rendered + formatted. The templates
		// take the ROOT package and emit their own package declarations
		// (modules in <pkg>.action.modules, parameter enums in
		// <pkg>.action.parameters, NS/Interwiki/UserGroup in <pkg>.common,
		// Site in <pkg>; module-info declares the named client module).
		var commonDir = pkgDir.resolve("common/");
		Files.createDirectories(commonDir);
		var pageRefDir = commonDir.resolve("pageref/");
		Files.createDirectories(pageRefDir);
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
		for (var dir : List.of(pkgDir, commonDir, pageRefDir, actionDir, actionCommonDir,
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

		writeFormatted(commonDir.resolve("NS.java"),
			GenNS.template(info, pkg));
		writeFormatted(commonDir.resolve("Interwiki.java"),
			GenInterwiki.template(info, pkg));
		writeFormatted(commonDir.resolve("UserGroup.java"),
			GenUserGroup.template(info, pkg));
		writeFormatted(pkgDir.resolve("Site.java"),
			GenSite.template(cfg, info, pkg));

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
						GenRestModel.template(model, pkg));
				}
				for (var op : rm.getOperations())
					writeFormatted(restEndpointDir.resolve(op.getClassName() + ".java"),
						GenRestOperation.template(cfg, op, pkg));
			}
		}

		writeModuleInfo(pkg, srcRoot, pkgDir);

		// README: rendered markdown, NOT formatted (and not whitespace-collapsed;
		// the post-processor skips GenReadme). Rocker emits the newline after
		// the @args line, so strip the leading blank lines it produces.
		Files.writeString(outDir.resolve("README.md"),
			GenReadme.template(cfg, pkg, version)
				.render(StringBuilderOutput.FACTORY)
				.toString().stripLeading());
	}

	private void writeModuleInfo(String pkg, Path srcRoot, Path pkgDir) throws IOException {
		var packages = new java.util.ArrayList<String>();
		try (var walk = Files.walk(pkgDir)) {
			walk.filter(p -> p.getFileName().toString().equals("package-info.java"))
				.forEach(p -> {
					var rel = pkgDir.relativize(p.getParent()).toString()
						.replace('\\', '.').replace('/', '.');
					packages.add(rel.isEmpty() ? pkg : pkg + "." + rel);
				});
		}
		packages.sort(String::compareTo);
		var sb = new StringBuilder();
		sb.append("module ").append(pkg).append(" {\n");
		sb.append("\trequires transitive com.fasterxml.jackson.annotation;\n");
		sb.append("\trequires transitive tools.jackson.core;\n");
		sb.append("\trequires transitive tools.jackson.databind;\n");
		sb.append("\trequires org.apache.httpcomponents.client5.httpclient5;\n");
		sb.append("\trequires org.apache.httpcomponents.core5.httpcore5;\n");
		sb.append("\trequires org.apache.commons.lang3;\n");
		sb.append("\trequires org.slf4j;\n");
		sb.append("\trequires transitive org.jspecify;\n");
		sb.append("\trequires static lombok;\n");
		sb.append("\n");
		for (var p : packages)
			sb.append("\texports ").append(p).append(";\n");
		sb.append("\n");
		for (var p : packages)
			sb.append("\topens ").append(p).append(" to tools.jackson.databind;\n");
		sb.append("}\n");
		Files.writeString(srcRoot.resolve("module-info.java"), sb.toString());
	}

	private void cleanOutputDirectory(Path outDir) throws IOException {
		if (isGitRepo(outDir) && cleanGitTrackedFiles(outDir)) {
			pruneEmptyDirectories(outDir.resolve("src/main/java"));
			return;
		}
		try (var children = Files.list(outDir)) {
			for (var child : children.toList()) {
				var name = child.getFileName().toString();
				if ("config.yaml".equals(name))
					continue;
				FileUtils.deleteQuietly(child.toFile());
			}
		}
	}

	static boolean isGitRepo(Path outDir) {
		return Files.exists(outDir.resolve(".git"));
	}

	private boolean cleanGitTrackedFiles(Path outDir) {
		try {
			var process = new ProcessBuilder("git", "-C", outDir.toAbsolutePath().toString(), "ls-files", "-z")
				.redirectError(ProcessBuilder.Redirect.DISCARD)
				.start();
			var bytes = process.getInputStream().readAllBytes();
			int exitCode = process.waitFor();
			if (exitCode != 0) {
				log.warn("git ls-files exited with code {}", exitCode);
				return false;
			}
			var output = new String(bytes, StandardCharsets.UTF_8);
			if (!output.isEmpty()) {
				var files = output.split("\0");
				for (var file : files) {
					if (file.isBlank() || "config.yaml".equals(file))
						continue;
					var path = outDir.resolve(file);
					Files.deleteIfExists(path);
				}
			}
			return true;
		} catch (Exception e) {
			log.warn("Failed to clean git tracked files: {}", e.getMessage());
			return false;
		}
	}

	private void pruneEmptyDirectories(Path dir) {
		if (!Files.isDirectory(dir))
			return;
		try (var stream = Files.walk(dir)) {
			var dirs = stream
				.filter(Files::isDirectory)
				.sorted((a, b) -> Integer.compare(b.getNameCount(), a.getNameCount()))
				.toList();
			for (var d : dirs) {
				if (d.equals(dir))
					continue;
				try (var entries = Files.list(d)) {
					if (entries.findFirst().isEmpty()) {
						Files.deleteIfExists(d);
					}
				} catch (IOException ignored) {}
			}
		} catch (IOException ignored) {}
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
