package dev.jozjyx.infrastructure.persistence;

/** The stored workspace cannot be trusted: bad magic, checksum, structure or invariants. */
public final class CorruptedWorkspaceException extends PersistenceException {

  private static final long serialVersionUID = 1L;

  public CorruptedWorkspaceException(String message) {
    super(message);
  }

  public CorruptedWorkspaceException(String message, Throwable cause) {
    super(message, cause);
  }
}
