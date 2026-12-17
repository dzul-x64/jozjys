package dev.jozjyx.domain.model;

import dev.jozjyx.domain.exception.ValidationException;
import java.time.Instant;
import java.util.Objects;

/**
 * Quickly captured information that has not been classified yet. Inbox entries deliberately carry
 * no type-specific structure so capture stays frictionless.
 */
public final class InboxEntry extends Entry {

  private static final int TITLE_FROM_CONTENT_LENGTH = 80;

  private String content;

  public InboxEntry(String content) {
    this(EntryId.random(), deriveTitle(content), content, Instant.now(), Instant.now());
  }

  public InboxEntry(
      EntryId id, String title, String content, Instant createdAt, Instant modifiedAt) {
    super(id, title, createdAt, modifiedAt);
    this.content = Objects.requireNonNull(content, "content");
  }

  InboxEntry(Entry source, String content) {
    super(source);
    this.content = Objects.requireNonNull(content, "content");
  }

  /** Derives a readable title from the first non-blank line of captured text. */
  public static String deriveTitle(String content) {
    if (content == null || content.isBlank()) {
      throw new ValidationException("Inbox content must not be blank");
    }
    return content
        .lines()
        .map(String::trim)
        .filter(line -> !line.isEmpty())
        .findFirst()
        .map(
            line ->
                line.length() > TITLE_FROM_CONTENT_LENGTH
                    ? line.substring(0, TITLE_FROM_CONTENT_LENGTH)
                    : line)
        .orElseThrow(() -> new ValidationException("Inbox content must not be blank"));
  }

  public String getContent() {
    return content;
  }

  public void editContent(String newContent) {
    if (newContent == null || newContent.isBlank()) {
      throw new ValidationException("Inbox content must not be blank");
    }
    this.content = newContent;
    touch();
  }

  @Override
  public EntryType type() {
    return EntryType.INBOX;
  }

  @Override
  public String summary() {
    return content.lines().findFirst().orElse("");
  }

  @Override
  public String contentText() {
    return content;
  }

  @Override
  public InboxEntry copy() {
    return new InboxEntry(this, content);
  }
}
