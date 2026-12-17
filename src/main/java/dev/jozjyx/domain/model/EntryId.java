package dev.jozjyx.domain.model;

import java.util.Objects;
import java.util.UUID;

/**
 * Stable identity of an entry. Wraps a UUID so identifiers cannot be confused with other strings.
 */
public record EntryId(UUID value) implements Comparable<EntryId> {

  public EntryId {
    Objects.requireNonNull(value, "value");
  }

  public static EntryId random() {
    return new EntryId(UUID.randomUUID());
  }

  public static EntryId of(String text) {
    return new EntryId(UUID.fromString(text));
  }

  @Override
  public int compareTo(EntryId other) {
    return value.compareTo(other.value);
  }

  @Override
  public String toString() {
    return value.toString();
  }
}
