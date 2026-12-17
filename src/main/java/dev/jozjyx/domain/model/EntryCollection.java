package dev.jozjyx.domain.model;

import dev.jozjyx.domain.exception.ValidationException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * A named organizational grouping. Collections are not directories: removing one never removes its
 * member entries.
 */
public final class EntryCollection {

  private static final int MAX_NAME_LENGTH = 100;

  private final UUID id;
  private String name;
  private final Instant createdAt;
  private Instant modifiedAt;

  public EntryCollection(String name) {
    this(UUID.randomUUID(), name, Instant.now(), Instant.now());
  }

  public EntryCollection(UUID id, String name, Instant createdAt, Instant modifiedAt) {
    this.id = Objects.requireNonNull(id, "id");
    this.name = requireName(name);
    this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    this.modifiedAt = Objects.requireNonNull(modifiedAt, "modifiedAt");
  }

  public static String requireName(String name) {
    if (name == null || name.isBlank()) {
      throw new ValidationException("Collection name must not be blank");
    }
    String trimmed = name.trim();
    if (trimmed.length() > MAX_NAME_LENGTH) {
      throw new ValidationException("Collection name exceeds " + MAX_NAME_LENGTH + " characters");
    }
    return trimmed;
  }

  public UUID getId() {
    return id;
  }

  public String getName() {
    return name;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getModifiedAt() {
    return modifiedAt;
  }

  public void rename(String newName) {
    this.name = requireName(newName);
    this.modifiedAt = Instant.now();
  }

  public EntryCollection copy() {
    return new EntryCollection(id, name, createdAt, modifiedAt);
  }

  /** Compares collection names case-insensitively for uniqueness checks. */
  public boolean hasName(String candidate) {
    return name.equalsIgnoreCase(candidate == null ? "" : candidate.trim());
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof EntryCollection collection && id.equals(collection.id);
  }

  @Override
  public int hashCode() {
    return id.hashCode();
  }

  @Override
  public String toString() {
    return name;
  }
}
