package dev.jozjyx.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.jozjyx.domain.exception.DomainException;
import dev.jozjyx.domain.exception.ValidationException;
import java.util.List;
import org.junit.jupiter.api.Test;

class WorkspaceTest {

  private Workspace workspaceWithSamples() {
    Workspace workspace = new Workspace();
    workspace.save(new Note("Java notes", "Streams and lambdas"));
    workspace.save(new Task("Write tests", "Cover the domain"));
    workspace.save(new InboxEntry("Remember to call the dentist"));
    return workspace;
  }

  @Test
  void findByIdReturnsSavedEntry() {
    Workspace workspace = workspaceWithSamples();
    Entry entry = workspace.findAll().get(0);

    assertTrue(workspace.findById(entry.getId()).isPresent());
    assertEquals(entry, workspace.findById(entry.getId()).orElseThrow());
  }

  @Test
  void findByTypeReturnsConcreteSubtypes() {
    Workspace workspace = workspaceWithSamples();

    List<Task> tasks = workspace.findByType(Task.class);

    assertEquals(1, tasks.size());
    assertEquals("Write tests", tasks.get(0).getTitle());
  }

  @Test
  void linksAreSymmetricAndRemovedOnDelete() {
    Workspace workspace = workspaceWithSamples();
    Entry first = workspace.findAll().get(0);
    Entry second = workspace.findAll().get(1);

    workspace.link(first.getId(), second.getId());
    assertTrue(first.getLinkedEntryIds().contains(second.getId()));
    assertTrue(second.getLinkedEntryIds().contains(first.getId()));
    assertEquals(1, workspace.links().size());

    workspace.deleteById(first.getId());
    assertFalse(second.getLinkedEntryIds().contains(first.getId()));
  }

  @Test
  void collectionNamesAreUniqueIgnoringCase() {
    Workspace workspace = new Workspace();
    workspace.createCollection("Academic");

    assertThrows(ValidationException.class, () -> workspace.createCollection("academic"));
  }

  @Test
  void removingACollectionKeepsEntriesAndStripsMembership() {
    Workspace workspace = workspaceWithSamples();
    EntryCollection collection = workspace.createCollection("Research");
    Entry entry = workspace.findAll().get(0);
    entry.addToCollection(collection.getId());

    workspace.removeCollection(collection.getId());

    assertTrue(workspace.findById(entry.getId()).isPresent());
    assertFalse(entry.getCollectionIds().contains(collection.getId()));
    assertTrue(workspace.collections().isEmpty());
  }

  @Test
  void validateDetectsAsymmetricLinks() {
    Workspace workspace = workspaceWithSamples();
    Entry first = workspace.findAll().get(0);
    first.addLink(workspace.findAll().get(1).getId());

    assertThrows(DomainException.class, workspace::validate);
  }

  @Test
  void workspaceCopyIsIndependent() {
    Workspace workspace = workspaceWithSamples();
    Workspace copy = workspace.copy();

    copy.findAll().get(0).rename("Changed in copy");

    assertEquals("Java notes", workspace.findAll().get(0).getTitle());
    assertTrue(workspace.copy().findById(workspace.findAll().get(0).getId()).isPresent());
  }

  @Test
  void entriesInCollectionFiltersByMembership() {
    Workspace workspace = workspaceWithSamples();
    EntryCollection collection = workspace.createCollection("Development");
    Entry member = workspace.findAll().get(1);
    member.addToCollection(collection.getId());

    List<Entry> result = workspace.entriesInCollection(collection.getId());

    assertEquals(List.of(member), result);
  }
}
