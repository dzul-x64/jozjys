package dev.jozjyx.presentation;

import com.googlecode.lanterna.SGR;
import com.googlecode.lanterna.TextColor;
import com.googlecode.lanterna.graphics.TextGraphics;
import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;
import dev.jozjyx.application.JozjyxService;
import dev.jozjyx.application.Overview;
import dev.jozjyx.domain.model.Entry;
import dev.jozjyx.domain.model.EntryCollection;
import dev.jozjyx.domain.model.EntryConverter;
import dev.jozjyx.domain.model.EntryType;
import dev.jozjyx.domain.model.Idea;
import dev.jozjyx.domain.model.InboxEntry;
import dev.jozjyx.domain.model.Note;
import dev.jozjyx.domain.model.Priority;
import dev.jozjyx.domain.model.Reference;
import dev.jozjyx.domain.model.SearchQuery;
import dev.jozjyx.domain.model.Task;
import dev.jozjyx.domain.model.TaskStatus;
import dev.jozjyx.presentation.component.EditorBuffer;
import dev.jozjyx.presentation.component.FormEditor;
import dev.jozjyx.presentation.component.TextLayout;
import dev.jozjyx.presentation.navigation.Section;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * The single interactive screen of Jozjyx: layout, navigation, modal editing and feedback.
 *
 * <p>All rendering goes through Lanterna's {@link TextGraphics}; the view owns input semantics and
 * keeps its state testable without a real terminal.
 */
public final class JozjyxView {

  public static final int MIN_WIDTH = 60;
  public static final int MIN_HEIGHT = 18;

