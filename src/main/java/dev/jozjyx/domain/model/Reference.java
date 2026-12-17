package dev.jozjyx.domain.model;

import dev.jozjyx.domain.exception.ValidationException;
import java.time.Instant;
import java.util.Objects;

/** A pointer to an external resource: a URI, a path or any locator the user finds useful. */
public final class Reference extends KnowledgeEntry {

  private String uri;
  private String description;

  public Reference(String title, String uri, String description) {
    this(EntryId.random(), title, uri, description, Instant.now(), Instant.now());
  }

  public Reference(
      EntryId id,
      String title,
      String uri,
      String description,
      Instant createdAt,
      Instant modifiedAt) {
    super(id, title, createdAt, modifiedAt);
    this.uri = requireUri(uri);
    this.description = Objects.requireNonNull(description, "description");
  }

  Reference(Entry source, String uri, String description) {
    super(source);
    this.uri = requireUri(uri);
    this.description = Objects.requireNonNull(description, "description");
  }

  public String getUri() {
    return uri;
  }

  public void setUri(String uri) {
    this.uri = requireUri(uri);
    touch();
  }

  @Override
  public EntryType type() {
    return EntryType.REFERENCE;
  }

  @Override
  public String summary() {
    return uri;
  }

  @Override
  public String contentText() {
    return description.isBlank() ? uri : uri + "\n" + description;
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
  public Reference copy() {
    return new Reference(this, uri, description);
  }

  private static String requireUri(String uri) {
    if (uri == null || uri.isBlank()) {
      throw new ValidationException("Reference locator must not be blank");
    }
    return uri.trim();
  }
}
