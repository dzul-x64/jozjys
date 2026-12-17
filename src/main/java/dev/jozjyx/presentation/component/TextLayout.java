package dev.jozjyx.presentation.component;

import java.util.ArrayList;
import java.util.List;

/** Small text-layout helpers used by the TUI to fit content into terminal cells. */
public final class TextLayout {

  private TextLayout() {}

  /** Wraps text to the given width, honouring explicit newlines and breaking long words. */
  public static List<String> wrap(String text, int width) {
    if (width < 1) {
      throw new IllegalArgumentException("width must be positive");
    }
    List<String> result = new ArrayList<>();
    String safe = text == null ? "" : text;
    for (String paragraph : safe.split("\n", -1)) {
      if (paragraph.isEmpty()) {
        result.add("");
        continue;
      }
      String remaining = paragraph;
      while (remaining.length() > width) {
        int breakAt = remaining.lastIndexOf(' ', width);
        if (breakAt <= 0) {
          breakAt = width;
        }
        result.add(remaining.substring(0, breakAt));
        remaining = remaining.substring(breakAt).stripLeading();
      }
      result.add(remaining);
    }
    return result;
  }

  /** Shortens text to the width, appending an ellipsis when content was cut. */
  public static String truncate(String text, int width) {
    if (text == null || width <= 0) {
      return "";
    }
    if (text.length() <= width) {
      return text;
    }
    if (width <= 3) {
      return text.substring(0, width);
    }
    return text.substring(0, width - 3) + "...";
  }

  /** Truncates to the width and pads with spaces so later columns stay aligned. */
  public static String pad(String text, int width) {
    String safe = text == null ? "" : text;
    String clipped = safe.length() <= width ? safe : safe.substring(0, Math.max(0, width));
    return clipped + " ".repeat(Math.max(0, width - clipped.length()));
  }
}
