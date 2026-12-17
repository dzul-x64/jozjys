package dev.jozjyx.domain.model;

import dev.jozjyx.domain.exception.ValidationException;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Common state and behaviour of every item managed by Jozjyx.
 *
 * <p>An entry owns its identity, title, timestamps, tags, collection membership, links and archive
 * state. Concrete subclasses add type-specific data and behaviour. Identity is immutable and
 * equality is based on it, so an entry keeps its identity across type conversion.
 */
public abstract class Entry {

  private static final int MAX_TITLE_LENGTH = 200;
  private static final int MAX_TAG_LENGTH = 50;

  private final EntryId id;
  private String title;
  private final Instant createdAt;
  private Instant modifiedAt;
  private final Set<String> tags = new LinkedHashSet<>();
  private final Set<UUID> collectionIds = new LinkedHashSet<>();
  private final Set<EntryId> linkedEntryIds = new LinkedHashSet<>();
  private EntryStatus status = EntryStatus.ACTIVE;

  /** Creates a new entry from already validated values. */
  protected Entry(EntryId id, String title, Instant createdAt, Instant modifiedAt) {
    this.id = Objects.requireNonNull(id, "id");
    this.title = requireTitle(title);
    this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    this.modifiedAt = Objects.requireNonNull(modifiedAt, "modifiedAt");
  }

  /**
   * Copy constructor used by deep copies (undo mementos) and type conversion. It copies every
   * common attribute exactly, including timestamps and archive state.
   */
  protected Entry(Entry source) {
    Objects.requireNonNull(source, "source");
    this.id = source.id;
    this.title = source.title;
    this.createdAt = source.createdAt;
    this.modifiedAt = source.modifiedAt;
    this.tags.addAll(source.tags);
    this.collectionIds.addAll(source.collectionIds);
    this.linkedEntryIds.addAll(source.linkedEntryIds);
    this.status = source.status;
  }

  /** Concrete type used for display, filtering and persistence. */
  public abstract EntryType type();

  /** One-line description shown in lists. */
  public abstract String summary();

  /** Independent deep copy with the same identity and timestamps. */
  public abstract Entry copy();

  /** Primary textual content of this entry, used for search and conversion. */
  public abstract String contentText();

  public final EntryId getId() {
    return id;
  }

  public final String getTitle() {
    return title;
  }

  public final Instant getCreatedAt() {
    return createdAt;
  }

  public final Instant getModifiedAt() {
    return modifiedAt;
  }

  public final EntryStatus getStatus() {
    return status;
  }

  public final boolean isArchived() {
    return status == EntryStatus.ARCHIVED;
  }

  public final Set<String> getTags() {
    return Collections.unmodifiableSet(tags);
  }

  public final Set<UUID> getCollectionIds() {
    return Collections.unmodifiableSet(collectionIds);
  }

  public final Set<EntryId> getLinkedEntryIds() {
    return Collections.unmodifiableSet(linkedEntryIds);
  }

  /** Text used by global search: title plus type-specific content. */
  public final String searchableText() {
    return title + "\n" + contentText();
  }

  public final void rename(String newTitle) {
    this.title = requireTitle(newTitle);
    touch();
  }

  public final void addTag(String tag) {
    String normalized = requireTag(tag);
    if (tags.add(normalized)) {
      touch();
    }
  }

  public final boolean removeTag(String tag) {
    boolean removed = tags.remove(tag == null ? null : tag.trim());
    if (removed) {
      touch();
    }
    return removed;
  }

  public final void addToCollection(UUID collectionId) {
    Objects.requireNonNull(collectionId, "collectionId");
    if (collectionIds.add(collectionId)) {
      touch();
    }
  }

  public final void removeFromCollection(UUID collectionId) {
    if (collectionIds.remove(collectionId)) {
      touch();
    }
  }

  public final void addLink(EntryId other) {
    Objects.requireNonNull(other, "other");
    if (other.equals(id)) {
      throw new ValidationException("An entry cannot link to itself");
    }
    if (linkedEntryIds.add(other)) {
      touch();
    }
  }

  public final void removeLink(EntryId other) {
    if (linkedEntryIds.remove(other)) {
      touch();
    }
  }

  public final void archive() {
    if (status != EntryStatus.ARCHIVED) {
      status = EntryStatus.ARCHIVED;
      touch();
    }
  }

  public final void restore() {
    if (status != EntryStatus.ACTIVE) {
      status = EntryStatus.ACTIVE;
      touch();
    }
  }

  /** Records a successful mutation. Subclasses call this after changing their own fields. */
  protected final void touch() {
    this.modifiedAt = Instant.now();
  }

  /**
   * Rehydrates persisted metadata without recording a user-visible modification. The storage codec
   * uses this after decoding, when timestamps must be preserved exactly. Callers must supply
   * validated data.
   */
  public final void rehydrate(
      Set<String> tags, Set<UUID> collectionIds, Set<EntryId> linkedEntryIds, EntryStatus status) {
    Objects.requireNonNull(tags, "tags");
    Objects.requireNonNull(collectionIds, "collectionIds");
    Objects.requireNonNull(linkedEntryIds, "linkedEntryIds");
    Objects.requireNonNull(status, "status");
    this.tags.clear();
    tags.forEach(tag -> this.tags.add(requireTag(tag)));
    this.collectionIds.clear();
    this.collectionIds.addAll(collectionIds);
    this.linkedEntryIds.clear();
    this.linkedEntryIds.addAll(linkedEntryIds);
    this.status = status;
  }

  protected static String requireTitle(String title) {
    if (title == null || title.isBlank()) {
      throw new ValidationException("Entry title must not be blank");
    }
    String trimmed = title.trim();
    if (trimmed.length() > MAX_TITLE_LENGTH) {
      throw new ValidationException("Entry title exceeds " + MAX_TITLE_LENGTH + " characters");
    }
    return trimmed;
  }

  protected static String requireTag(String tag) {
    if (tag == null || tag.isBlank()) {
      throw new ValidationException("Tag must not be blank");
    }
    String trimmed = tag.trim();
    if (trimmed.length() > MAX_TAG_LENGTH) {
      throw new ValidationException("Tag exceeds " + MAX_TAG_LENGTH + " characters");
    }
    return trimmed;
  }

  protected static String requireContent(String content, String field) {
    Objects.requireNonNull(content, field);
    return content;
  }

  @Override
  public final boolean equals(Object other) {
    return other instanceof Entry entry && id.equals(entry.id);
  }

  @Override
  public final int hashCode() {
    return id.hashCode();
  }

  @Override
  public String toString() {
    return type().label() + "[" + id + "] " + title;
  }
}
