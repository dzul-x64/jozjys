package dev.jozjyx.domain.model;

/** Lifecycle state shared by every entry: active or archived. */
public enum EntryStatus {
  ACTIVE("Active"),
  ARCHIVED("Archived");

  private final String label;

  EntryStatus(String label) {
    this.label = label;
  }

  public String label() {
    return label;
  }
}
