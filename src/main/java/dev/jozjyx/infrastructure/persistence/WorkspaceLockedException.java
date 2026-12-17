package dev.jozjyx.infrastructure.persistence;

/** Another Jozjyx instance already owns the data directory. */
public final class WorkspaceLockedException extends PersistenceException {

  private static final long serialVersionUID = 1L;

  public WorkspaceLockedException(String message) {
    super(message);
  }
}
