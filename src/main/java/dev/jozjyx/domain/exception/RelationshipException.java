package dev.jozjyx.domain.exception;

/** Raised when an entry relationship is invalid, for example a self-link. */
public final class RelationshipException extends DomainException {

  private static final long serialVersionUID = 1L;

  public RelationshipException(String message) {
    super(message);
  }
}
