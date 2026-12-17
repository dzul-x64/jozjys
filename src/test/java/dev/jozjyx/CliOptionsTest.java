package dev.jozjyx;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class CliOptionsTest {

  @Test
  void defaultsHaveNoOverrides() {
    CliOptions options = CliOptions.parse(new String[] {});

    assertNull(options.dataDirectory());
    assertFalse(options.recover());
    assertFalse(options.help());
    assertNull(options.importFile());
    assertNull(options.exportFile());
    assertNull(options.exportMarkdownFile());
    assertNull(options.snapshotFile());
  }

  @Test
  void parsesDataDirectoryInBothForms() {
    assertEquals(
        Path.of("/tmp/a"), CliOptions.parse(new String[] {"--data-dir", "/tmp/a"}).dataDirectory());
    assertEquals(
        Path.of("/tmp/b"), CliOptions.parse(new String[] {"--data-dir=/tmp/b"}).dataDirectory());
  }

  @Test
  void parsesHeadlessOperations() {
    CliOptions options =
        CliOptions.parse(
            new String[] {
              "--export", "out.dat",
              "--export-md", "out.md",
              "--import", "in.dat",
              "--snapshot", "snap.ser",
              "--recover"
            });

    assertEquals(Path.of("out.dat"), options.exportFile());
    assertEquals(Path.of("out.md"), options.exportMarkdownFile());
    assertEquals(Path.of("in.dat"), options.importFile());
    assertEquals(Path.of("snap.ser"), options.snapshotFile());
    assertTrue(options.recover());
  }

  @Test
  void rejectsUnknownArgument() {
    assertThrows(
        IllegalArgumentException.class, () -> CliOptions.parse(new String[] {"--nonsense"}));
  }

  @Test
  void rejectsOptionWithoutValue() {
    assertThrows(
        IllegalArgumentException.class, () -> CliOptions.parse(new String[] {"--data-dir"}));
    assertThrows(IllegalArgumentException.class, () -> CliOptions.parse(new String[] {"--export"}));
  }

  @Test
  void usageMentionsEverySupportedOption() {
    String usage = CliOptions.usage();

    assertTrue(usage.contains("--data-dir"));
    assertTrue(usage.contains("--recover"));
    assertTrue(usage.contains("--export"));
    assertTrue(usage.contains("--import"));
    assertTrue(usage.contains("--snapshot"));
  }
}
