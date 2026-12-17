package dev.jozjyx.application;

import dev.jozjyx.domain.model.Workspace;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.Optional;

/** Bounded in-memory history of workspace mementos. */
public final class UndoManager {

  public static final int DEFAULT_LIMIT = 50;

  private final Deque<Workspace> history = new ArrayDeque<>();
  private final int limit;

  public UndoManager() {
    this(DEFAULT_LIMIT);
  }

  public UndoManager(int limit) {
    if (limit < 1) {
      throw new IllegalArgumentException("Undo limit must be positive");
    }
    this.limit = limit;
  }

  void record(Workspace snapshot) {
    Objects.requireNonNull(snapshot, "snapshot");
    if (history.size() >= limit) {
      history.removeLast();
    }
    history.push(snapshot.copy());
  }

  Optional<Workspace> undo() {
    return Optional.ofNullable(history.poll());
  }

  public boolean canUndo() {
    return !history.isEmpty();
  }

  public int size() {
    return history.size();
  }

  public void clear() {
    history.clear();
  }
}
