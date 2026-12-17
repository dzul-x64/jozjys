package dev.jozjyx.domain.exception;

/** Raised when a collection identifier does not resolve. */
public final class CollectionNotFoundException extends DomainException {

  private static final long serialVersionUID = 1L;

  public CollectionNotFoundException(String message) {
    super(message);
  }
}
