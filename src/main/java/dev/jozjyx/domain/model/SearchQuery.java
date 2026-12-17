package dev.jozjyx.domain.model;

import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Immutable filter for entry queries. Empty/null fields mean "no restriction"; text matching is
 * case-insensitive over title, type-specific content and tags.
 */
public record SearchQuery(
    String text, EntryType type, UUID collectionId, String tag, boolean includeArchived) {

  public SearchQuery {
    text = text == null ? "" : text.trim();
    tag = tag == null || tag.isBlank() ? null : tag.trim();
  }

  public static SearchQuery all() {
    return new SearchQuery("", null, null, null, false);
  }

  public static SearchQuery text(String text) {
    return new SearchQuery(text, null, null, null, false);
  }

  public static SearchQuery of(String text, EntryType type) {
    return new SearchQuery(text, type, null, null, false);
  }

  public static SearchQuery of(String text, EntryType type, UUID collectionId) {
    return new SearchQuery(text, type, collectionId, null, false);
  }

  public SearchQuery withType(EntryType type) {
    return new SearchQuery(text, type, collectionId, tag, includeArchived);
  }

  public SearchQuery withCollection(UUID collectionId) {
    return new SearchQuery(text, type, collectionId, tag, includeArchived);
  }

  public SearchQuery withTag(String tag) {
    return new SearchQuery(text, type, collectionId, tag, includeArchived);
  }

  public SearchQuery includingArchived() {
    return new SearchQuery(text, type, collectionId, tag, true);
  }

  public boolean matches(Entry entry) {
    Objects.requireNonNull(entry, "entry");
    if (!includeArchived && entry.isArchived()) {
      return false;
    }
    if (type != null && entry.type() != type) {
      return false;
    }
    if (collectionId != null && !entry.getCollectionIds().contains(collectionId)) {
      return false;
    }
    if (tag != null && entry.getTags().stream().noneMatch(t -> t.equalsIgnoreCase(tag))) {
      return false;
    }
    return text.isBlank() || matchesText(entry);
  }

  private boolean matchesText(Entry entry) {
    String needle = text.toLowerCase(Locale.ROOT);
    return entry.searchableText().toLowerCase(Locale.ROOT).contains(needle)
        || entry.getTags().stream().anyMatch(t -> t.toLowerCase(Locale.ROOT).contains(needle));
  }
}
