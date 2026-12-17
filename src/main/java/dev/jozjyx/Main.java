package dev.jozjyx;

import dev.jozjyx.application.JozjyxService;
import dev.jozjyx.domain.model.Workspace;
import dev.jozjyx.infrastructure.persistence.AppPaths;
import dev.jozjyx.infrastructure.persistence.BinaryWorkspaceRepository;
import dev.jozjyx.infrastructure.persistence.CorruptedWorkspaceException;
import dev.jozjyx.infrastructure.persistence.PersistenceException;
import dev.jozjyx.infrastructure.persistence.WorkspaceLock;
import dev.jozjyx.infrastructure.persistence.WorkspaceLockedException;
import dev.jozjyx.presentation.JozjyxTui;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.FileHandler;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

/** Composition root: parses options, wires infrastructure, application and presentation. */
public final class Main {

  private static final Logger LOGGER = Logger.getLogger(Main.class.getName());
  private static final Logger ROOT_LOGGER = Logger.getLogger("");
  private static final Logger APP_LOGGER = Logger.getLogger("dev.jozjyx");

  private Main() {}

  public static void main(String[] args) {
    CliOptions options;
    try {
      options = CliOptions.parse(args);
    } catch (IllegalArgumentException e) {
      System.err.println("Error: " + e.getMessage());
      System.err.println(CliOptions.usage());
      System.exit(2);
      return;
    }
    if (options.help()) {
      System.out.println(CliOptions.usage());
      return;
    }
    Path dataDirectory =
        AppPaths.dataDirectory(
            options.dataDirectory() == null ? null : options.dataDirectory().toString());
    Handler logHandler = configureLogging(dataDirectory);
    int exitCode;
    try {
      exitCode = run(options, dataDirectory);
    } finally {
      if (logHandler != null) {
        logHandler.close();
      }
    }
    if (exitCode != 0) {
      System.exit(exitCode);
    }
  }

  private static int run(CliOptions options, Path dataDirectory) {
    try (WorkspaceLock lock = WorkspaceLock.acquire(dataDirectory)) {
      BinaryWorkspaceRepository repository = new BinaryWorkspaceRepository(dataDirectory);
      if (options.recover()) {
        repository.recoverFromBackup();
      }
      if (options.importFile() != null) {
        return runImport(options.importFile(), repository);
      }
      if (options.exportFile() != null) {
        repository.writeTo(options.exportFile(), repository.load());
        System.out.println("Workspace exported to " + options.exportFile().toAbsolutePath());
        return 0;
      }
      if (options.exportMarkdownFile() != null) {
        repository.writeMarkdownTo(options.exportMarkdownFile(), repository.load());
        System.out.println("Markdown exported to " + options.exportMarkdownFile().toAbsolutePath());
        return 0;
      }
      if (options.snapshotFile() != null) {
        repository.writeSerializedSnapshotTo(options.snapshotFile(), repository.load());
        System.out.println("Snapshot written to " + options.snapshotFile().toAbsolutePath());
        return 0;
      }
      JozjyxService service = new JozjyxService(repository);
      new JozjyxTui(service).run();
      return 0;
    } catch (WorkspaceLockedException e) {
      System.err.println("Another Jozjyx instance is already running.");
      System.err.println(e.getMessage());
      return 1;
    } catch (CorruptedWorkspaceException e) {
      System.err.println("Workspace data is damaged: " + e.getMessage());
      System.err.println("A backup may be available. Run again with --recover to restore it.");
      return 1;
    } catch (PersistenceException e) {
      System.err.println("Storage error: " + e.getMessage());
      return 1;
    } catch (IOException e) {
      System.err.println("Terminal error: " + e.getMessage());
      return 1;
    } catch (RuntimeException e) {
      System.err.println("Unexpected error: " + e.getMessage());
      LOGGER.log(Level.SEVERE, "Unhandled failure", e);
      return 1;
    }
  }

  /**
   * Import replaces the workspace after preserving the previous one as {@code
   * workspace.before-import.bak}; the imported file is fully validated before anything is written,
   * so a bad file cannot corrupt existing data.
   */
  private static int runImport(Path source, BinaryWorkspaceRepository repository) {
    Workspace incoming = repository.readFrom(source);
    Workspace current = repository.load();
    Path backup = repository.directory().resolve("workspace.before-import.bak");
    repository.writeTo(backup, current);
    repository.save(incoming);
    System.out.println(
        "Imported " + incoming.entryCount() + " entries from " + source.toAbsolutePath());
    System.out.println("Previous workspace saved to " + backup);
    return 0;
  }

  /** File logging only: a console handler would corrupt the TUI. Returns null when unavailable. */
  private static Handler configureLogging(Path dataDirectory) {
    try {
      Path logs = AppPaths.logsDirectory(dataDirectory);
      Files.createDirectories(logs);
      for (Handler handler : ROOT_LOGGER.getHandlers()) {
        ROOT_LOGGER.removeHandler(handler);
      }
      FileHandler fileHandler =
          new FileHandler(logs.resolve("jozjyx.%g.log").toString(), 1_000_000, 3, true);
      fileHandler.setFormatter(new SimpleFormatter());
      fileHandler.setLevel(Level.INFO);
      APP_LOGGER.setUseParentHandlers(false);
      APP_LOGGER.setLevel(Level.INFO);
      APP_LOGGER.addHandler(fileHandler);
      return fileHandler;
    } catch (IOException | SecurityException e) {
      System.err.println("Warning: file logging is unavailable: " + e.getMessage());
      return null;
    }
  }
}
