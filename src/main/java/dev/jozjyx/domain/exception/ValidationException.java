package dev.jozjyx.domain.exception;

/** Raised when input violates a domain invariant. */
public final class ValidationException extends DomainException {

  private static final long serialVersionUID = 1L;

  public ValidationException(String message) {
    super(message);
  }
}
