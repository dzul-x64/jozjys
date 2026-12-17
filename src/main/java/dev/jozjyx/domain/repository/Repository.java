package dev.jozjyx.domain.repository;

import java.util.List;
import java.util.Optional;

/**
 * Minimal generic persistence contract. Concrete repositories narrow the type parameters and add
 * domain-specific queries.
 *
 * @param <T> entity type
 * @param <ID> identity type
 */
public interface Repository<T, ID> {

  Optional<T> findById(ID id);

  List<T> findAll();

  void save(T entity);

  void deleteById(ID id);
}
