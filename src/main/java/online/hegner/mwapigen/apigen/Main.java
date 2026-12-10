package online.hegner.mwapigen.apigen;

import java.nio.file.Path;
import java.time.LocalDate;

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

	@Override
	public void run() {
		var cfg = Config.load(config);
		var datePart = date == null
			? LocalDate.now().format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE)
			: date;
		var target = out == null ? Path.of("output", cfg.name()) : out;
		System.out.println("Generating "+cfg.artifactId()+" "+cfg.version(datePart)
			+" for "+cfg.wikis().size()+" wiki(s) into "+target);
		// generation is wired in a later task
		System.out.println("Nothing generated yet (pipeline not wired).");
	}

	public static void main(String... args) {
		int code = new CommandLine(new Main()).execute(args);
		System.exit(code);
	}
}
