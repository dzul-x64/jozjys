package dev.jozjyx.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import dev.jozjyx.domain.model.Note;
import dev.jozjyx.domain.model.Workspace;
import java.io.ObjectInputFilter;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SnapshotSerializerTest {

  @TempDir Path tempDir;

  @Test
  void roundTripsAnIsolatedSnapshot() throws Exception {
    Workspace workspace = new Workspace();
    workspace.save(new Note("Title", "Body"));
    workspace.createCollection("Work");
    Path file = tempDir.resolve("snapshot.ser");
    SnapshotSerializer serializer = new SnapshotSerializer();

    serializer.write(workspace, file);
    SnapshotSerializer.SnapshotPayload payload = serializer.read(file);

    assertEquals(SnapshotSerializer.FORMAT, payload.format());
    assertEquals(1, payload.entries().size());
    assertEquals("Title", payload.entries().get(0).title());
    assertEquals("Work", payload.collections().get(0));
  }

  @Test
  void deserializationFilterRejectsUnexpectedClasses() {
    ObjectInputFilter filter = SnapshotSerializer.filter();

    assertSame(
        ObjectInputFilter.Status.ALLOWED,
        filter.checkInput(info(SnapshotSerializer.SnapshotPayload.class)));
    assertSame(ObjectInputFilter.Status.ALLOWED, filter.checkInput(info(String.class)));
    assertSame(ObjectInputFilter.Status.REJECTED, filter.checkInput(info(Thread.class)));
    assertSame(ObjectInputFilter.Status.UNDECIDED, filter.checkInput(info(null)));
  }

  private static ObjectInputFilter.FilterInfo info(Class<?> type) {
    return new ObjectInputFilter.FilterInfo() {
      @Override
      public long depth() {
        return 0;
      }

      @Override
      public long references() {
        return 0;
      }

      @Override
      public long arrayLength() {
        return -1;
      }

      @Override
      public Class<?> serialClass() {
        return type;
      }

      @Override
      public long streamBytes() {
        return 0;
      }
    };
  }
}
