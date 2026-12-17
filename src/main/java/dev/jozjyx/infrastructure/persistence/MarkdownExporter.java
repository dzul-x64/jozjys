package dev.jozjyx.infrastructure.persistence;

import dev.jozjyx.domain.model.Entry;
import dev.jozjyx.domain.model.EntryId;
import dev.jozjyx.domain.model.Reference;
import dev.jozjyx.domain.model.Task;
import dev.jozjyx.domain.model.Workspace;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Human-readable Markdown rendering of a workspace for export and inspection. */
public final class MarkdownExporter {

  private MarkdownExporter() {}

  public static String render(Workspace workspace) {
    StringBuilder markdown = new StringBuilder();
    markdown.append("# Jozjyx export\n\n");
    markdown.append("Exported: ").append(Instant.now()).append("\n\n");
    markdown.append("## Collections\n\n");
    if (workspace.collections().isEmpty()) {
      markdown.append("- (none)\n");
    } else {
      workspace
          .collections()
          .forEach(collection -> markdown.append("- ").append(collection.getName()).append('\n'));
    }

    Map<UUID, String> collectionNames =
        workspace.collections().stream()
            .collect(
                Collectors.toMap(
                    collection -> collection.getId(), collection -> collection.getName()));
    Map<EntryId, String> entryTitles =
        workspace.findAll().stream().collect(Collectors.toMap(Entry::getId, Entry::getTitle));

    markdown.append("\n## Entries\n");
    for (Entry entry : workspace.findAll()) {
      markdown
          .append('\n')
          .append("### ")
          .append(entry.type().label())
          .append(": ")
          .append(entry.getTitle())
          .append("\n\n");
      markdown.append("- id: `").append(entry.getId()).append("`\n");
      markdown.append("- status: ").append(entry.getStatus().label()).append('\n');
      markdown.append("- created: ").append(entry.getCreatedAt()).append('\n');
      markdown.append("- modified: ").append(entry.getModifiedAt()).append('\n');
      if (!entry.getTags().isEmpty()) {
        markdown.append("- tags: ").append(String.join(", ", entry.getTags())).append('\n');
      }
      if (!entry.getCollectionIds().isEmpty()) {
        markdown
            .append("- collections: ")
            .append(
                entry.getCollectionIds().stream()
                    .map(id -> collectionNames.getOrDefault(id, id.toString()))
                    .collect(Collectors.joining(", ")))
            .append('\n');
      }
      if (!entry.getLinkedEntryIds().isEmpty()) {
        markdown
            .append("- links: ")
            .append(
                entry.getLinkedEntryIds().stream()
                    .map(id -> entryTitles.getOrDefault(id, id.toString()))
                    .collect(Collectors.joining(", ")))
            .append('\n');
      }
      if (entry instanceof Task task) {
        markdown.append("- priority: ").append(task.getPriority().label()).append('\n');
        markdown
            .append("- deadline: ")
            .append(task.getDeadline() == null ? "-" : task.getDeadline())
            .append('\n');
        markdown.append("- task status: ").append(task.getTaskStatus().label()).append('\n');
      }
      if (entry instanceof Reference reference) {
        markdown.append("- locator: ").append(reference.getUri()).append('\n');
      }
      markdown.append("\n```text\n").append(entry.contentText()).append("\n```\n");
    }
    return markdown.toString();
  }
}
