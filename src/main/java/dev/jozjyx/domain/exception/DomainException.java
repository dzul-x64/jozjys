package dev.jozjyx.domain.exception;

/** Base class for errors caused by invalid domain state or input. */
public class DomainException extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public DomainException(String message) {
    super(message);
  }

  public DomainException(String message, Throwable cause) {
    super(message, cause);
  }
}
