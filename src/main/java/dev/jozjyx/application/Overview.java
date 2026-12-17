package dev.jozjyx.application;

import dev.jozjyx.domain.model.Entry;
import dev.jozjyx.domain.model.EntryCollection;
import dev.jozjyx.domain.model.InboxEntry;
import dev.jozjyx.domain.model.Task;
import java.util.List;

/** Derived dashboard data. Nothing here is persisted: every value is computed from entries. */
public record Overview(
    List<InboxEntry> inbox,
    List<Task> pendingTasks,
    List<Task> overdueTasks,
    List<Task> upcomingDeadlines,
    List<Entry> recentlyModified,
    List<EntryCollection> collections) {

  public Overview {
    inbox = List.copyOf(inbox);
    pendingTasks = List.copyOf(pendingTasks);
    overdueTasks = List.copyOf(overdueTasks);
    upcomingDeadlines = List.copyOf(upcomingDeadlines);
    recentlyModified = List.copyOf(recentlyModified);
    collections = List.copyOf(collections);
  }

  public int inboxCount() {
    return inbox.size();
  }

  public int overdueCount() {
    return overdueTasks.size();
  }
}
