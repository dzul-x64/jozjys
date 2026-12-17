package dev.jozjyx.domain.repository;

import dev.jozjyx.domain.model.Workspace;

/**
 * Persistence boundary for the complete workspace. Infrastructure implements this port; the domain
 * never depends on a concrete storage format.
 */
public interface WorkspaceRepository {

  /** Loads the current workspace, or an empty one when no data exists yet. */
  Workspace load();

  /** Persists the workspace atomically; a failed save must leave the previous state readable. */
  void save(Workspace workspace);

  boolean exists();
}
