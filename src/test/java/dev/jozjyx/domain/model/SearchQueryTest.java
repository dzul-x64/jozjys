package dev.jozjyx.domain.model;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class SearchQueryTest {

  private Note entry() {
    Note note = new Note("Meeting notes", "Discuss the roadmap");
    note.addTag("work");
    return note;
  }

  @Test
  void matchesTextInTitleContentAndTagsIgnoringCase() {
    Note note = entry();

    assertTrue(SearchQuery.all().matches(note));
    assertTrue(SearchQuery.text("meeting").matches(note));
    assertTrue(SearchQuery.text("ROADMAP").matches(note));
    assertTrue(SearchQuery.text("work").matches(note));
    assertFalse(SearchQuery.text("garden").matches(note));
  }

  @Test
  void filtersByTypeCollectionAndTag() {
    Note note = entry();
    UUID collection = UUID.randomUUID();
    note.addToCollection(collection);

    assertTrue(SearchQuery.of("", EntryType.NOTE).matches(note));
    assertFalse(SearchQuery.of("", EntryType.TASK).matches(note));
    assertTrue(SearchQuery.all().withCollection(collection).matches(note));
    assertFalse(SearchQuery.all().withCollection(UUID.randomUUID()).matches(note));
    assertTrue(SearchQuery.all().withTag("WORK").matches(note));
    assertFalse(SearchQuery.all().withTag("personal").matches(note));
  }

  @Test
  void archivedEntriesAreHiddenUnlessRequested() {
    Note note = entry();
    note.archive();

    assertFalse(SearchQuery.all().matches(note));
    assertTrue(SearchQuery.all().includingArchived().matches(note));
  }
}
