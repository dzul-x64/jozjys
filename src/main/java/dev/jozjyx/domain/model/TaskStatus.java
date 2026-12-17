package dev.jozjyx.domain.model;

/** Workflow state of a task. Transitions are validated by {@link Task}. */
public enum TaskStatus {
  PENDING("Pending"),
  IN_PROGRESS("In progress"),
  COMPLETED("Completed");

  private final String label;

  TaskStatus(String label) {
    this.label = label;
  }

  public String label() {
    return label;
  }

  public boolean isOpen() {
    return this != COMPLETED;
  }

  public boolean canTransitionTo(TaskStatus target) {
    return switch (this) {
      case PENDING -> target == IN_PROGRESS || target == COMPLETED;
      case IN_PROGRESS -> target == COMPLETED || target == PENDING;
      case COMPLETED -> target == PENDING;
    };
  }
}
