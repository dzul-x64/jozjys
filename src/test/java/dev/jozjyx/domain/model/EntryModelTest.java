package dev.jozjyx.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.jozjyx.domain.exception.ValidationException;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class EntryModelTest {

  @Test
  void entryRejectsBlankTitle() {
    assertThrows(ValidationException.class, () -> new Note("   ", "content"));
  }

  @Test
  void renameUpdatesModificationButKeepsCreationTimestamp() {
    Note note = new Note(EntryId.random(), "Title", "Body", Instant.EPOCH, Instant.EPOCH);

    note.rename("Renamed");

    assertEquals("Renamed", note.getTitle());
    assertEquals(Instant.EPOCH, note.getCreatedAt());
    assertNotEquals(Instant.EPOCH, note.getModifiedAt());
  }

  @Test
  void copyIsDeepAndPreservesIdentityAndTimestamps() {
    Note note = new Note(EntryId.random(), "Title", "Body", Instant.EPOCH, Instant.EPOCH);
    note.addTag("java");

    Note copy = note.copy();

    assertEquals(note.getId(), copy.getId());
    assertEquals(note.getCreatedAt(), copy.getCreatedAt());
    assertEquals(note.getModifiedAt(), copy.getModifiedAt());

    copy.addTag("copy-only");
    assertTrue(note.getTags().contains("java"));
    assertFalse(note.getTags().contains("copy-only"));
  }

  @Test
  void selfLinkIsRejected() {
    Note note = new Note("Title", "Body");
    assertThrows(ValidationException.class, () -> note.addLink(note.getId()));
  }

  @Test
  void archiveAndRestoreChangeLifecycleState() {
    Note note = new Note("Title", "Body");
    assertFalse(note.isArchived());

    note.archive();
    assertTrue(note.isArchived());

    note.restore();
    assertFalse(note.isArchived());
  }

  @Test
  void conversionPreservesIdentityTagsAndLinks() {
    Note note = new Note("Title", "Body");
    note.addTag("topic");
    EntryId linked = EntryId.random();
    note.addLink(linked);

    EntryConverter.Result result = EntryConverter.convert(note, EntryType.TASK);

    assertEquals(note.getId(), result.entry().getId());
    assertEquals(EntryType.TASK, result.entry().type());
    assertEquals(note.getTags(), result.entry().getTags());
    assertTrue(result.entry().getLinkedEntryIds().contains(linked));
  }

  @Test
  void convertingATaskToNoteCarriesTaskStateIntoTheBodyWithNotices() {
    Task task = new Task("Task", "Description");
    task.setPriority(Priority.HIGH);
    task.setDeadline(LocalDate.of(2026, 1, 31));

    EntryConverter.Result result = EntryConverter.convert(task, EntryType.NOTE);

    Note note = (Note) result.entry();
    assertTrue(note.getContent().contains("2026-01-31"));
    assertTrue(note.getContent().contains("High"));
    assertFalse(result.notices().isEmpty());
  }

  @Test
  void convertingANoteToReferenceExtractsTheLocator() {
    Note note = new Note("Docs", "See https://example.com/manual for details");

    EntryConverter.Result result = EntryConverter.convert(note, EntryType.REFERENCE);

    assertEquals("https://example.com/manual", ((Reference) result.entry()).getUri());
  }

  @Test
  void convertingANoteWithoutLocatorToReferenceAssignsAndReportsOne() {
    Note note = new Note("Docs", "No link here");

    EntryConverter.Result result = EntryConverter.convert(note, EntryType.REFERENCE);

    Reference reference = (Reference) result.entry();
    assertTrue(reference.getUri().startsWith("hub://entry/"));
    assertFalse(result.notices().isEmpty());
  }
}
