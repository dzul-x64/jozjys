package dev.jozjyx.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.jozjyx.domain.model.EntryCollection;
import dev.jozjyx.domain.model.Note;
import dev.jozjyx.domain.model.Task;
import dev.jozjyx.domain.model.Workspace;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class MarkdownExporterTest {

  @Test
  void rendersCollectionsAndEntriesWithTypeSpecificFields() {
    Workspace workspace = new Workspace();
    EntryCollection collection = workspace.createCollection("Work");
    Task task = new Task("Finish report", "Write the final section");
    task.setDeadline(LocalDate.of(2026, 5, 1));
    task.addToCollection(collection.getId());
    workspace.save(task);
    Note note = new Note("Streams", "map, filter, reduce");
    note.addTag("java");
    workspace.save(note);

    String markdown = MarkdownExporter.render(workspace);

    assertTrue(markdown.contains("# Jozjyx export"));
    assertTrue(markdown.contains("## Collections"));
    assertTrue(markdown.contains("- Work"));
    assertTrue(markdown.contains("### Task: Finish report"));
    assertTrue(markdown.contains("Write the final section"));
    assertTrue(markdown.contains("deadline"));
    assertTrue(markdown.contains("### Note: Streams"));
    assertTrue(markdown.contains("java"));
  }
}