  private static final Logger LOGGER = Logger.getLogger(JozjyxView.class.getName());
  private static final DateTimeFormatter TIMESTAMP =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());

  private static final TextColor ACCENT = TextColor.ANSI.YELLOW;
  private static final TextColor HEADER = TextColor.ANSI.CYAN;
  private static final TextColor DANGER = TextColor.ANSI.RED;
  private static final TextColor OK = TextColor.ANSI.GREEN;

  private static final List<String> HELP_LINES =
      List.of(
          "GLOBAL",
          "  Tab / Shift+Tab   Move focus between sidebar and content",
          "  Up / Down         Navigate",
          "  Enter             Open / confirm",
          "  Esc               Cancel / back",
          "  N                 Capture to inbox",
          "  /                 Global search",
          "  E                 Edit selected entry",
          "  A                 Archive selected entry",
          "  D                 Delete selected entry (confirmation required)",
          "  C                 Convert selected entry",
          "  M                 Manage collections of selected entry",
          "  L                 Link / unlink selected entry",
          "  T                 Add a tag",
          "  Ctrl+Z            Undo last change",
          "  Ctrl+P            Command palette",
          "  ?                 This help",
          "  Q                 Quit",
          "TASKS",
          "  Space  Complete / reopen    S  Start    P  Cycle priority    D  Set deadline",
          "COLLECTIONS",
          "  N  New collection            R  Rename     D  Delete collection",
          "ARCHIVE",
          "  R  Restore selected entry");

  private final JozjyxService service;
  private final Clock clock;

  private Section section = Section.OVERVIEW;
  private boolean sidebarFocused;
  private int sidebarSelection;
  private UUID selectedCollectionId;
  private int contentSelection;
  private String searchText = "";
  private String message = "";
  private boolean quit;

  private UiMode mode = UiMode.NORMAL;
  private EditorBuffer textBuffer;
  private String textPrompt;
  private Consumer<String> textSubmit;
  private String choiceTitle;
  private List<String> choiceOptions = List.of();
  private int choiceSelection;
  private Consumer<Integer> choiceSubmit;
  private String confirmMessage;
  private Runnable confirmAction;
  private FormEditor form;
  private String formTitle;
  private Consumer<List<String>> formSubmit;
  private EditorBuffer paletteFilter;
  private List<PaletteCommand> paletteItems = List.of();
  private int paletteSelection;

  public JozjyxView(JozjyxService service) {
    this(service, Clock.systemDefaultZone());
  }

  public JozjyxView(JozjyxService service, Clock clock) {
    this.service = Objects.requireNonNull(service, "service");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public boolean shouldQuit() {
    return quit;
  }

  // ------------------------------------------------------------------ input

  public void handleKey(KeyStroke key) {
    if (key == null) {
      return;
    }
    if (mode != UiMode.NORMAL) {
      handleModalKey(key);
      return;
    }
    handleNormalKey(key);
  }

  private void handleNormalKey(KeyStroke key) {
    if (key.isCtrlDown() && key.getCharacter() != null) {
      switch (Character.toLowerCase(key.getCharacter())) {
        case 'z' -> undo();
        case 'p' -> openPalette();
        default -> {
          // Other control keys are intentionally ignored outside text input.
        }
      }
      return;
    }
    switch (key.getKeyType()) {
      case Tab, ReverseTab -> sidebarFocused = !sidebarFocused;
      case ArrowUp -> moveSelection(-1);
      case ArrowDown -> moveSelection(1);
      case ArrowLeft -> sidebarFocused = true;
      case ArrowRight -> sidebarFocused = false;
      case Enter -> activateSelection();
      case Escape -> {
        if (selectedCollectionId != null) {
          selectedCollectionId = null;
          contentSelection = 0;
        } else {
          message = "";
        }
      }
      case Character -> handleNormalCharacter(key.getCharacter());
      default -> {
        // Unhandled keys are ignored; global shortcuts never intercept text input.
      }
    }
  }

  private void handleNormalCharacter(char character) {
    switch (character) {
      case 'q', 'Q' -> quit = true;
      case 'n', 'N' -> capture();
      case '/' -> search();
      case '?' -> mode = UiMode.HELP;
      case 'e', 'E' -> editSelected();
      case 'a', 'A' -> archiveSelected();
      case 'd' -> deleteInContext();
      case 'c', 'C' -> convertSelected();
      case 'm', 'M' -> manageCollections();
      case 'l', 'L' -> linkSelected();
      case 't', 'T' -> tagSelected();
      case 'r', 'R' -> renameOrRestore();
      case 'p', 'P' -> cyclePriority();
      case 's', 'S' -> startSelectedTask();
      case ' ' -> toggleSelectedTask();
      case 'D' -> setDeadline();
      default -> {
        // Unknown keys are ignored.
      }
    }
  }

  private void moveSelection(int delta) {
    if (sidebarFocused) {
      int size = navItems().size();
      sidebarSelection = clamp(sidebarSelection + delta, 0, Math.max(0, size - 1));
      return;
    }
    if (section == Section.COLLECTIONS && selectedCollectionId == null) {
      int size = sortedCollections().size();
      contentSelection = clamp(contentSelection + delta, 0, Math.max(0, size - 1));
      return;
    }
    int size = currentEntries().size();
    contentSelection = clamp(contentSelection + delta, 0, Math.max(0, size - 1));
  }

  private void activateSelection() {
    if (sidebarFocused) {
      List<NavItem> items = navItems();
      if (items.isEmpty()) {
        return;
      }
      NavItem item = items.get(clamp(sidebarSelection, 0, items.size() - 1));
      section = item.section();
      selectedCollectionId = item.collectionId();
      contentSelection = 0;
      sidebarFocused = false;
      return;
    }
    if (section == Section.COLLECTIONS && selectedCollectionId == null) {
      List<EntryCollection> collections = sortedCollections();
      if (!collections.isEmpty()) {
        selectedCollectionId =
            collections.get(clamp(contentSelection, 0, collections.size() - 1)).getId();
        contentSelection = 0;
      }
      return;
    }
    editSelected();
  }

  // ----------------------------------------------------------------- actions

  private void capture() {
    openText(
        "Capture to inbox:",
        "",
        value -> {
          if (value.isBlank()) {
            message = "Nothing captured";
            return;
          }
          runSafely(() -> service.capture(value), "Captured");
        });
  }

  private void search() {
    openText(
        "Search:",
        searchText,
        value -> {
          searchText = value;
          section = Section.SEARCH;
          contentSelection = 0;
          message = value.isBlank() ? "Showing all entries" : "Search: " + value;
        });
  }

  private void editSelected() {
    selectedEntry()
        .ifPresent(
            entry -> {
              List<FormEditor.Field> fields = new ArrayList<>();
              fields.add(FormEditor.Field.of("Title", false, entry.getTitle()));
              switch (entry) {
                case InboxEntry inbox ->
                    fields.add(FormEditor.Field.of("Content", true, inbox.getContent()));
                case Task task ->
                    fields.add(FormEditor.Field.of("Description", true, task.getDescription()));
                case Note note ->
                    fields.add(FormEditor.Field.of("Content", true, note.getContent()));
                case Idea idea -> {
                  fields.add(FormEditor.Field.of("Description", true, idea.getContent()));
                  fields.add(
                      FormEditor.Field.of("Supporting info", true, idea.getSupportingInfo()));
                }
                case Reference reference -> {
                  fields.add(FormEditor.Field.of("Locator", false, reference.getUri()));
                  fields.add(FormEditor.Field.of("Description", true, reference.getContent()));
                }
                default -> {
                  // Every entry type is covered above.
                }
              }
              openForm(
                  "Edit " + entry.type().label(),
                  fields,
                  values -> {
                    String extra = values.size() > 2 ? values.get(2) : "";
                    runSafely(
                        () ->
                            service.updateDetails(
                                entry.getId(), values.get(0), values.get(1), extra),
                        "Saved");
                  });
            });
  }

  private void archiveSelected() {
    selectedEntry()
        .ifPresent(
            entry ->
                runSafely(() -> service.archive(entry.getId()), "Archived: " + entry.getTitle()));
  }

  private void deleteInContext() {
    if (section == Section.COLLECTIONS && selectedCollectionId == null) {
      selectedCollection()
          .ifPresent(
              collection ->
                  openConfirm(
                      "Delete collection \"" + collection.getName() + "\"? Entries are kept.",
                      () ->
                          runSafely(
                              () -> service.deleteCollection(collection.getId()),
                              "Collection deleted")));
      return;
    }
    selectedEntry()
        .ifPresent(
            entry ->
                openConfirm(
                    "Delete \"" + entry.getTitle() + "\" permanently?",
                    () ->
                        runSafely(
                            () -> service.delete(entry.getId()), "Deleted: " + entry.getTitle())));
  }

  private void convertSelected() {
    Optional<Entry> selected = selectedEntry();
    if (selected.isEmpty()) {
      message = "No entry selected";
      return;
    }
    Entry entry = selected.get();
    List<EntryType> targets =
        Arrays.stream(EntryType.values()).filter(type -> type != entry.type()).toList();
    openChoice(
        "Convert \"" + entry.getTitle() + "\" to",
        targets.stream().map(EntryType::label).toList(),
        index -> {
          EntryType target = targets.get(index);
          try {
            EntryConverter.Result result = service.convert(entry.getId(), target);
            message =
                "Converted to "
                    + target.label()
                    + (result.notices().isEmpty()
                        ? ""
                        : " - " + String.join("; ", result.notices()));
          } catch (RuntimeException e) {
            handleError(e);
          }
        });
  }

  private void manageCollections() {
    Optional<Entry> selected = selectedEntry();
    if (selected.isEmpty()) {
      message = "No entry selected";
      return;
    }
    Entry entry = selected.get();
    List<EntryCollection> collections = sortedCollections();
    List<String> options = new ArrayList<>();
    options.add("New collection...");
    collections.forEach(
        collection ->
            options.add(
                (entry.getCollectionIds().contains(collection.getId()) ? "Remove from " : "Add to ")
                    + collection.getName()));
    openChoice(
        "Collections for: " + entry.getTitle(),
        options,
        index -> {
          if (index == 0) {
            newCollection();
            return;
          }
          EntryCollection collection = collections.get(index - 1);
          if (entry.getCollectionIds().contains(collection.getId())) {
            runSafely(
                () -> service.removeFromCollection(entry.getId(), collection.getId()),
                "Removed from " + collection.getName());
          } else {
            runSafely(
                () -> service.addToCollection(entry.getId(), collection.getId()),
                "Added to " + collection.getName());
          }
        });
  }

  private void linkSelected() {
    Optional<Entry> selected = selectedEntry();
    if (selected.isEmpty()) {
      message = "No entry selected";
      return;
    }
    Entry entry = selected.get();
    List<Entry> candidates =
        service.allEntries().stream()
            .filter(candidate -> !candidate.getId().equals(entry.getId()))
            .toList();
    if (candidates.isEmpty()) {
      message = "No other entries to link";
      return;
    }
    List<String> options =
        candidates.stream()
            .map(
                candidate ->
                    (entry.getLinkedEntryIds().contains(candidate.getId()) ? "[linked] " : "")
                        + "["
                        + candidate.type().label()
                        + "] "
                        + candidate.getTitle())
            .toList();
    openChoice(
        "Link: " + entry.getTitle(),
        options,
        index -> {
          Entry candidate = candidates.get(index);
          if (entry.getLinkedEntryIds().contains(candidate.getId())) {
            runSafely(() -> service.unlink(entry.getId(), candidate.getId()), "Unlinked");
          } else {
            runSafely(() -> service.link(entry.getId(), candidate.getId()), "Linked");
          }
        });
  }

  private void tagSelected() {
    selectedEntry()
        .ifPresent(
            entry ->
                openText(
                    "Add tag:",
                    "",
                    value -> {
                      if (value.isBlank()) {
                        message = "Tag cannot be blank";
                        return;
                      }
                      runSafely(() -> service.addTag(entry.getId(), value), "Tag added");
                    }));
  }

  private void renameOrRestore() {
    if (section == Section.ARCHIVE) {
      selectedEntry()
          .ifPresent(
              entry ->
                  runSafely(() -> service.restore(entry.getId()), "Restored: " + entry.getTitle()));
      return;
    }
    if (section == Section.COLLECTIONS && selectedCollectionId == null) {
      selectedCollection()
          .ifPresent(
              collection ->
                  openText(
                      "Rename collection:",
                      collection.getName(),
                      value -> {
                        if (value.isBlank()) {
                          message = "Collection name cannot be blank";
                          return;
                        }
                        runSafely(
                            () -> service.renameCollection(collection.getId(), value),
                            "Collection renamed");
                      }));
      return;
    }
    message = "Nothing to rename or restore here";
  }

  private void cyclePriority() {
    Optional<Task> task = selectedTask();
    if (task.isEmpty()) {
      message = "Select a task first";
      return;
    }
    Task selected = task.get();
    Priority next = selected.getPriority().next();
    runSafely(() -> service.setTaskPriority(selected.getId(), next), "Priority: " + next.label());
  }

  private void startSelectedTask() {
    Optional<Task> task = selectedTask();
    if (task.isEmpty()) {
      message = "Select a task first";
      return;
    }
    Task selected = task.get();
    runSafely(
        () -> service.setTaskStatus(selected.getId(), TaskStatus.IN_PROGRESS), "Task started");
  }

  private void toggleSelectedTask() {
    Optional<Task> task = selectedTask();
    if (task.isEmpty()) {
      message = "Select a task first";
      return;
    }
    Task selected = task.get();
    if (selected.getTaskStatus() == TaskStatus.COMPLETED) {
      runSafely(() -> service.setTaskStatus(selected.getId(), TaskStatus.PENDING), "Task reopened");
    } else {
      runSafely(
          () -> service.setTaskStatus(selected.getId(), TaskStatus.COMPLETED), "Task completed");
    }
  }

  private void setDeadline() {
    Optional<Task> task = selectedTask();
    if (task.isEmpty()) {
      message = "Select a task first";
      return;
    }
    Task selected = task.get();
    String current = selected.getDeadline() == null ? "" : selected.getDeadline().toString();
    openText(
        "Deadline (YYYY-MM-DD, empty clears):",
        current,
        value -> {
          if (value.isBlank()) {
            runSafely(() -> service.setTaskDeadline(selected.getId(), null), "Deadline cleared");
            return;
          }
          try {
            LocalDate deadline = LocalDate.parse(value.trim());
            runSafely(
                () -> service.setTaskDeadline(selected.getId(), deadline), "Deadline: " + deadline);
          } catch (DateTimeParseException e) {
            message = "Invalid date: " + value;
          }
        });
  }

  private void newCollection() {
    openText(
        "New collection name:",
        "",
        value -> {
          if (value.isBlank()) {
            message = "Collection name cannot be blank";
            return;
          }
          runSafely(() -> service.createCollection(value), "Collection created");
        });
  }

  private void newEntry(EntryType type) {
    switch (type) {
      case TASK ->
          openForm(
              "New task",
              List.of(
                  FormEditor.Field.of("Title", false, ""),
                  FormEditor.Field.of("Description", true, "")),
              values ->
                  runSafely(
                      () -> service.createTask(values.get(0), values.get(1)), "Task created"));
      case NOTE ->
          openForm(
              "New note",
              List.of(
                  FormEditor.Field.of("Title", false, ""),
                  FormEditor.Field.of("Content", true, "")),
              values ->
                  runSafely(
                      () -> service.createNote(values.get(0), values.get(1)), "Note created"));
      case IDEA ->
          openForm(
              "New idea",
              List.of(
                  FormEditor.Field.of("Title", false, ""),
                  FormEditor.Field.of("Description", true, ""),
                  FormEditor.Field.of("Supporting info", true, "")),
              values ->
                  runSafely(
                      () -> service.createIdea(values.get(0), values.get(1), values.get(2)),
                      "Idea created"));
      case REFERENCE ->
          openForm(
              "New reference",
              List.of(
                  FormEditor.Field.of("Title", false, ""),
                  FormEditor.Field.of("Locator", false, ""),
                  FormEditor.Field.of("Description", true, "")),
              values ->
                  runSafely(
                      () -> service.createReference(values.get(0), values.get(1), values.get(2)),
                      "Reference created"));
      case INBOX -> capture();
    }
  }

  private void undo() {
    try {
      message = service.undo() ? "Undone" : "Nothing to undo";
    } catch (RuntimeException e) {
      handleError(e);
    }
  }

  private void runSafely(Runnable action, String successMessage) {
    try {
      action.run();
      message = successMessage;
    } catch (RuntimeException e) {
      handleError(e);
    }
  }

  private void handleError(RuntimeException e) {
    LOGGER.log(Level.WARNING, "User action failed", e);
    message = "Error: " + e.getMessage();
  }

  // ------------------------------------------------------------ data helpers

  private List<NavItem> navItems() {
    List<NavItem> items = new ArrayList<>();
    items.add(new NavItem("Overview", Section.OVERVIEW, null));
    items.add(new NavItem("Inbox (" + count(EntryType.INBOX) + ")", Section.INBOX, null));
    items.add(new NavItem("Tasks (" + openTaskCount() + ")", Section.TASKS, null));
    items.add(new NavItem("Knowledge", Section.KNOWLEDGE, null));
    items.add(new NavItem("Collections", Section.COLLECTIONS, null));
    items.add(new NavItem("Archive", Section.ARCHIVE, null));
    for (EntryCollection collection : sortedCollections()) {
      items.add(new NavItem("  " + collection.getName(), Section.COLLECTIONS, collection.getId()));
    }
    return items;
  }

  private int count(EntryType type) {
    return service.entries(SearchQuery.of("", type)).size();
  }

  private int openTaskCount() {
    return (int)
        service.entries(SearchQuery.of("", EntryType.TASK)).stream()
            .filter(entry -> entry instanceof Task task && task.getTaskStatus().isOpen())
            .count();
  }

  private List<EntryCollection> sortedCollections() {
    return service.collections().stream()
        .sorted(Comparator.comparing(EntryCollection::getName, String.CASE_INSENSITIVE_ORDER))
        .toList();
  }

  private String collectionName(UUID id) {
    return service.collections().stream()
        .filter(collection -> collection.getId().equals(id))
        .map(EntryCollection::getName)
        .findFirst()
        .orElse("(missing)");
  }

  private List<Entry> currentEntries() {
    List<Entry> entries =
        switch (section) {
          case OVERVIEW -> List.of();
          case INBOX -> service.entries(SearchQuery.of("", EntryType.INBOX));
          case TASKS -> service.entries(SearchQuery.of("", EntryType.TASK));
          case KNOWLEDGE ->
              service.entries(SearchQuery.all()).stream()
                  .filter(entry -> entry.type().isKnowledge())
                  .toList();
          case COLLECTIONS ->
              selectedCollectionId == null
                  ? List.of()
                  : service.entriesInCollection(selectedCollectionId);
          case SEARCH -> service.entries(SearchQuery.text(searchText));
          case ARCHIVE -> service.archivedEntries();
        };
    return sortEntries(entries);
  }

  private List<Entry> sortEntries(List<Entry> entries) {
    Comparator<Entry> comparator =
        switch (section) {
          case TASKS ->
              Comparator.comparing((Entry entry) -> ((Task) entry).getTaskStatus().isOpen() ? 0 : 1)
                  .thenComparing(
                      entry -> {
                        Task task = (Task) entry;
                        return task.getDeadline() == null ? LocalDate.MAX : task.getDeadline();
                      })
                  .thenComparing(entry -> -((Task) entry).getPriority().weight())
                  .thenComparing(Entry::getTitle, String.CASE_INSENSITIVE_ORDER);
          default -> Comparator.comparing(Entry::getModifiedAt).reversed();
        };
    return entries.stream().sorted(comparator).toList();
  }

  private Optional<Entry> selectedEntry() {
    List<Entry> entries = currentEntries();
    if (entries.isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(entries.get(clamp(contentSelection, 0, entries.size() - 1)));
  }

  private Optional<Task> selectedTask() {
    return selectedEntry().filter(Task.class::isInstance).map(Task.class::cast);
  }

  private Optional<EntryCollection> selectedCollection() {
    List<EntryCollection> collections = sortedCollections();
    if (collections.isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(collections.get(clamp(contentSelection, 0, collections.size() - 1)));
  }

  private LocalDate today() {
    return LocalDate.now(clock);
  }

  // ------------------------------------------------------------------ modes

  private void openText(String prompt, String initial, Consumer<String> submit) {
    this.textPrompt = prompt;
    this.textBuffer = new EditorBuffer(initial);
    this.textSubmit = submit;
    this.mode = UiMode.TEXT;
  }

  private void openChoice(String title, List<String> options, Consumer<Integer> submit) {
    this.choiceTitle = title;
    this.choiceOptions = List.copyOf(options);
    this.choiceSelection = 0;
    this.choiceSubmit = submit;
    this.mode = UiMode.CHOICE;
  }

  private void openConfirm(String text, Runnable action) {
    this.confirmMessage = text;
    this.confirmAction = action;
    this.mode = UiMode.CONFIRM;
  }

  private void openForm(
      String title, List<FormEditor.Field> fields, Consumer<List<String>> submit) {
    this.formTitle = title;
    this.form = new FormEditor(fields);
    this.formSubmit = submit;
    this.mode = UiMode.FORM;
  }

  private void openPalette() {
    this.paletteItems = paletteCommands();
    this.paletteFilter = new EditorBuffer();
    this.paletteSelection = 0;
    this.mode = UiMode.PALETTE;
  }

  private void closeModal() {
    mode = UiMode.NORMAL;
    textSubmit = null;
    choiceSubmit = null;
    confirmAction = null;
    formSubmit = null;
  }

  private List<PaletteCommand> filteredPalette() {
    String needle =
        paletteFilter == null ? "" : paletteFilter.text().trim().toLowerCase(Locale.ROOT);
    if (needle.isEmpty()) {
      return paletteItems;
    }
    return paletteItems.stream()
        .filter(command -> command.label().toLowerCase(Locale.ROOT).contains(needle))
        .toList();
  }

  private List<PaletteCommand> paletteCommands() {
    return List.of(
        new PaletteCommand("Capture to inbox", "N", this::capture),
        new PaletteCommand("Search", "/", this::search),
        new PaletteCommand("New task", "", () -> newEntry(EntryType.TASK)),
        new PaletteCommand("New note", "", () -> newEntry(EntryType.NOTE)),
        new PaletteCommand("New idea", "", () -> newEntry(EntryType.IDEA)),
        new PaletteCommand("New reference", "", () -> newEntry(EntryType.REFERENCE)),
        new PaletteCommand("New collection", "", this::newCollection),
        new PaletteCommand("Undo", "Ctrl+Z", this::undo),
        new PaletteCommand("Archive selected", "A", this::archiveSelected),
        new PaletteCommand("Convert selected", "C", this::convertSelected),
        new PaletteCommand("Collections for selected", "M", this::manageCollections),
        new PaletteCommand("Link selected", "L", this::linkSelected),
        new PaletteCommand("Tag selected", "T", this::tagSelected),
        new PaletteCommand(
            "Show archive",
            "",
            () -> {
              section = Section.ARCHIVE;
              contentSelection = 0;
            }),
        new PaletteCommand("Help", "?", () -> mode = UiMode.HELP),
        new PaletteCommand("Quit", "Q", () -> quit = true));
  }

  private void handleModalKey(KeyStroke key) {
    switch (mode) {
      case TEXT -> handleTextKey(key);
      case CHOICE -> handleChoiceKey(key);
      case CONFIRM -> handleConfirmKey(key);
      case HELP -> {
        if (key.getKeyType() == KeyType.Escape
            || key.getKeyType() == KeyType.Enter
            || key.getCharacter() != null) {
          mode = UiMode.NORMAL;
        }
      }
      case FORM -> handleFormKey(key);
      case PALETTE -> handlePaletteKey(key);
      default -> mode = UiMode.NORMAL;
    }
  }

  private void handleTextKey(KeyStroke key) {
    if (key.getKeyType() == KeyType.Escape) {
      closeModal();
      return;
    }
    if (key.getKeyType() == KeyType.Enter) {
      Consumer<String> submit = textSubmit;
      String value = textBuffer.text();
      closeModal();
      submit.accept(value);
      return;
    }
    textBuffer.handleKey(key);
  }

  private void handleChoiceKey(KeyStroke key) {
    if (key.getKeyType() == KeyType.Escape) {
      closeModal();
      return;
    }
    switch (key.getKeyType()) {
      case ArrowUp ->
          choiceSelection = clamp(choiceSelection - 1, 0, Math.max(0, choiceOptions.size() - 1));
      case ArrowDown ->
          choiceSelection = clamp(choiceSelection + 1, 0, Math.max(0, choiceOptions.size() - 1));
      case Enter -> {
        Consumer<Integer> submit = choiceSubmit;
        int index = choiceSelection;
        closeModal();
        if (!choiceOptions.isEmpty()) {
          submit.accept(index);
        }
      }
      default -> {
        // Other keys are ignored in a choice dialog.
      }
    }
  }

  private void handleConfirmKey(KeyStroke key) {
    char character = key.getCharacter() == null ? ' ' : Character.toLowerCase(key.getCharacter());
    if (character == 'y') {
      Runnable action = confirmAction;
      closeModal();
      action.run();
    } else if (character == 'n' || key.getKeyType() == KeyType.Escape) {
      closeModal();
    }
  }

  private void handleFormKey(KeyStroke key) {
    FormEditor.Result result = form.handleKey(key);
    switch (result) {
      case CANCEL -> closeModal();
      case SUBMIT -> {
        Consumer<List<String>> submit = formSubmit;
        List<String> values = form.values();
        closeModal();
        submit.accept(values);
      }
      case HANDLED -> {
        // The form consumed the key.
      }
    }
  }

  private void handlePaletteKey(KeyStroke key) {
    if (key.getKeyType() == KeyType.Escape) {
      closeModal();
      return;
    }
    List<PaletteCommand> matches = filteredPalette();
    switch (key.getKeyType()) {
      case ArrowUp ->
          paletteSelection = clamp(paletteSelection - 1, 0, Math.max(0, matches.size() - 1));
      case ArrowDown ->
          paletteSelection = clamp(paletteSelection + 1, 0, Math.max(0, matches.size() - 1));
      case Enter -> {
        if (!matches.isEmpty()) {
          PaletteCommand command = matches.get(clamp(paletteSelection, 0, matches.size() - 1));
          closeModal();
          command.action().run();
        }
      }
      default -> {
        paletteFilter.handleKey(key);
        paletteSelection = 0;
      }
    }
  }

  // ---------------------------------------------------------------- drawing

  public void draw(TextGraphics graphics) {
    Objects.requireNonNull(graphics, "graphics");
    graphics.setBackgroundColor(TextColor.ANSI.DEFAULT);
    graphics.setForegroundColor(TextColor.ANSI.DEFAULT);
    graphics.fill(' ');
    var size = graphics.getSize();
    if (size.getColumns() < MIN_WIDTH || size.getRows() < MIN_HEIGHT) {
      drawTooSmall(graphics, size.getColumns(), size.getRows());
      return;
    }
    drawHeader(graphics, size.getColumns());
    int bodyTop = 2;
    int bodyHeight = size.getRows() - 3;
    boolean showSidebar = size.getColumns() >= 80;
    int sidebarWidth = showSidebar ? Math.min(22, size.getColumns() / 4) : 0;
    if (showSidebar) {
      drawSidebar(graphics, sidebarWidth, bodyTop, bodyHeight);
    }
    int contentX = showSidebar ? sidebarWidth + 1 : 0;
    int contentWidth = size.getColumns() - contentX;
    drawContent(graphics, contentX, bodyTop, contentWidth, bodyHeight);
    drawFooter(graphics, size.getColumns(), size.getRows() - 1);
    drawOverlay(graphics, size.getColumns(), size.getRows());
  }

  private void drawTooSmall(TextGraphics graphics, int columns, int rows) {
    graphics.setForegroundColor(ACCENT);
    put(graphics, 1, 1, "Terminal too small", columns - 2);
    graphics.setForegroundColor(TextColor.ANSI.DEFAULT);
    put(
        graphics,
        1,
        3,
        "Jozjyx needs at least "
            + MIN_WIDTH
            + "x"
            + MIN_HEIGHT
            + " cells (current "
            + columns
            + "x"
            + rows
            + ").",
        columns - 2);
    put(graphics, 1, 5, "Resize the terminal, or press Q to quit.", columns - 2);
  }

  private void drawHeader(TextGraphics graphics, int columns) {
    graphics.setForegroundColor(HEADER);
    put(graphics, 1, 0, "PERSONAL HUB", columns - 2);
    String right = section.label();
    if (selectedCollectionId != null) {
      right += " / " + collectionName(selectedCollectionId);
    }
    put(graphics, Math.max(1, columns - right.length() - 1), 0, right, right.length());
    graphics.setForegroundColor(TextColor.ANSI.DEFAULT);
    put(graphics, 0, 1, "-".repeat(Math.max(0, columns)), columns);
  }

  private void drawSidebar(TextGraphics graphics, int width, int top, int height) {
    graphics.setForegroundColor(ACCENT);
    put(graphics, 1, top, "SECTIONS", width - 1);
    graphics.setForegroundColor(TextColor.ANSI.DEFAULT);
    List<NavItem> items = navItems();
    int listTop = top + 1;
    int listHeight = height - 1;
    int start = windowStart(items.size(), listHeight, sidebarSelection);
    for (int row = 0; row < listHeight && start + row < items.size(); row++) {
      int index = start + row;
      NavItem item = items.get(index);
      boolean selected = index == sidebarSelection;
      String line = (selected ? "> " : "  ") + item.label();
      if (selected && sidebarFocused) {
        graphics.setBackgroundColor(TextColor.ANSI.WHITE);
        graphics.setForegroundColor(TextColor.ANSI.BLACK);
      }
      put(graphics, 0, listTop + row, TextLayout.pad(line, width), width);
      graphics.setBackgroundColor(TextColor.ANSI.DEFAULT);
      graphics.setForegroundColor(TextColor.ANSI.DEFAULT);
    }
    for (int row = top; row < top + height; row++) {
      put(graphics, width, row, "|", 1);
    }
  }

  private void drawContent(TextGraphics graphics, int x, int top, int width, int height) {
    if (section == Section.OVERVIEW) {
      drawOverview(graphics, x, top, width, height);
      return;
    }
    Optional<Entry> selected = selectedEntry();
    boolean wide = graphics.getSize().getColumns() >= 120 && selected.isPresent();
    int listWidth = wide ? Math.max(30, width * 55 / 100) : width;
    drawList(graphics, x, top, listWidth, height);
    if (wide) {
      int detailX = x + listWidth + 1;
      int detailWidth = width - listWidth - 1;
      for (int row = top; row < top + height; row++) {
        put(graphics, detailX - 1, row, "|", 1);
      }
      drawDetail(graphics, detailX, top, detailWidth, height, selected.orElseThrow());
    }
  }

  private void drawList(TextGraphics graphics, int x, int top, int width, int height) {
    graphics.setForegroundColor(ACCENT);
    put(graphics, x, top, headingText(), width);
    graphics.setForegroundColor(TextColor.ANSI.DEFAULT);
    int listTop = top + 1;
    int listHeight = height - 1;
    if (listHeight <= 0) {
      return;
    }
    if (section == Section.COLLECTIONS && selectedCollectionId == null) {
      drawCollectionList(graphics, x, listTop, width, listHeight);
      return;
    }
    List<Entry> entries = currentEntries();
    if (entries.isEmpty()) {
      put(graphics, x + 1, listTop, emptyMessage(), width - 1);
      return;
    }
    int start = windowStart(entries.size(), listHeight, contentSelection);
    for (int row = 0; row < listHeight && start + row < entries.size(); row++) {
      int index = start + row;
      Entry entry = entries.get(index);
      boolean selected = index == contentSelection;
      String line =
          (selected ? "> " : "  ") + badge(entry) + " " + entry.getTitle() + suffix(entry);
      if (selected && !sidebarFocused) {
        graphics.setBackgroundColor(TextColor.ANSI.WHITE);
        graphics.setForegroundColor(TextColor.ANSI.BLACK);
      } else if (entry instanceof Task task && task.isOverdue(today())) {
        graphics.setForegroundColor(DANGER);
      }
      put(graphics, x, listTop + row, TextLayout.pad(line, width), width);
      graphics.setBackgroundColor(TextColor.ANSI.DEFAULT);
      graphics.setForegroundColor(TextColor.ANSI.DEFAULT);
    }
  }

  private void drawCollectionList(TextGraphics graphics, int x, int top, int width, int height) {
    List<EntryCollection> collections = sortedCollections();
    if (collections.isEmpty()) {
      put(graphics, x + 1, top, "No collections yet. Press N to create one.", width - 1);
      return;
    }
    int start = windowStart(collections.size(), height, contentSelection);
    for (int row = 0; row < height && start + row < collections.size(); row++) {
      int index = start + row;
      EntryCollection collection = collections.get(index);
      boolean selected = index == contentSelection;
      String line =
          (selected ? "> " : "  ")
              + collection.getName()
              + " ("
              + service.entriesInCollection(collection.getId()).size()
              + ")";
      if (selected && !sidebarFocused) {
        graphics.setBackgroundColor(TextColor.ANSI.WHITE);
        graphics.setForegroundColor(TextColor.ANSI.BLACK);
      }
      put(graphics, x, top + row, TextLayout.pad(line, width), width);
      graphics.setBackgroundColor(TextColor.ANSI.DEFAULT);
      graphics.setForegroundColor(TextColor.ANSI.DEFAULT);
    }
  }

  private String headingText() {
    return switch (section) {
      case OVERVIEW -> "Overview";
      case INBOX -> "Inbox (" + currentEntries().size() + ")";
      case TASKS -> "Tasks (" + currentEntries().size() + ")";
      case KNOWLEDGE -> "Knowledge (" + currentEntries().size() + ")";
      case COLLECTIONS ->
          selectedCollectionId == null
              ? "Collections (" + sortedCollections().size() + ")"
              : "Collection: "
                  + collectionName(selectedCollectionId)
                  + " ("
                  + currentEntries().size()
                  + ")";
      case ARCHIVE -> "Archive (" + currentEntries().size() + ")";
      case SEARCH -> "Search: \"" + searchText + "\" (" + currentEntries().size() + ")";
    };
  }

  private String emptyMessage() {
    return switch (section) {
      case INBOX -> "Inbox is empty. Press N to capture something.";
      case TASKS -> "No tasks. Press Ctrl+P and choose New task.";
      case KNOWLEDGE -> "No notes, ideas or references yet.";
      case ARCHIVE -> "Archive is empty.";
      case SEARCH -> "No entries match the search.";
      case COLLECTIONS -> "No entries in this collection.";
      default -> "Nothing here yet.";
    };
  }

  private void drawOverview(TextGraphics graphics, int x, int top, int width, int height) {
    Overview overview = service.overview();
    List<String> lines = new ArrayList<>();
    lines.add("Inbox: " + overview.inboxCount() + " unprocessed");
    lines.add(
        "Tasks: "
            + overview.pendingTasks().size()
            + " open, "
            + overview.overdueCount()
            + " overdue");
    lines.add("");
    lines.add("Overdue tasks:");
    if (overview.overdueTasks().isEmpty()) {
      lines.add("  (none)");
    } else {
      overview
          .overdueTasks()
          .forEach(
              task ->
                  lines.add(
                      "  ! "
                          + task.getTitle()
                          + (task.getDeadline() == null
                              ? ""
                              : " (due " + task.getDeadline() + ")")));
    }
    lines.add("Upcoming deadlines (7 days):");
    if (overview.upcomingDeadlines().isEmpty()) {
      lines.add("  (none)");
    } else {
      overview
          .upcomingDeadlines()
          .forEach(task -> lines.add("  - " + task.getDeadline() + "  " + task.getTitle()));
    }
    lines.add("Recently modified:");
    if (overview.recentlyModified().isEmpty()) {
      lines.add("  (none)");
    } else {
      overview
          .recentlyModified()
          .forEach(entry -> lines.add("  [" + entry.type().label() + "] " + entry.getTitle()));
    }
    lines.add(
        "Collections: "
            + (overview.collections().isEmpty()
                ? "(none)"
                : overview.collections().stream()
                    .map(EntryCollection::getName)
                    .collect(Collectors.joining(", "))));
    for (int row = 0; row < lines.size() && row < height; row++) {
      String line = lines.get(row);
      if (line.startsWith("  !")) {
        graphics.setForegroundColor(DANGER);
      } else if (line.endsWith(":")) {
        graphics.setForegroundColor(ACCENT);
      }
      put(graphics, x, top + row, line, width);
      graphics.setForegroundColor(TextColor.ANSI.DEFAULT);
    }
  }

  private void drawDetail(
      TextGraphics graphics, int x, int top, int width, int height, Entry entry) {
    List<String> lines = new ArrayList<>();
    lines.add(entry.getTitle());
    lines.add(entry.type().label() + " - " + entry.getStatus().label());
    lines.add("Created:  " + TIMESTAMP.format(entry.getCreatedAt()));
    lines.add("Modified: " + TIMESTAMP.format(entry.getModifiedAt()));
    if (entry instanceof Task task) {
      lines.add("Priority: " + task.getPriority().label());
      lines.add("Deadline: " + (task.getDeadline() == null ? "-" : task.getDeadline()));
      lines.add(
          "Status:   "
              + task.getTaskStatus().label()
              + (task.isOverdue(today()) ? " (overdue)" : ""));
    }
    if (entry instanceof Reference reference) {
      lines.add("Locator:  " + reference.getUri());
    }
    lines.add("Tags: " + (entry.getTags().isEmpty() ? "-" : String.join(", ", entry.getTags())));
    lines.add(
        "Collections: "
            + (entry.getCollectionIds().isEmpty()
                ? "-"
                : entry.getCollectionIds().stream()
                    .map(this::collectionName)
                    .collect(Collectors.joining(", "))));
    lines.add(
        "Links: "
            + (entry.getLinkedEntryIds().isEmpty()
                ? "-"
                : entry.getLinkedEntryIds().stream()
                    .map(id -> service.entry(id).map(Entry::getTitle).orElse("(missing)"))
                    .collect(Collectors.joining(", "))));
    lines.add("");
    lines.addAll(TextLayout.wrap(entry.contentText(), Math.max(1, width)));
    for (int row = 0; row < lines.size() && row < height; row++) {
      String line = lines.get(row);
      if (row == 0) {
        graphics.setForegroundColor(ACCENT);
      }
      put(graphics, x, top + row, line, width);
      graphics.setForegroundColor(TextColor.ANSI.DEFAULT);
    }
  }

  private void drawFooter(TextGraphics graphics, int columns, int row) {
    String hints = hints();
    String text = message.isBlank() ? hints : message + "  |  " + hints;
    graphics.setBackgroundColor(TextColor.ANSI.WHITE);
    graphics.setForegroundColor(TextColor.ANSI.BLACK);
    put(graphics, 0, row, TextLayout.pad(" " + text, columns), columns);
    graphics.setBackgroundColor(TextColor.ANSI.DEFAULT);
    graphics.setForegroundColor(TextColor.ANSI.DEFAULT);
  }

  private String hints() {
    return switch (mode) {
      case TEXT -> "Enter Submit  Esc Cancel";
      case CHOICE -> "Up/Down Select  Enter Confirm  Esc Cancel";
      case CONFIRM -> "Y Confirm  N Cancel";
      case HELP -> "Any key closes help";
      case FORM ->
          "Editing "
              + form.focusedField().label()
              + (form.focusedField().multiline() ? " (Enter = newline)" : "")
              + "  |  Ctrl+S Save  Tab Next field  Esc Cancel";
      case PALETTE -> "Type to filter  Up/Down  Enter Run  Esc Cancel";
      case NORMAL -> {
        String base =
            "N Capture  / Search  Enter Open  E Edit  A Archive  D Delete  "
                + "C Convert  M Collections  L Link  T Tag  Ctrl+Z Undo  Ctrl+P Palette  ? Help  Q Quit";
        yield switch (section) {
          case TASKS -> base + "  |  Space Done  S Start  P Priority  D Deadline";
          case COLLECTIONS ->
              selectedCollectionId == null
                  ? base + "  |  N New  R Rename  D Delete"
                  : base + "  |  Esc Back";
          case ARCHIVE -> base + "  |  R Restore";
          default -> base;
        };
      }
    };
  }

  private void drawOverlay(TextGraphics graphics, int columns, int rows) {
    switch (mode) {
      case NORMAL -> {
        // Nothing to draw.
      }
      case TEXT -> drawTextOverlay(graphics, columns, rows);
      case CHOICE -> drawChoiceOverlay(graphics, columns, rows);
      case CONFIRM -> drawConfirmOverlay(graphics, columns, rows);
      case HELP -> drawHelpOverlay(graphics, columns, rows);
      case FORM -> drawFormOverlay(graphics, columns, rows);
      case PALETTE -> drawPaletteOverlay(graphics, columns, rows);
    }
  }

  private void drawTextOverlay(TextGraphics graphics, int columns, int rows) {
    List<String> lines = textBuffer.lines();
    int desiredWidth =
        Math.max(
            textPrompt.length() + 4, lines.stream().mapToInt(String::length).max().orElse(0) + 6);
    int boxHeight = lines.size() + 2;
    Box box = centeredBox(columns, rows, Math.min(76, desiredWidth), boxHeight);
    drawFrame(graphics, box, "Input");
    put(graphics, box.x() + 2, box.y() + 1, textPrompt, box.width() - 4);
    for (int index = 0;
        index < lines.size() && box.y() + 2 + index < box.y() + box.height() - 1;
        index++) {
      String line = lines.get(index);
      put(graphics, box.x() + 2, box.y() + 2 + index, line, box.width() - 4);
      if (index == textBuffer.cursorLine()) {
        drawCursor(
            graphics,
            box.x() + 2 + textBuffer.cursorColumn(),
            box.y() + 2 + index,
            line,
            textBuffer.cursorColumn(),
            box.x() + box.width() - 1);
      }
    }
  }

  private void drawChoiceOverlay(TextGraphics graphics, int columns, int rows) {
    int visible = Math.min(choiceOptions.size(), Math.max(1, rows - 8));
    Box box = centeredBox(columns, rows, Math.max(40, choiceTitle.length() + 8), visible + 2);
    drawFrame(graphics, box, choiceTitle);
    if (choiceOptions.isEmpty()) {
      put(graphics, box.x() + 2, box.y() + 1, "(no options)", box.width() - 4);
      return;
    }
    int start = windowStart(choiceOptions.size(), box.height() - 2, choiceSelection);
    for (int row = 0; row < box.height() - 2 && start + row < choiceOptions.size(); row++) {
      int index = start + row;
      boolean selected = index == choiceSelection;
      String line = (selected ? "> " : "  ") + choiceOptions.get(index);
      if (selected) {
        graphics.setBackgroundColor(TextColor.ANSI.WHITE);
        graphics.setForegroundColor(TextColor.ANSI.BLACK);
      }
      put(
          graphics,
          box.x() + 1,
          box.y() + 1 + row,
          TextLayout.pad(line, box.width() - 2),
          box.width() - 2);
      graphics.setBackgroundColor(TextColor.ANSI.DEFAULT);
      graphics.setForegroundColor(TextColor.ANSI.DEFAULT);
    }
  }

  private void drawConfirmOverlay(TextGraphics graphics, int columns, int rows) {
    List<String> wrapped =
        TextLayout.wrap(confirmMessage, Math.max(20, Math.min(70, columns - 10)));
    int width = wrapped.stream().mapToInt(String::length).max().orElse(40) + 4;
    Box box = centeredBox(columns, rows, width, wrapped.size() + 3);
    drawFrame(graphics, box, "Confirm");
    for (int index = 0; index < wrapped.size(); index++) {
      put(graphics, box.x() + 2, box.y() + 1 + index, wrapped.get(index), box.width() - 4);
    }
    put(graphics, box.x() + 2, box.y() + 1 + wrapped.size(), "[Y]es    [N]o", box.width() - 4);
  }

  private void drawHelpOverlay(TextGraphics graphics, int columns, int rows) {
    int visible = Math.min(HELP_LINES.size(), rows - 6);
    Box box = centeredBox(columns, rows, 78, visible + 1);
    drawFrame(graphics, box, "Help");
    for (int row = 0; row < visible; row++) {
      put(graphics, box.x() + 2, box.y() + 1 + row, HELP_LINES.get(row), box.width() - 4);
    }
  }

  private void drawFormOverlay(TextGraphics graphics, int columns, int rows) {
    int maxValueLines = 5;
    int contentLines =
        form.fields().stream()
            .mapToInt(field -> 1 + Math.min(field.buffer().lineCount(), maxValueLines))
            .sum();
    Box box = centeredBox(columns, rows, 74, contentLines + 1);
    drawFrame(graphics, box, formTitle);
    int row = box.y() + 1;
    for (int index = 0; index < form.fields().size() && row < box.y() + box.height() - 1; index++) {
      FormEditor.Field field = form.fields().get(index);
      boolean focused = index == form.focusedIndex();
      graphics.setForegroundColor(focused ? ACCENT : TextColor.ANSI.DEFAULT);
      put(graphics, box.x() + 2, row++, (focused ? "> " : "  ") + field.label(), box.width() - 4);
      graphics.setForegroundColor(TextColor.ANSI.DEFAULT);
      List<String> lines = field.buffer().lines();
      int visible = Math.min(lines.size(), maxValueLines);
      int cursorLine = field.buffer().cursorLine();
      int start = Math.max(0, Math.min(cursorLine - visible / 2, lines.size() - visible));
      for (int line = 0; line < visible && row < box.y() + box.height() - 1; line++) {
        int lineIndex = start + line;
        String value = lines.get(lineIndex);
        put(graphics, box.x() + 4, row, "  " + value, box.width() - 6);
        if (focused && lineIndex == cursorLine) {
          drawCursor(
              graphics,
              box.x() + 6 + field.buffer().cursorColumn(),
              row,
              value,
              field.buffer().cursorColumn(),
              box.x() + box.width() - 1);
        }
        row++;
      }
    }
  }

  private void drawPaletteOverlay(TextGraphics graphics, int columns, int rows) {
    List<PaletteCommand> matches = filteredPalette();
    int visible = Math.min(matches.size(), Math.max(1, rows - 10));
    Box box = centeredBox(columns, rows, 64, visible + 3);
    drawFrame(graphics, box, "Command palette");
    String filter = paletteFilter.text();
    put(graphics, box.x() + 2, box.y() + 1, "> " + filter, box.width() - 4);
    drawCursor(
        graphics,
        box.x() + 4 + paletteFilter.cursorColumn(),
        box.y() + 1,
        filter,
        paletteFilter.cursorColumn(),
        box.x() + box.width() - 1);
    if (matches.isEmpty()) {
      put(graphics, box.x() + 2, box.y() + 2, "(no matching command)", box.width() - 4);
      return;
    }
    int start = windowStart(matches.size(), box.height() - 3, paletteSelection);
    for (int row = 0; row < box.height() - 3 && start + row < matches.size(); row++) {
      int index = start + row;
      PaletteCommand command = matches.get(index);
      boolean selected = index == paletteSelection;
      String line =
          (selected ? "> " : "  ")
              + command.label()
              + (command.shortcut().isBlank() ? "" : "  [" + command.shortcut() + "]");
      if (selected) {
        graphics.setBackgroundColor(TextColor.ANSI.WHITE);
        graphics.setForegroundColor(TextColor.ANSI.BLACK);
      }
      put(
          graphics,
          box.x() + 1,
          box.y() + 2 + row,
          TextLayout.pad(line, box.width() - 2),
          box.width() - 2);
      graphics.setBackgroundColor(TextColor.ANSI.DEFAULT);
      graphics.setForegroundColor(TextColor.ANSI.DEFAULT);
    }
  }

  private void drawCursor(
      TextGraphics graphics, int x, int y, String line, int column, int limitX) {
    if (x >= limitX) {
      return;
    }
    char character = column < line.length() ? line.charAt(column) : ' ';
    graphics.putString(x, y, String.valueOf(character), SGR.REVERSE);
  }

  private void drawFrame(TextGraphics graphics, Box box, String title) {
    for (int row = 0; row < box.height(); row++) {
      put(graphics, box.x(), box.y() + row, " ".repeat(box.width()), box.width());
    }
    graphics.setForegroundColor(HEADER);
    put(graphics, box.x(), box.y(), "+" + "-".repeat(box.width() - 2) + "+", box.width());
    for (int row = 1; row < box.height() - 1; row++) {
      put(graphics, box.x(), box.y() + row, "|", 1);
      put(graphics, box.x() + box.width() - 1, box.y() + row, "|", 1);
    }
    put(
        graphics,
        box.x(),
        box.y() + box.height() - 1,
        "+" + "-".repeat(box.width() - 2) + "+",
        box.width());
    if (title != null && box.width() > title.length() + 4) {
      put(graphics, box.x() + 2, box.y(), " " + title + " ", box.width() - 4);
    }
    graphics.setForegroundColor(TextColor.ANSI.DEFAULT);
  }

  private Box centeredBox(int columns, int rows, int desiredWidth, int desiredHeight) {
    int width = Math.min(Math.max(24, desiredWidth), Math.max(24, columns - 4));
    int height = Math.min(Math.max(5, desiredHeight), Math.max(5, rows - 4));
    return new Box((columns - width) / 2, (rows - height) / 2, width, height);
  }

  private static void put(TextGraphics graphics, int x, int y, String text, int maxWidth) {
    if (y < 0
        || y >= graphics.getSize().getRows()
        || x < 0
        || x >= graphics.getSize().getColumns()
        || maxWidth <= 0) {
      return;
    }
    int available = Math.min(maxWidth, graphics.getSize().getColumns() - x);
    if (available <= 0) {
      return;
    }
    graphics.putString(x, y, TextLayout.truncate(text == null ? "" : text, available));
  }

  private static String badge(Entry entry) {
    return switch (entry) {
      case InboxEntry inbox -> "[in]";
      case Task task ->
          switch (task.getTaskStatus()) {
            case PENDING -> "[ ]";
            case IN_PROGRESS -> "[~]";
            case COMPLETED -> "[x]";
          };
      case Note note -> "[N]";
      case Idea idea -> "[I]";
      case Reference reference -> "[R]";
      default -> "[?]";
    };
  }

  private String suffix(Entry entry) {
    StringBuilder suffix = new StringBuilder();
    if (entry.isArchived()) {
      suffix.append(" (archived)");
    }
    if (entry instanceof Task task) {
      if (task.isOverdue(today())) {
        suffix.append(" !");
      }
      if (task.getDeadline() != null) {
        suffix.append(" due ").append(task.getDeadline());
      }
    }
    return suffix.toString();
  }

  private static int windowStart(int total, int height, int selection) {
    if (total <= height || height <= 0) {
      return 0;
    }
    int start = selection - height / 2;
    return Math.max(0, Math.min(start, total - height));
  }

  private static int clamp(int value, int minimum, int maximum) {
    return Math.max(minimum, Math.min(value, maximum));
  }

  private enum UiMode {
    NORMAL,
    TEXT,
    CHOICE,
    CONFIRM,
    HELP,
    FORM,
    PALETTE
  }

  private record NavItem(String label, Section section, UUID collectionId) {}

  private record PaletteCommand(String label, String shortcut, Runnable action) {}

  private record Box(int x, int y, int width, int height) {}
}
