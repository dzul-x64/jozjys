package dev.jozjyx.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AppPathsTest {

  private static final Path HOME = Path.of("/home/user");

  @Test
  void cliOverrideWinsOverEverything() {
    assertEquals(
        Path.of("/cli").toAbsolutePath(),
        AppPaths.resolve(
            "/cli", Map.of("JOZJYX_DATA_DIR", "/env", "XDG_DATA_HOME", "/xdg"), "Linux", HOME));
  }

  @Test
  void environmentOverrideWinsOverPlatformDefault() {
    assertEquals(
        Path.of("/env").toAbsolutePath(),
        AppPaths.resolve(null, Map.of("JOZJYX_DATA_DIR", "/env"), "Linux", HOME));
  }

  @Test
  void linuxUsesXdgDataHomeWhenSet() {
    assertEquals(
        Path.of("/xdg/jozjyx").toAbsolutePath(),
        AppPaths.resolve(null, Map.of("XDG_DATA_HOME", "/xdg"), "Linux", HOME));
  }

  @Test
  void linuxFallsBackToLocalShare() {
    assertEquals(
        HOME.resolve(".local/share/jozjyx").toAbsolutePath(),
        AppPaths.resolve(null, Map.of(), "Linux", HOME));
  }

  @Test
  void windowsUsesAppData() {
    assertEquals(
        Path.of("C:/Users/user/AppData/Roaming/jozjyx").toAbsolutePath(),
        AppPaths.resolve(
            null, Map.of("APPDATA", "C:/Users/user/AppData/Roaming"), "Windows 11", HOME));
  }

  @Test
  void macUsesApplicationSupport() {
    assertEquals(
        HOME.resolve("Library/Application Support/jozjyx").toAbsolutePath(),
        AppPaths.resolve(null, Map.of(), "Mac OS X", HOME));
  }
}
