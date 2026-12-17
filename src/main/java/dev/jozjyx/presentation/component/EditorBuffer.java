package dev.jozjyx.presentation.component;

import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;
import java.util.List;

/**
 * Editable multiline text buffer with a cursor. The presentation layer owns input semantics while
 * Lanterna remains responsible for terminal rendering.
 */
public final class EditorBuffer {

  private final StringBuilder text;
  private int cursor;
  private int escapeState;

  public EditorBuffer() {
    this("");
  }

  public EditorBuffer(String initial) {
    this.text = new StringBuilder(initial == null ? "" : initial);
    this.cursor = this.text.length();
  }

  public String text() {
    return text.toString();
  }

  public int cursor() {
    return cursor;
  }

  public void insert(char character) {
    text.insert(cursor, character);
    cursor++;
  }

  public void insert(String value) {
    text.insert(cursor, value);
    cursor += value.length();
  }

  public void newline() {
    insert('\n');
  }

  public void backspace() {
    if (cursor > 0) {
      text.deleteCharAt(cursor - 1);
      cursor--;
    }
  }

  public void delete() {
    if (cursor < text.length()) {
      text.deleteCharAt(cursor);
    }
  }

  public void moveLeft() {
    if (cursor > 0) {
      cursor--;
    }
  }

  public void moveRight() {
    if (cursor < text.length()) {
      cursor++;
    }
  }

  public void moveUp() {
    int start = lineStart(cursor);
    if (start == 0) {
      return;
    }
    int previousStart = lineStart(start - 1);
    int column = cursor - start;
    cursor = Math.min(previousStart + column, start - 1);
  }

  public void moveDown() {
    int end = lineEnd(cursor);
    if (end >= text.length()) {
      return;
    }
    int nextStart = end + 1;
    int nextEnd = lineEnd(nextStart);
    int column = cursor - lineStart(cursor);
    cursor = Math.min(nextStart + column, nextEnd);
  }

  public void moveHome() {
    cursor = lineStart(cursor);
  }

  public void moveEnd() {
    cursor = lineEnd(cursor);
  }

  public int cursorLine() {
    int line = 0;
    for (int index = 0; index < cursor; index++) {
      if (text.charAt(index) == '\n') {
        line++;
      }
    }
    return line;
  }

  public int cursorColumn() {
    return cursor - lineStart(cursor);
  }

  public int lineCount() {
    int lines = 1;
    for (int index = 0; index < text.length(); index++) {
      if (text.charAt(index) == '\n') {
        lines++;
      }
    }
    return lines;
  }

  public List<String> lines() {
    return List.of(text.toString().split("\n", -1));
  }

  public String line(int index) {
    List<String> lines = lines();
    return index >= 0 && index < lines.size() ? lines.get(index) : "";
  }

  /** Applies a key press to the buffer. Returns false when the key is not an editing key. */
  public boolean handleKey(KeyStroke key) {
    if (key == null) {
      return false;
    }
    if (key.getKeyType() == KeyType.Character) {
      return handleCharacter(key);
    }
    switch (key.getKeyType()) {
      case Backspace -> backspace();
      case Delete -> delete();
      case ArrowLeft -> moveLeft();
      case ArrowRight -> moveRight();
      case ArrowUp -> moveUp();
      case ArrowDown -> moveDown();
      case Home -> moveHome();
      case End -> moveEnd();
      case Enter -> newline();
      default -> {
        return false;
      }
    }
    return true;
  }

  /**
   * Inserts printable characters only. Control characters and modified keys are dropped, and a
   * leaked terminal escape sequence (for example an undecoded {@code CSI 27;2;13~}) is swallowed
   * instead of polluting the text.
   */
  private boolean handleCharacter(KeyStroke key) {
    if (key.isCtrlDown() || key.isAltDown()) {
      return false;
    }
    char character = key.getCharacter();
    if (escapeState == 2) {
      if (character >= 0x40 && character <= 0x7E) {
        escapeState = 0;
      }
      return true;
    }
    if (escapeState == 1) {
      if (character == '[') {
        escapeState = 2;
        return true;
      }
      escapeState = 0;
    }
    if (character == 27) {
      escapeState = 1;
      return true;
    }
    if (Character.isISOControl(character)) {
      return true;
    }
    insert(character);
    return true;
  }

  private int lineStart(int index) {
    int start = index;
    while (start > 0 && text.charAt(start - 1) != '\n') {
      start--;
    }
    return start;
  }

  private int lineEnd(int index) {
    int end = index;
    while (end < text.length() && text.charAt(end) != '\n') {
      end++;
    }
    return end;
  }
}
