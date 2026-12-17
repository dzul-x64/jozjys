package dev.jozjyx.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.jozjyx.domain.model.Entry;
import dev.jozjyx.domain.model.EntryCollection;
import dev.jozjyx.domain.model.Idea;
import dev.jozjyx.domain.model.InboxEntry;
import dev.jozjyx.domain.model.Note;
import dev.jozjyx.domain.model.Priority;
import dev.jozjyx.domain.model.Reference;
import dev.jozjyx.domain.model.Task;
import dev.jozjyx.domain.model.Workspace;
import java.time.LocalDate;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class WorkspaceCodecTest {

  private final WorkspaceCodec codec = new WorkspaceCodec();

  private Workspace sampleWorkspace() {
    Workspace workspace = new Workspace();
    EntryCollection academic = workspace.createCollection("Academic");
    EntryCollection development = workspace.createCollection("Development");

    workspace.save(new InboxEntry("Call the dentist tomorrow"));

    Task task = new Task("Finish report", "Write the final section");
    task.setPriority(Priority.HIGH);
    task.setDeadline(LocalDate.of(2026, 5, 1));
    task.start();
    task.archive();
    workspace.save(task);

    Note note = new Note("Streams", "map, filter, reduce");
    note.addTag("java");
    note.addToCollection(development.getId());
    workspace.save(note);

    Idea idea = new Idea("Offline mode", "Cache locally");
    idea.setSupportingInfo("Use NIO");
    idea.addToCollection(academic.getId());
    workspace.save(idea);

    workspace.save(
        new Reference("Lanterna docs", "https://github.com/mabe02/lanterna", "TUI library"));

    workspace.link(note.getId(), idea.getId());
    return workspace;
  }

  /** Renders every persisted attribute so a round trip can be compared as one value. */
  private static String state(Entry entry) {
    StringBuilder text =
        new StringBuilder()
            .append(entry.type())
            .append('|')
            .append(entry.getTitle())
            .append('|')
            .append(entry.getCreatedAt())
            .append('|')
            .append(entry.getModifiedAt())
            .append('|')
            .append(entry.getStatus())
            .append('|')
            .append(entry.getTags())
            .append('|')
            .append(entry.getCollectionIds())
            .append('|')
            .append(entry.getLinkedEntryIds());
    if (entry instanceof InboxEntry inbox) {
      text.append('|').append(inbox.getContent());
    } else if (entry instanceof Task task) {
      text.append('|')
          .append(task.getDescription())
          .append('|')
          .append(task.getPriority())
          .append('|')
          .append(task.getDeadline())
          .append('|')
          .append(task.getTaskStatus());
    } else if (entry instanceof Note note) {
      text.append('|').append(note.getContent());
    } else if (entry instanceof Idea idea) {
      text.append('|').append(idea.getContent()).append('|').append(idea.getSupportingInfo());
    } else if (entry instanceof Reference reference) {
      text.append('|').append(reference.getUri()).append('|').append(reference.getContent());
    }
    return text.toString();
  }

  @Test
  void roundTripsEveryEntryTypeAndRelationship() {
    Workspace original = sampleWorkspace();

    Workspace decoded = codec.decode(codec.encode(original));
    decoded.validate();

    assertEquals(original.entryCount(), decoded.entryCount());
    assertEquals(original.collections().size(), decoded.collections().size());
    assertEquals(original.links().size(), decoded.links().size());
    for (Entry entry : original.findAll()) {
      assertEquals(state(entry), state(decoded.requireEntry(entry.getId())));
    }
    for (EntryCollection collection : original.collections()) {
      EntryCollection decodedCollection = decoded.requireCollection(collection.getId());
      assertEquals(collection.getName(), decodedCollection.getName());
      assertEquals(collection.getCreatedAt(), decodedCollection.getCreatedAt());
      assertEquals(collection.getModifiedAt(), decodedCollection.getModifiedAt());
    }
  }

  @Test
  void emptyWorkspaceRoundTrips() {
    Workspace decoded = codec.decode(codec.encode(new Workspace()));
    assertEquals(0, decoded.entryCount());
  }

  @Test
  void rejectsUnsupportedSchemaVersion() {
    byte[] bytes = codec.encode(new Workspace());
    bytes[7] = 99;

    assertThrows(UnsupportedSchemaVersionException.class, () -> codec.decode(bytes));
  }

  @Test
  void rejectsTruncatedData() {
    byte[] bytes = codec.encode(sampleWorkspace());
    byte[] truncated = Arrays.copyOf(bytes, bytes.length - 3);

    assertThrows(CorruptedWorkspaceException.class, () -> codec.decode(truncated));
  }

  @Test
  void rejectsCorruptedPayload() {
    byte[] bytes = codec.encode(sampleWorkspace());
    bytes[bytes.length / 2] ^= 0x7F;

    assertThrows(CorruptedWorkspaceException.class, () -> codec.decode(bytes));
  }

  @Test
  void rejectsInvalidMagicIdentifier() {
    byte[] bytes = codec.encode(new Workspace());
    bytes[0] = 0;

    assertThrows(CorruptedWorkspaceException.class, () -> codec.decode(bytes));
  }

  @Test
  void rejectsTrailingGarbage() {
    byte[] bytes = codec.encode(new Workspace());
    byte[] extended = Arrays.copyOf(bytes, bytes.length + 1);

    assertThrows(CorruptedWorkspaceException.class, () -> codec.decode(extended));
  }
}
