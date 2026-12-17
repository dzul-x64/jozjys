package dev.jozjyx.application;

import dev.jozjyx.domain.model.Workspace;
import dev.jozjyx.domain.repository.WorkspaceRepository;
import dev.jozjyx.infrastructure.persistence.PersistenceException;

/** Test double: keeps the workspace in memory and can simulate a failed save. */
public final class InMemoryWorkspaceRepository implements WorkspaceRepository {

  private Workspace stored = new Workspace();
  private boolean failNextSave;

  public void failNextSave() {
    failNextSave = true;
  }

  public Workspace stored() {
    return stored.copy();
  }

  @Override
  public Workspace load() {
    return stored.copy();
  }

  @Override
  public void save(Workspace workspace) {
    if (failNextSave) {
      failNextSave = false;
      throw new PersistenceException("simulated disk failure");
    }
    stored = workspace.copy();
  }

  @Override
  public boolean exists() {
    return true;
  }
}
