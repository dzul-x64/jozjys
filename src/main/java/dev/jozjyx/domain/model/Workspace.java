package dev.jozjyx.domain.model;

import dev.jozjyx.domain.exception.CollectionNotFoundException;
import dev.jozjyx.domain.exception.DomainException;
import dev.jozjyx.domain.exception.EntryNotFoundException;
import dev.jozjyx.domain.exception.ValidationException;
import dev.jozjyx.domain.repository.EntryRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * In-memory aggregate of every entry, collection and relationship.
 *
 * <p>The workspace is also the {@link EntryRepository}: it owns the entry map and enforces
 * aggregate invariants (links are symmetric and point at existing entries, collection membership
 * points at existing collections, collection names are unique). Persistence is a separate port.
 */
public final class Workspace implements EntryRepository {

  private final Map<EntryId, Entry> entries = new LinkedHashMap<>();
  private final Map<UUID, EntryCollection> collections = new LinkedHashMap<>();

  public Workspace() {}

  private Workspace(Workspace source) {
    source.entries.values().forEach(entry -> entries.put(entry.getId(), entry.copy()));
    source
        .collections
        .values()
        .forEach(collection -> collections.put(collection.getId(), collection.copy()));
  }

  // ---------------------------------------------------------------- entries

  @Override
  public Optional<Entry> findById(EntryId id) {
    return Optional.ofNullable(entries.get(id));
  }

  public Entry requireEntry(EntryId id) {
    Entry entry = entries.get(id);
    if (entry == null) {
      throw new EntryNotFoundException("Entry not found: " + id);
    }
    return entry;
  }

  @Override
  public List<Entry> findAll() {
    return List.copyOf(entries.values());
  }

  /** Adds or replaces an entry. Link symmetry is validated by {@link #validate()}. */
  @Override
  public void save(Entry entry) {
    Objects.requireNonNull(entry, "entry");
    entries.put(entry.getId(), entry);
  }

  @Override
  public void deleteById(EntryId id) {
    Entry removed = entries.remove(id);
    if (removed == null) {
      return;
    }
    for (EntryId linked : removed.getLinkedEntryIds()) {
      Entry other = entries.get(linked);
      if (other != null) {
        other.removeLink(id);
      }
    }
  }

  @Override
  public List<Entry> search(SearchQuery query) {
    Objects.requireNonNull(query, "query");
    return entries.values().stream().filter(query::matches).toList();
  }

  @Override
  public <T extends Entry> List<T> findByType(Class<T> type) {
    Objects.requireNonNull(type, "type");
    return entries.values().stream().filter(type::isInstance).map(type::cast).toList();
  }

  @Override
  public List<Entry> entriesInCollection(UUID collectionId) {
    return entries.values().stream()
        .filter(entry -> entry.getCollectionIds().contains(collectionId))
        .toList();
  }

  /** Creates an undirected link between two existing entries. */
  public void link(EntryId first, EntryId second) {
    if (first.equals(second)) {
      throw new ValidationException("An entry cannot link to itself");
    }
    Entry a = requireEntry(first);
    Entry b = requireEntry(second);
    a.addLink(second);
    b.addLink(first);
  }

  /** Removes an undirected link if it exists. */
  public void unlink(EntryId first, EntryId second) {
    Entry a = entries.get(first);
    Entry b = entries.get(second);
    if (a != null) {
      a.removeLink(second);
    }
    if (b != null) {
      b.removeLink(first);
    }
  }

  /** Canonical, duplicate-free view of every relationship. */
  public List<EntryLink> links() {
    Set<EntryLink> unique = new LinkedHashSet<>();
    entries
        .values()
        .forEach(
            entry ->
                entry
                    .getLinkedEntryIds()
                    .forEach(linked -> unique.add(new EntryLink(entry.getId(), linked))));
    return unique.stream()
        .sorted(
            (left, right) -> {
              int byFirst = left.first().compareTo(right.first());
              return byFirst != 0 ? byFirst : left.second().compareTo(right.second());
            })
        .collect(Collectors.toList());
  }

