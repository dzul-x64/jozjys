package dev.jozjyx.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.jozjyx.domain.model.Entry;
import dev.jozjyx.domain.model.EntryCollection;
import dev.jozjyx.domain.model.EntryType;
import dev.jozjyx.domain.model.InboxEntry;
import dev.jozjyx.domain.model.Note;
import dev.jozjyx.domain.model.SearchQuery;
import dev.jozjyx.domain.model.Task;
import dev.jozjyx.infrastructure.persistence.PersistenceException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class JozjyxServiceTest {

  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-03-15T10:00:00Z"), ZoneOffset.UTC);

  private final InMemoryWorkspaceRepository repository = new InMemoryWorkspaceRepository();
  private final JozjyxService service = new JozjyxService(repository, CLOCK);

  @Test
  void capturePersistsAndUndoRestoresThePersistedState() {
    service.capture("Buy milk");
    assertEquals(1, service.allEntries().size());

    assertTrue(service.undo());

    assertTrue(service.allEntries().isEmpty());
    assertTrue(repository.load().isEmpty());
  }

  @Test
  void failedPersistenceLeavesStateUnchangedAndRecordsNoUndo() {
    repository.failNextSave();

    assertThrows(PersistenceException.class, () -> service.capture("Lost"));

    assertTrue(service.allEntries().isEmpty());
    assertFalse(service.canUndo());
  }

  @Test
  void conversionPreservesIdentityAndUndoRestoresTheOriginalType() {
    InboxEntry captured = service.capture("Read SICP");

    service.convert(captured.getId(), EntryType.TASK);
    Entry converted = service.entry(captured.getId()).orElseThrow();
    assertEquals(EntryType.TASK, converted.type());

    assertTrue(service.undo());
    assertEquals(EntryType.INBOX, service.entry(captured.getId()).orElseThrow().type());
  }

  @Test
  void deletingACollectionKeepsItsEntries() {
    Note note = service.createNote("Title", "Body");
    EntryCollection collection = service.createCollection("Academic");
    service.addToCollection(note.getId(), collection.getId());

    service.deleteCollection(collection.getId());

    assertTrue(service.entry(note.getId()).isPresent());
    assertTrue(service.collections().isEmpty());
  }

  @Test
  void overviewDerivesCountsAndOverdueTasksFromTheClock() {
    Task overdue = service.createTask("Overdue", "");
    service.setTaskDeadline(overdue.getId(), LocalDate.of(2026, 3, 14));
    service.createTask("Future", "");
    service.capture("Inbox item");

    Overview overview = service.overview();

    assertEquals(1, overview.inbox().size());
    assertEquals(1, overview.overdueTasks().size());
    assertEquals(2, overview.pendingTasks().size());
    assertEquals(1, overview.upcomingDeadlines().size());
  }

  @Test
  void archivedEntriesAreHiddenFromDefaultSearchAndCanBeRestored() {
    Note note = service.createNote("Hidden", "content");

    service.archive(note.getId());
    assertTrue(service.entries(SearchQuery.all()).isEmpty());
    assertTrue(service.archivedEntries().stream().anyMatch(e -> e.getId().equals(note.getId())));

    service.restore(note.getId());
    assertFalse(service.entries(SearchQuery.all()).isEmpty());
  }

  @Test
  void undoHistoryIsBounded() {
    for (int index = 0; index < UndoManager.DEFAULT_LIMIT + 5; index++) {
      service.capture("Item " + index);
    }

    int undone = 0;
    while (service.undo()) {
      undone++;
    }

    assertEquals(UndoManager.DEFAULT_LIMIT, undone);
  }

  @Test
  void undoReturnsFalseWhenHistoryIsEmpty() {
    assertFalse(service.undo());
  }

  @Test
  void linkingIsSymmetricThroughTheService() {
    Note first = service.createNote("First", "");
    Note second = service.createNote("Second", "");

    service.link(first.getId(), second.getId());

    assertTrue(
        service.entry(first.getId()).orElseThrow().getLinkedEntryIds().contains(second.getId()));
    assertTrue(
        service.entry(second.getId()).orElseThrow().getLinkedEntryIds().contains(first.getId()));
  }
}
