package dev.jozjyx.application;

import dev.jozjyx.domain.exception.ValidationException;
import dev.jozjyx.domain.model.Entry;
import dev.jozjyx.domain.model.EntryCollection;
import dev.jozjyx.domain.model.EntryConverter;
import dev.jozjyx.domain.model.EntryId;
import dev.jozjyx.domain.model.EntryType;
import dev.jozjyx.domain.model.Idea;
import dev.jozjyx.domain.model.InboxEntry;
import dev.jozjyx.domain.model.KnowledgeEntry;
import dev.jozjyx.domain.model.Note;
import dev.jozjyx.domain.model.Priority;
import dev.jozjyx.domain.model.Reference;
import dev.jozjyx.domain.model.SearchQuery;
import dev.jozjyx.domain.model.Task;
import dev.jozjyx.domain.model.TaskStatus;
import dev.jozjyx.domain.model.Workspace;
import dev.jozjyx.domain.repository.WorkspaceRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Application facade: coordinates use cases, transactions and undo.
 *
 * <p>Every mutation is transactional at workspace level: the previous workspace is kept as a
 * memento, the change is applied, and the result is persisted before it becomes visible. When
 * persistence fails, the in-memory state is rolled back and the undo history stays unchanged.
 */
public final class JozjyxService {

  private final WorkspaceRepository repository;
  private final Clock clock;
  private final UndoManager undoManager = new UndoManager();
  private Workspace workspace;

  public JozjyxService(WorkspaceRepository repository) {
    this(repository, Clock.systemDefaultZone());
  }

  public JozjyxService(WorkspaceRepository repository, Clock clock) {
    this.repository = Objects.requireNonNull(repository, "repository");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.workspace = repository.load();
  }

  // ------------------------------------------------------------------ queries

  public List<Entry> allEntries() {
    return workspace.findAll();
  }

  public List<Entry> entries(SearchQuery query) {
    return workspace.search(query);
  }

  public Optional<Entry> entry(EntryId id) {
    return workspace.findById(id);
  }

  public List<Entry> archivedEntries() {
    return workspace.findAll().stream().filter(Entry::isArchived).toList();
  }

  public List<EntryCollection> collections() {
    return workspace.collections();
  }

  public List<Entry> entriesInCollection(UUID collectionId) {
    return workspace.entriesInCollection(collectionId);
  }

  public boolean canUndo() {
    return undoManager.canUndo();
  }

  /** Dashboard values derived from current entries; never stored separately. */
  public Overview overview() {
    LocalDate today = LocalDate.now(clock);
    List<InboxEntry> inbox =
        workspace.findByType(InboxEntry.class).stream()
            .filter(entry -> !entry.isArchived())
            .sorted(Comparator.comparing(Entry::getCreatedAt))
            .toList();
    List<Task> tasks =
        workspace.findByType(Task.class).stream().filter(task -> !task.isArchived()).toList();
    List<Task> pending =
        tasks.stream()
            .filter(task -> task.getTaskStatus().isOpen())
            .sorted(
                Comparator.comparing(
                        (Task task) ->
                            task.getDeadline() == null ? LocalDate.MAX : task.getDeadline())
                    .thenComparingInt(task -> -task.getPriority().weight()))
            .toList();
    List<Task> overdue = tasks.stream().filter(task -> task.isOverdue(today)).toList();
    List<Task> upcoming =
        tasks.stream()
            .filter(
                task ->
                    task.getTaskStatus().isOpen()
                        && task.getDeadline() != null
                        && !task.getDeadline().isAfter(today.plusDays(7)))
            .sorted(Comparator.comparing(Task::getDeadline))
            .toList();
    List<Entry> recent =
        workspace.findAll().stream()
            .filter(entry -> !entry.isArchived())
            .sorted(Comparator.comparing(Entry::getModifiedAt).reversed())
            .limit(5)
            .toList();
    List<EntryCollection> collections =
        workspace.collections().stream()
            .sorted(Comparator.comparing(EntryCollection::getName, String.CASE_INSENSITIVE_ORDER))
            .toList();
    return new Overview(inbox, pending, overdue, upcoming, recent, collections);
  }

  // ---------------------------------------------------------------- mutations

  public InboxEntry capture(String text) {
    return mutate(
        () -> {
          InboxEntry entry = new InboxEntry(text);
          workspace.save(entry);
          return entry;
        });
  }

  public EntryConverter.Result convert(EntryId id, EntryType target) {
    Entry source = workspace.requireEntry(id);
    EntryConverter.Result result = EntryConverter.convert(source, target);
    mutateVoid(() -> workspace.save(result.entry()));
    return result;
  }

  public void rename(EntryId id, String title) {
    mutateVoid(() -> workspace.requireEntry(id).rename(title));
  }

  public void editInbox(EntryId id, String content) {
    mutateVoid(() -> requireTypedEntry(id, InboxEntry.class).editContent(content));
  }

  public void editKnowledgeContent(EntryId id, String content) {
    mutateVoid(() -> requireTypedEntry(id, KnowledgeEntry.class).setContent(content));
  }

  public void setIdeaSupportingInfo(EntryId id, String supportingInfo) {
    mutateVoid(() -> requireTypedEntry(id, Idea.class).setSupportingInfo(supportingInfo));
  }

  public void setReferenceUri(EntryId id, String uri) {
    mutateVoid(() -> requireTypedEntry(id, Reference.class).setUri(uri));
  }

