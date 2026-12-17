package dev.jozjyx.presentation.navigation;

/** Primary screens reachable from the sidebar. */
public enum Section {
  OVERVIEW("Overview"),
  INBOX("Inbox"),
  TASKS("Tasks"),
  KNOWLEDGE("Knowledge"),
  COLLECTIONS("Collections"),
  ARCHIVE("Archive"),
  SEARCH("Search");

  private final String label;

  Section(String label) {
    this.label = label;
  }

  public String label() {
    return label;
  }
}
