package dev.jozjyx.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Converts an entry to another entry type while preserving identity, timestamps of creation, tags,
 * collections, links and archive state. Information that has no native field in the target type is
 * appended to the target body and reported in {@link Result#notices()}, never silently discarded.
 */
public final class EntryConverter {

  /** Outcome of a conversion: the new entry plus human-readable notices about preserved data. */
  public record Result(Entry entry, List<String> notices) {
    public Result {
      Objects.requireNonNull(entry, "entry");
      notices = List.copyOf(notices);
    }
  }

  private static final Pattern LOCATOR = Pattern.compile("(https?://\\S+|file://\\S+)");

  private EntryConverter() {}

  public static Result convert(Entry source, EntryType target) {
    Objects.requireNonNull(source, "source");
    Objects.requireNonNull(target, "target");
    if (source.type() == target) {
      return new Result(source.copy(), List.of());
    }
    List<String> notices = new ArrayList<>();
    String body = conversionBody(source, target, notices);
    Entry converted =
        switch (target) {
          case INBOX -> new InboxEntry(source, source.getTitle() + "\n\n" + body);
          case TASK -> new Task(source, body, Priority.MEDIUM, null, TaskStatus.PENDING);
          case NOTE -> new Note(source, body);
          case IDEA -> new Idea(source, body, "");
          case REFERENCE -> reference(source, body, notices);
        };
    converted.touch();
    return new Result(converted, notices);
  }

  private static String conversionBody(Entry source, EntryType target, List<String> notices) {
    StringBuilder body = new StringBuilder(source.contentText());
    List<String> extras = new ArrayList<>();
    if (source instanceof Task task) {
      extras.add("priority " + task.getPriority().label());
      if (task.getDeadline() != null) {
        extras.add("deadline " + task.getDeadline());
      }
      if (task.getTaskStatus() != TaskStatus.PENDING) {
        extras.add("status " + task.getTaskStatus().label());
      }
    }
    if (source instanceof Reference reference && target != EntryType.REFERENCE) {
      extras.add("locator " + reference.getUri());
    }
    if (source instanceof Idea idea
        && !idea.getSupportingInfo().isBlank()
        && target != EntryType.IDEA) {
      extras.add("supporting information");
    }
    if (!extras.isEmpty()) {
      body.append("\n\n[Converted from ")
          .append(source.type().label())
          .append(": ")
          .append(String.join(", ", extras))
          .append(']');
      notices.add(
          "Information without a native "
              + target.label()
              + " field was preserved in the body: "
              + String.join(", ", extras));
    }
    return body.toString();
  }

  private static Reference reference(Entry source, String body, List<String> notices) {
    Optional<String> found = firstLocator(body);
    String locator;
    if (found.isPresent()) {
      locator = found.get();
    } else {
      locator = "hub://entry/" + source.getId();
      notices.add("No locator was found in the content; assigned internal locator " + locator);
    }
    return new Reference(source, locator, body);
  }

  static Optional<String> firstLocator(String text) {
    Matcher matcher = LOCATOR.matcher(text);
    return matcher.find() ? Optional.of(matcher.group(1)) : Optional.empty();
  }
}
