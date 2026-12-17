package dev.jozjyx;

import java.nio.file.Path;

/** Parsed command-line options. */
public record CliOptions(
    Path dataDirectory,
    boolean recover,
    boolean help,
    Path exportFile,
    Path exportMarkdownFile,
    Path importFile,
    Path snapshotFile) {

  public static CliOptions parse(String[] args) {
    Path dataDirectory = null;
    boolean recover = false;
    boolean help = false;
    Path exportFile = null;
    Path exportMarkdownFile = null;
    Path importFile = null;
    Path snapshotFile = null;
    for (int index = 0; index < args.length; index++) {
      String argument = args[index];
      switch (argument) {
        case "--help", "-h" -> help = true;
        case "--recover" -> recover = true;
        case "--data-dir" -> dataDirectory = pathValue(args, ++index, "--data-dir");
        case "--export" -> exportFile = pathValue(args, ++index, "--export");
        case "--export-md" -> exportMarkdownFile = pathValue(args, ++index, "--export-md");
        case "--import" -> importFile = pathValue(args, ++index, "--import");
        case "--snapshot" -> snapshotFile = pathValue(args, ++index, "--snapshot");
        default -> {
          if (argument.startsWith("--data-dir=")) {
            dataDirectory = inlineValue(argument, "--data-dir");
          } else if (argument.startsWith("--export=")) {
            exportFile = inlineValue(argument, "--export");
          } else if (argument.startsWith("--export-md=")) {
            exportMarkdownFile = inlineValue(argument, "--export-md");
          } else if (argument.startsWith("--import=")) {
            importFile = inlineValue(argument, "--import");
          } else if (argument.startsWith("--snapshot=")) {
            snapshotFile = inlineValue(argument, "--snapshot");
          } else {
            throw new IllegalArgumentException("Unknown argument: " + argument);
          }
        }
      }
    }
    return new CliOptions(
        dataDirectory, recover, help, exportFile, exportMarkdownFile, importFile, snapshotFile);
  }

  private static Path pathValue(String[] args, int index, String option) {
    if (index >= args.length) {
      throw new IllegalArgumentException(option + " requires a path");
    }
    return Path.of(args[index]);
  }

  private static Path inlineValue(String argument, String option) {
    String value = argument.substring(option.length() + 1);
    if (value.isBlank()) {
      throw new IllegalArgumentException(option + " requires a path");
    }
    return Path.of(value);
  }

  public static String usage() {
    return
    """
        Jozjyx - local-first personal information and task manager

        Usage: java -jar jozjyx.jar [options]

        Options:
          --data-dir <path>   Use a specific data directory
                              (default: $JOZJYX_DATA_DIR or the platform data directory)
          --recover           Restore the workspace from the last backup snapshot
          --export <path>     Export the workspace in the binary format and exit
          --export-md <path>  Export the workspace as Markdown and exit
          --import <path>     Replace the workspace with an exported file and exit
                              (the previous workspace is kept as workspace.before-import.bak)
          --snapshot <path>   Write the isolated Java Serialization snapshot and exit
          -h, --help          Show this help
        """;
  }
}
