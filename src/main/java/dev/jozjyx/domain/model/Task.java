package dev.jozjyx.domain.model;

import dev.jozjyx.domain.exception.ValidationException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

/** An actionable item with priority, optional deadline and a validated workflow state. */
public final class Task extends Entry {

  private String description;
  private Priority priority;
  private LocalDate deadline;
  private TaskStatus taskStatus;

  public Task(String title, String description) {
    this(
        EntryId.random(),
        title,
        description,
        Priority.MEDIUM,
        null,
        TaskStatus.PENDING,
        Instant.now(),
        Instant.now());
  }

  public Task(
      EntryId id,
      String title,
      String description,
      Priority priority,
      LocalDate deadline,
      TaskStatus taskStatus,
      Instant createdAt,
      Instant modifiedAt) {
    super(id, title, createdAt, modifiedAt);
    this.description = Objects.requireNonNull(description, "description");
    this.priority = Objects.requireNonNull(priority, "priority");
    this.deadline = deadline;
    this.taskStatus = Objects.requireNonNull(taskStatus, "taskStatus");
  }

  Task(
      Entry source,
      String description,
      Priority priority,
      LocalDate deadline,
      TaskStatus taskStatus) {
    super(source);
    this.description = Objects.requireNonNull(description, "description");
    this.priority = Objects.requireNonNull(priority, "priority");
    this.deadline = deadline;
    this.taskStatus = Objects.requireNonNull(taskStatus, "taskStatus");
  }

  public String getDescription() {
    return description;
  }

  public void setDescription(String description) {
    this.description = Objects.requireNonNull(description, "description");
    touch();
  }

  public Priority getPriority() {
    return priority;
  }

  public void setPriority(Priority priority) {
    this.priority = Objects.requireNonNull(priority, "priority");
    touch();
  }

  public LocalDate getDeadline() {
    return deadline;
  }

  public void setDeadline(LocalDate deadline) {
    this.deadline = deadline;
    touch();
  }

  public TaskStatus getTaskStatus() {
    return taskStatus;
  }

  public void start() {
    transitionTo(TaskStatus.IN_PROGRESS);
  }

  public void complete() {
    transitionTo(TaskStatus.COMPLETED);
  }

  public void reopen() {
    transitionTo(TaskStatus.PENDING);
  }

  /** Applies a workflow transition, rejecting transitions the state machine does not allow. */
  public void transitionTo(TaskStatus target) {
    Objects.requireNonNull(target, "target");
    if (!taskStatus.canTransitionTo(target)) {
      throw new ValidationException(
          "Cannot move task from " + taskStatus.label() + " to " + target.label());
    }
    this.taskStatus = target;
    touch();
  }

  /** Overdue is always derived, never stored: an open task whose deadline is in the past. */
  public boolean isOverdue(LocalDate today) {
    return taskStatus.isOpen() && deadline != null && deadline.isBefore(today);
  }

  public boolean isDueWithin(LocalDate today, int days) {
    return taskStatus.isOpen()
        && deadline != null
        && !deadline.isBefore(today)
        && !deadline.isAfter(today.plusDays(days));
  }

  @Override
  public EntryType type() {
    return EntryType.TASK;
  }

  @Override
  public String summary() {
    return description.lines().findFirst().orElse("");
  }

  @Override
  public String contentText() {
    return description;
  }

  @Override
  public Task copy() {
    return new Task(this, description, priority, deadline, taskStatus);
  }
}
