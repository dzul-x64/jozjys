package dev.jozjyx.domain.model;

import java.time.Instant;

/**
 * Shared contract of specialized knowledge entries. Every knowledge entry exposes an editable
 * multiline body, which the presentation layer edits with the same editor.
 */
public abstract class KnowledgeEntry extends Entry {

  protected KnowledgeEntry(EntryId id, String title, Instant createdAt, Instant modifiedAt) {
    super(id, title, createdAt, modifiedAt);
  }

  protected KnowledgeEntry(Entry source) {
    super(source);
  }

  /** Current multiline body. */
  public abstract String getContent();

  /** Replaces the multiline body and records the modification. */
  public abstract void setContent(String content);
}
