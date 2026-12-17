package dev.jozjyx.domain.model;

/** Task priority ordered from least to most urgent. */
public enum Priority {
  LOW("Low", 1),
  MEDIUM("Medium", 2),
  HIGH("High", 3),
  CRITICAL("Critical", 4);

  private final String label;
  private final int weight;

  Priority(String label, int weight) {
    this.label = label;
    this.weight = weight;
  }

  public String label() {
    return label;
  }

  public int weight() {
    return weight;
  }

  public Priority next() {
    Priority[] values = values();
    return values[(ordinal() + 1) % values.length];
  }
}
