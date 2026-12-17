package dev.jozjyx.infrastructure.persistence;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;

/** Resolves the platform-appropriate application data directory. */
public final class AppPaths {

  public static final String ENV_OVERRIDE = "JOZJYX_DATA_DIR";
  public static final String APP_DIRECTORY_NAME = "jozjyx";

  private AppPaths() {}

  /** CLI override wins over the environment variable, which wins over the platform default. */
  public static Path dataDirectory(String cliOverride) {
    return resolve(
        cliOverride,
        System.getenv(),
        System.getProperty("os.name", ""),
        Path.of(System.getProperty("user.home", ".")));
  }

  public static Path logsDirectory(Path dataDirectory) {
    return dataDirectory.resolve("logs");
  }

  static Path resolve(String cliOverride, Map<String, String> env, String osName, Path home) {
    if (cliOverride != null && !cliOverride.isBlank()) {
      return Path.of(cliOverride.trim()).toAbsolutePath();
    }
    String fromEnv = env.get(ENV_OVERRIDE);
    if (fromEnv != null && !fromEnv.isBlank()) {
      return Path.of(fromEnv.trim()).toAbsolutePath();
    }
    String os = osName.toLowerCase(Locale.ROOT);
    Path base;
    if (os.contains("win")) {
      String appData = env.get("APPDATA");
      base =
          appData != null && !appData.isBlank()
              ? Path.of(appData)
              : home.resolve("AppData").resolve("Roaming");
    } else if (os.contains("mac") || os.contains("darwin")) {
      base = home.resolve("Library").resolve("Application Support");
    } else {
      String xdgDataHome = env.get("XDG_DATA_HOME");
      base =
          xdgDataHome != null && !xdgDataHome.isBlank()
              ? Path.of(xdgDataHome)
              : home.resolve(".local").resolve("share");
    }
    return base.resolve(APP_DIRECTORY_NAME).toAbsolutePath();
  }
}
