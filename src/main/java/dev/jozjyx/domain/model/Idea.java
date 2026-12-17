package dev.jozjyx.domain.model;

import java.time.Instant;
import java.util.Objects;

/**
 * A hunch or proposal that can grow supporting information and later become a task without losing
 * its identity.
 */
public final class Idea extends KnowledgeEntry {

  private String description;
  private String supportingInfo;

  public Idea(String title, String description) {
    this(EntryId.random(), title, description, "", Instant.now(), Instant.now());
  }

  public Idea(
      EntryId id,
      String title,
      String description,
      String supportingInfo,
      Instant createdAt,
      Instant modifiedAt) {
    super(id, title, createdAt, modifiedAt);
    this.description = Objects.requireNonNull(description, "description");
    this.supportingInfo = supportingInfo == null ? "" : supportingInfo;
  }

  Idea(Entry source, String description, String supportingInfo) {
    super(source);
    this.description = Objects.requireNonNull(description, "description");
    this.supportingInfo = supportingInfo == null ? "" : supportingInfo;
  }

  public String getSupportingInfo() {
    return supportingInfo;
  }

  public void setSupportingInfo(String supportingInfo) {
    this.supportingInfo = supportingInfo == null ? "" : supportingInfo;
    touch();
  }

  @Override
  public EntryType type() {
    return EntryType.IDEA;
  }

  @Override
  public String summary() {
    return description.lines().findFirst().orElse("");
  }

  @Override
  public String contentText() {
    return supportingInfo.isBlank() ? description : description + "\n" + supportingInfo;
  }

  @Override
  public String getContent() {
    return description;
  }

  @Override
  public void setContent(String content) {
    this.description = Objects.requireNonNull(content, "description");
    touch();
  }

  @Override
  public Idea copy() {
    return new Idea(this, description, supportingInfo);
  }
}
