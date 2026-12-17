package dev.jozjyx.infrastructure.persistence;

/** The workspace file was written by an incompatible schema version. */
public final class UnsupportedSchemaVersionException extends PersistenceException {

  private static final long serialVersionUID = 1L;

  public UnsupportedSchemaVersionException(String message) {
    super(message);
  }
}
