package dev.jozjyx.domain.model;

/** The concrete kind of an {@link Entry}. */
public enum EntryType {
  INBOX("Inbox"),
  TASK("Task"),
  NOTE("Note"),
  IDEA("Idea"),
  REFERENCE("Reference");

  private final String label;

  EntryType(String label) {
    this.label = label;
  }

  public String label() {
    return label;
  }

  public boolean isKnowledge() {
    return this == NOTE || this == IDEA || this == REFERENCE;
  }
}
