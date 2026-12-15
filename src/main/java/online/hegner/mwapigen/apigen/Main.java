package online.hegner.mwapigen.apigen;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;

import online.hegner.mwapigen.apigen.project.ProjectWriter;

import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;

@Command(
	name = "api-generator",
	mixinStandardHelpOptions = true,
	description = "Generates a Maven MediaWiki API client library from a YAML config."
)
public class Main implements Runnable {

	@Option(names = "--config", required = true, description = "Path to the YAML config file.")
	Path config;

	@Option(names = "--out", description = "Output directory. Default: output/<config-name>.")
	Path out;

	@Option(names = "--date", description = "yyyyMMdd date part for the version (default: today).")
	String date;

	@Option(names = "--skip-compile-check", description = "Do not compile the generated project after generation.")
	boolean skipCompileCheck;

	@Option(names = "--cache-dir", description = "Directory for cached API responses. Caching is only used when this is set.")
	Path cacheDir;

	@Override
	public void run() {
		var cfg = Config.load(config);
		var datePart = date == null
			? LocalDate.now().format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE)
			: date;
		var target = out == null ? Path.of("output", cfg.name()) : out;
		System.out.println("Generating "+cfg.artifactId()+" "+cfg.version(datePart)
			+" for "+cfg.wikis().size()+" wiki(s) into "+target);

		var gen = cacheDir != null ? Generator.productionCached(cacheDir) : Generator.production();
		if (cacheDir != null)
			System.out.println("Using API response cache: " + cacheDir.toAbsolutePath());
		var info = gen.fetchSiteinfo(cfg);
		var modules = gen.fetchModules(cfg);
		var rest = gen.fetchRest(cfg);
		var writer = new ProjectWriter();
		try {
			writer.write(cfg, target, datePart, info, modules, rest);
		} catch (IOException e) {
			throw new RuntimeException("Failed to write generated project", e);
		}
		System.out.println("Generated "+cfg.artifactId()+" "+cfg.version(datePart)
			+" at "+target+" ("+modules.size()+" modules)");

		if (!skipCompileCheck) {
			System.out.println("Compile check...");
			int code;
			try {
				// "clean" is required: generation rewrites every source, and
				// maven-compiler-plugin's incremental state is unreliable after
				// a failed run (it may skip compilation of broken output)
				code = new ProcessBuilder("mvn", "-B", "-f",
						target.resolve("pom.xml").toString(), "clean", "compile")
					.inheritIO().start().waitFor();
			} catch (IOException e) {
				throw new RuntimeException("Failed to launch mvn for compile check", e);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new RuntimeException("Compile check interrupted", e);
			}
			if (code != 0) {
				System.err.println("Generated project failed to compile");
				System.exit(1);
			}
			System.out.println("Compile check passed");
		}
	}

	public static void main(String... args) {
		int code = new CommandLine(new Main()).execute(args);
		System.exit(code);
	}
}
