package dev.jozjyx.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.jozjyx.domain.exception.ValidationException;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class TaskTest {

  @Test
  void overdueIsDerivedFromDeadlineAndCompletion() {
    Task task = new Task("Task", "Description");
    task.setDeadline(LocalDate.of(2026, 1, 1));

    assertTrue(task.isOverdue(LocalDate.of(2026, 1, 2)));
    assertFalse(task.isOverdue(LocalDate.of(2026, 1, 1)));

    task.complete();
    assertFalse(task.isOverdue(LocalDate.of(2026, 1, 2)));
  }

  @Test
  void workflowTransitionsAreValidated() {
    Task task = new Task("Task", "Description");
    task.start();
    assertEquals(TaskStatus.IN_PROGRESS, task.getTaskStatus());

    task.complete();
    assertEquals(TaskStatus.COMPLETED, task.getTaskStatus());

    assertThrows(ValidationException.class, task::start);

    task.reopen();
    assertEquals(TaskStatus.PENDING, task.getTaskStatus());
  }

  @Test
  void dueWithinOnlyMatchesOpenTasksInsideTheWindow() {
    Task task = new Task("Task", "Description");
    task.setDeadline(LocalDate.of(2026, 3, 5));

    assertTrue(task.isDueWithin(LocalDate.of(2026, 3, 1), 7));
    assertFalse(task.isDueWithin(LocalDate.of(2026, 3, 1), 2));
    assertFalse(task.isDueWithin(LocalDate.of(2026, 3, 6), 7));

    task.complete();
    assertFalse(task.isDueWithin(LocalDate.of(2026, 3, 1), 7));
  }

  @Test
  void priorityCyclesThroughAllLevels() {
    assertEquals(Priority.MEDIUM, Priority.LOW.next());
    assertEquals(Priority.LOW, Priority.CRITICAL.next());
  }
}