  // ------------------------------------------------------------ collections

  public EntryCollection createCollection(String name) {
    String validName = EntryCollection.requireName(name);
    if (findCollectionByName(validName).isPresent()) {
      throw new ValidationException("Collection already exists: " + validName);
    }
    EntryCollection collection = new EntryCollection(validName);
    collections.put(collection.getId(), collection);
    return collection;
  }

  /** Rehydrates a persisted collection without generating a new identity. */
  public void addCollection(EntryCollection collection) {
    Objects.requireNonNull(collection, "collection");
    collections.put(collection.getId(), collection);
  }

  public Optional<EntryCollection> findCollection(UUID id) {
    return Optional.ofNullable(collections.get(id));
  }

  public EntryCollection requireCollection(UUID id) {
    EntryCollection collection = collections.get(id);
    if (collection == null) {
      throw new CollectionNotFoundException("Collection not found: " + id);
    }
    return collection;
  }

  public Optional<EntryCollection> findCollectionByName(String name) {
    String needle = name == null ? "" : name.trim();
    return collections.values().stream().filter(c -> c.hasName(needle)).findFirst();
  }

  public List<EntryCollection> collections() {
    return List.copyOf(collections.values());
  }

  public void renameCollection(UUID id, String name) {
    EntryCollection collection = requireCollection(id);
    String validName = EntryCollection.requireName(name);
    findCollectionByName(validName)
        .filter(other -> !other.getId().equals(id))
        .ifPresent(
            other -> {
              throw new ValidationException("Collection already exists: " + validName);
            });
    collection.rename(validName);
  }

  /** Removes a collection and its memberships. Member entries are never deleted. */
  public void removeCollection(UUID id) {
    EntryCollection removed = collections.remove(id);
    if (removed == null) {
      throw new CollectionNotFoundException("Collection not found: " + id);
    }
    entries.values().forEach(entry -> entry.removeFromCollection(id));
  }

  // -------------------------------------------------------------- invariants

  /**
   * Verifies aggregate invariants. Called after decoding persisted state and by tests; a violation
   * means the data cannot be trusted.
   */
  public void validate() {
    Set<String> names = new LinkedHashSet<>();
    for (EntryCollection collection : collections.values()) {
      String key = collection.getName().toLowerCase(Locale.ROOT);
      if (!names.add(key)) {
        throw new DomainException("Duplicate collection name: " + collection.getName());
      }
    }
    for (Map.Entry<EntryId, Entry> mapEntry : entries.entrySet()) {
      Entry entry = mapEntry.getValue();
      if (!entry.getId().equals(mapEntry.getKey())) {
        throw new DomainException("Entry stored under a different identifier: " + entry.getId());
      }
      for (UUID collectionId : entry.getCollectionIds()) {
        if (!collections.containsKey(collectionId)) {
          throw new DomainException(
              "Entry " + entry.getId() + " belongs to unknown collection " + collectionId);
        }
      }
      for (EntryId linked : entry.getLinkedEntryIds()) {
        Entry other = entries.get(linked);
        if (other == null) {
          throw new DomainException("Entry " + entry.getId() + " links to missing entry " + linked);
        }
        if (!other.getLinkedEntryIds().contains(entry.getId())) {
          throw new DomainException("Asymmetric link between " + entry.getId() + " and " + linked);
        }
      }
    }
  }

  /** Deep copy used for undo mementos. */
  public Workspace copy() {
    return new Workspace(this);
  }

  public int entryCount() {
    return entries.size();
  }

  public int collectionCount() {
    return collections.size();
  }

  public boolean isEmpty() {
    return entries.isEmpty() && collections.isEmpty();
  }

  /** Entries sorted by most recent modification, newest first. */
  public List<Entry> recentlyModified(int limit) {
    return entries.values().stream()
        .sorted((left, right) -> right.getModifiedAt().compareTo(left.getModifiedAt()))
        .limit(Math.max(0, limit))
        .collect(Collectors.toCollection(ArrayList::new));
  }
}