  /**
   * Applies the title, the main body and the type-specific extra field in one transaction:
   * supporting information for ideas, locator for references, ignored otherwise.
   */
  public void updateDetails(EntryId id, String title, String content, String extra) {
    mutateVoid(
        () -> {
          Entry entry = workspace.requireEntry(id);
          entry.rename(title);
          switch (entry) {
            case InboxEntry inbox -> inbox.editContent(content);
            case Task task -> task.setDescription(content);
            case Note note -> note.setContent(content);
            case Idea idea -> {
              idea.setContent(content);
              idea.setSupportingInfo(extra == null ? "" : extra);
            }
            case Reference reference -> {
              if (extra != null && !extra.isBlank()) {
                reference.setUri(extra);
              }
              reference.setContent(content);
            }
            default -> throw new ValidationException("Unsupported entry type: " + entry.type());
          }
        });
  }

  public void addTag(EntryId id, String tag) {
    mutateVoid(() -> workspace.requireEntry(id).addTag(tag));
  }

  public void removeTag(EntryId id, String tag) {
    mutateVoid(() -> workspace.requireEntry(id).removeTag(tag));
  }

  public void archive(EntryId id) {
    mutateVoid(() -> workspace.requireEntry(id).archive());
  }

  public void restore(EntryId id) {
    mutateVoid(() -> workspace.requireEntry(id).restore());
  }

  public void delete(EntryId id) {
    mutateVoid(
        () -> {
          workspace.requireEntry(id);
          workspace.deleteById(id);
        });
  }

  public Task createTask(String title, String description) {
    return mutate(
        () -> {
          Task task = new Task(title, description);
          workspace.save(task);
          return task;
        });
  }

  public void updateTask(
      EntryId id, String title, String description, Priority priority, LocalDate deadline) {
    mutateVoid(
        () -> {
          Task task = requireTypedEntry(id, Task.class);
          task.rename(title);
          task.setDescription(description);
          task.setPriority(priority);
          task.setDeadline(deadline);
        });
  }

  public void setTaskDeadline(EntryId id, LocalDate deadline) {
    mutateVoid(() -> requireTypedEntry(id, Task.class).setDeadline(deadline));
  }

  public void setTaskPriority(EntryId id, Priority priority) {
    mutateVoid(() -> requireTypedEntry(id, Task.class).setPriority(priority));
  }

  public void setTaskStatus(EntryId id, TaskStatus status) {
    mutateVoid(() -> requireTypedEntry(id, Task.class).transitionTo(status));
  }

  public Note createNote(String title, String content) {
    return mutate(
        () -> {
          Note note = new Note(title, content);
          workspace.save(note);
          return note;
        });
  }

  public Idea createIdea(String title, String description) {
    return mutate(
        () -> {
          Idea idea = new Idea(title, description);
          workspace.save(idea);
          return idea;
        });
  }

  public Idea createIdea(String title, String description, String supportingInfo) {
    return mutate(
        () -> {
          Idea idea = new Idea(title, description);
          idea.setSupportingInfo(supportingInfo);
          workspace.save(idea);
          return idea;
        });
  }

  public Reference createReference(String title, String uri, String description) {
    return mutate(
        () -> {
          Reference reference = new Reference(title, uri, description);
          workspace.save(reference);
          return reference;
        });
  }

  public EntryCollection createCollection(String name) {
    return mutate(() -> workspace.createCollection(name));
  }

  public void renameCollection(UUID id, String name) {
    mutateVoid(() -> workspace.renameCollection(id, name));
  }

  public void deleteCollection(UUID id) {
    mutateVoid(() -> workspace.removeCollection(id));
  }

  public void addToCollection(EntryId entryId, UUID collectionId) {
    mutateVoid(
        () -> {
          workspace.requireCollection(collectionId);
          workspace.requireEntry(entryId).addToCollection(collectionId);
        });
  }

  public void removeFromCollection(EntryId entryId, UUID collectionId) {
    mutateVoid(() -> workspace.requireEntry(entryId).removeFromCollection(collectionId));
  }

  public void link(EntryId first, EntryId second) {
    mutateVoid(() -> workspace.link(first, second));
  }

  public void unlink(EntryId first, EntryId second) {
    mutateVoid(() -> workspace.unlink(first, second));
  }

  /** Restores the most recent memento. Returns false when there is nothing to undo. */
  public boolean undo() {
    Optional<Workspace> previous = undoManager.undo();
    if (previous.isEmpty()) {
      return false;
    }
    Workspace restored = previous.get();
    try {
      repository.save(restored);
    } catch (RuntimeException e) {
      undoManager.record(workspace);
      throw e;
    }
    workspace = restored;
    return true;
  }

  // ---------------------------------------------------------------- internals

  private <T> T mutate(Supplier<T> change) {
    Workspace before = workspace.copy();
    try {
      T result = change.get();
      repository.save(workspace);
      undoManager.record(before);
      return result;
    } catch (RuntimeException e) {
      workspace = before;
      throw e;
    }
  }

  private void mutateVoid(Runnable change) {
    mutate(
        () -> {
          change.run();
          return null;
        });
  }

  private <T extends Entry> T requireTypedEntry(EntryId id, Class<T> type) {
    Entry entry = workspace.requireEntry(id);
    if (!type.isInstance(entry)) {
      throw new ValidationException(
          "Entry " + id + " is a " + entry.type().label() + ", not a " + type.getSimpleName());
    }
    return type.cast(entry);
  }
}
