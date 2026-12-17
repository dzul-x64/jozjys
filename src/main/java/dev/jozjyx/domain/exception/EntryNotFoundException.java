package dev.jozjyx.domain.exception;

/** Raised when an entry identifier does not resolve. */
public final class EntryNotFoundException extends DomainException {

  private static final long serialVersionUID = 1L;

  public EntryNotFoundException(String message) {
    super(message);
  }
}
