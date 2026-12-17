package dev.jozjyx.domain.repository;

import dev.jozjyx.domain.model.Entry;
import dev.jozjyx.domain.model.EntryId;
import dev.jozjyx.domain.model.SearchQuery;
import java.util.List;
import java.util.UUID;

/** Entry access and query operations used by the application layer. */
public interface EntryRepository extends Repository<Entry, EntryId> {

  List<Entry> search(SearchQuery query);

  /** Returns entries assignable to the requested subtype, preserving the concrete instances. */
  <T extends Entry> List<T> findByType(Class<T> type);

  List<Entry> entriesInCollection(UUID collectionId);
}
