package dev.jozjyx.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.jozjyx.application.JozjyxService;
import dev.jozjyx.domain.model.Entry;
import dev.jozjyx.domain.model.EntryType;
import dev.jozjyx.domain.model.InboxEntry;
import dev.jozjyx.domain.model.Note;
import dev.jozjyx.domain.model.Workspace;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BinaryWorkspaceRepositoryIT {

  @TempDir Path tempDir;

  private static Workspace workspaceWithNote(String title) {
    Workspace workspace = new Workspace();
    workspace.save(new Note(title, "Body"));
    return workspace;
  }

  @Test
  void savedWorkspaceSurvivesRepositoryRecreation() {
    Path directory = tempDir.resolve("data");
    BinaryWorkspaceRepository first = new BinaryWorkspaceRepository(directory);
    first.save(workspaceWithNote("Persisted"));
    assertTrue(first.exists());

    BinaryWorkspaceRepository second = new BinaryWorkspaceRepository(directory);
    Workspace loaded = second.load();

    assertEquals(1, loaded.entryCount());
    assertEquals("Persisted", loaded.findAll().get(0).getTitle());
  }

  @Test
  void missingDataLoadsEmptyWorkspace() {
    BinaryWorkspaceRepository repository = new BinaryWorkspaceRepository(tempDir.resolve("empty"));

    assertFalse(repository.exists());
    assertTrue(repository.load().isEmpty());
  }

  @Test
  void failedWritePreservesPreviousSnapshot() throws IOException {
    Path directory = tempDir.resolve("readonly");
    Files.createDirectories(directory);
    BinaryWorkspaceRepository repository = new BinaryWorkspaceRepository(directory);
    repository.save(workspaceWithNote("Original"));

    Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("r-xr-xr-x"));
    try {
      assertThrows(PersistenceException.class, () -> repository.save(workspaceWithNote("Changed")));
    } finally {
      Files.setPosixFilePermissions(directory, PosixFilePermissions.fromString("rwxr-xr-x"));
    }

    assertEquals("Original", repository.load().findAll().get(0).getTitle());
  }

  @Test
  void corruptedDataIsDetectedAndBackupCanBeRecovered() throws IOException {
    Path directory = tempDir.resolve("backup");
    BinaryWorkspaceRepository repository = new BinaryWorkspaceRepository(directory);
    repository.save(workspaceWithNote("First"));
    repository.save(workspaceWithNote("Second"));
    Files.write(repository.dataFile(), new byte[] {1, 2, 3});

    assertThrows(CorruptedWorkspaceException.class, repository::load);

    Workspace recovered = repository.recoverFromBackup();
    assertEquals("First", recovered.findAll().get(0).getTitle());
    assertFalse(repository.load().isEmpty());
  }

  @Test
  void recoveryWithoutBackupFailsExplicitly() {
    BinaryWorkspaceRepository repository = new BinaryWorkspaceRepository(tempDir.resolve("nobak"));

    assertThrows(CorruptedWorkspaceException.class, repository::recoverFromBackup);
  }

  @Test
  void secondInstanceCannotLockTheSameDirectory() {
    Path directory = tempDir.resolve("lock");

    try (WorkspaceLock first = WorkspaceLock.acquire(directory)) {
      assertNotNull(first);
      assertThrows(WorkspaceLockedException.class, () -> WorkspaceLock.acquire(directory));
    }

    assertDoesNotThrow(
        () -> {
          try (WorkspaceLock again = WorkspaceLock.acquire(directory)) {
            assertNotNull(again);
          }
        });
  }

  @Test
  void captureToTaskWorkflowSurvivesRestart() {
    Path directory = tempDir.resolve("workflow");
    JozjyxService service =
        new JozjyxService(new BinaryWorkspaceRepository(directory), Clock.systemUTC());
    InboxEntry captured = service.capture("Read the manual");

    service.convert(captured.getId(), EntryType.TASK);
    service.addTag(captured.getId(), "reading");

    JozjyxService restarted =
        new JozjyxService(new BinaryWorkspaceRepository(directory), Clock.systemUTC());
    Entry reloaded = restarted.entry(captured.getId()).orElseThrow();
    assertEquals(EntryType.TASK, reloaded.type());
    assertTrue(reloaded.getTags().contains("reading"));
  }

  @Test
  void exportFormatsCanBeWrittenAndBinaryExportReadBack() throws IOException {
    BinaryWorkspaceRepository repository =
        new BinaryWorkspaceRepository(tempDir.resolve("interchange"));
    repository.save(workspaceWithNote("Exported"));

    Path binary = tempDir.resolve("out/workspace.dat");
    Path markdown = tempDir.resolve("out/workspace.md");
    Path snapshot = tempDir.resolve("out/snapshot.ser");
    repository.writeTo(binary, repository.load());
    repository.writeMarkdownTo(markdown, repository.load());
    repository.writeSerializedSnapshotTo(snapshot, repository.load());

    assertTrue(Files.exists(binary));
    assertTrue(Files.readString(markdown).contains("# Jozjyx export"));
    assertTrue(Files.size(snapshot) > 0);
    assertEquals("Exported", repository.readFrom(binary).findAll().get(0).getTitle());
  }
}
