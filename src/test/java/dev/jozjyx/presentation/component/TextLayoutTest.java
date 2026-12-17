package dev.jozjyx.presentation.component;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class TextLayoutTest {

  @Test
  void wrapHonoursExplicitNewlines() {
    assertEquals(List.of("hello", "world"), TextLayout.wrap("hello\nworld", 10));
    assertEquals(List.of("a", ""), TextLayout.wrap("a\n", 5));
  }

  @Test
  void wrapBreaksAtSpacesWhenPossible() {
    assertEquals(List.of("hello", "world"), TextLayout.wrap("hello world", 8));
  }

  @Test
  void wrapBreaksLongWordsAtTheWidth() {
    assertEquals(List.of("abc", "def"), TextLayout.wrap("abcdef", 3));
  }

  @Test
  void truncateAddsEllipsisOnlyWhenNeeded() {
    assertEquals("abc", TextLayout.truncate("abc", 5));
    assertEquals("ab...", TextLayout.truncate("abcdef", 5));
    assertEquals("", TextLayout.truncate("abc", 0));
  }

  @Test
  void padFillsToWidthAndNeverOverflows() {
    assertEquals("ab   ", TextLayout.pad("ab", 5));
    assertEquals("abcde", TextLayout.pad("abcdef", 5));
  }
}
