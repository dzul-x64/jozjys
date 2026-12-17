package dev.jozjyx.domain.model;

import dev.jozjyx.domain.exception.RelationshipException;
import java.util.Objects;

/**
 * An undirected association between two entries. The endpoints are stored in a canonical order so
 * that (a, b) and (b, a) are the same link and duplicates are impossible by construction.
 */
public record EntryLink(EntryId first, EntryId second) {

  public EntryLink {
    Objects.requireNonNull(first, "first");
    Objects.requireNonNull(second, "second");
    if (first.equals(second)) {
      throw new RelationshipException("An entry cannot link to itself");
    }
    if (first.compareTo(second) > 0) {
      EntryId swap = first;
      first = second;
      second = swap;
    }
  }

  public boolean involves(EntryId id) {
    return first.equals(id) || second.equals(id);
  }

  public EntryId other(EntryId id) {
    if (first.equals(id)) {
      return second;
    }
    if (second.equals(id)) {
      return first;
    }
    throw new RelationshipException("Link does not involve entry " + id);
  }
}
