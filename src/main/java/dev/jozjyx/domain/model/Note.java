package dev.jozjyx.domain.model;

import java.time.Instant;
import java.util.Objects;

/** Free-form knowledge captured as a title and a multiline body. */
public final class Note extends KnowledgeEntry {

  private String content;

  public Note(String title, String content) {
    this(EntryId.random(), title, content, Instant.now(), Instant.now());
  }

  public Note(EntryId id, String title, String content, Instant createdAt, Instant modifiedAt) {
    super(id, title, createdAt, modifiedAt);
    this.content = Objects.requireNonNull(content, "content");
  }

  Note(Entry source, String content) {
    super(source);
    this.content = Objects.requireNonNull(content, "content");
  }

  @Override
  public EntryType type() {
    return EntryType.NOTE;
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
  public String getContent() {
    return content;
  }

  @Override
  public void setContent(String newContent) {
    this.content = Objects.requireNonNull(newContent, "content");
    touch();
  }

  @Override
  public Note copy() {
    return new Note(this, content);
  }
}
