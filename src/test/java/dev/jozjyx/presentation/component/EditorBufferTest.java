package dev.jozjyx.presentation.component;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;
import java.util.List;
import org.junit.jupiter.api.Test;

class EditorBufferTest {

  @Test
  void insertsAtCursorAndAdvancesIt() {
    EditorBuffer buffer = new EditorBuffer("abc");

    buffer.moveLeft();
    buffer.insert('X');

    assertEquals("abXc", buffer.text());
    assertEquals(3, buffer.cursor());
  }

  @Test
  void backspaceAndDeleteRemoveAroundTheCursor() {
    EditorBuffer buffer = new EditorBuffer("abc");
    buffer.moveLeft();

    buffer.backspace();
    assertEquals("ac", buffer.text());
    assertEquals(1, buffer.cursor());

    buffer.delete();
    assertEquals("a", buffer.text());
  }

  @Test
  void verticalMovementKeepsTheColumnWhenPossible() {
    EditorBuffer buffer = new EditorBuffer("abcd\nef\nghij");

    buffer.moveUp();
    assertEquals(1, buffer.cursorLine());
    assertEquals(2, buffer.cursorColumn());

    buffer.moveUp();
    assertEquals(0, buffer.cursorLine());
    assertEquals(2, buffer.cursorColumn());

    buffer.moveDown();
    assertEquals(1, buffer.cursorLine());
  }

  @Test
  void linesPreserveTrailingEmptyLine() {
    EditorBuffer buffer = new EditorBuffer("a\n");

    assertEquals(List.of("a", ""), buffer.lines());
  }

  @Test
  void handleKeyEditsText() {
    EditorBuffer buffer = new EditorBuffer();

    buffer.handleKey(new KeyStroke('h', false, false));
    buffer.handleKey(new KeyStroke('i', false, false));
    buffer.handleKey(new KeyStroke(KeyType.Enter));
    buffer.handleKey(new KeyStroke('!', false, false));
    buffer.handleKey(new KeyStroke(KeyType.Backspace));

    assertEquals("hi\n", buffer.text());
  }

  @Test
  void homeAndEndOperateWithinTheCurrentLine() {
    EditorBuffer buffer = new EditorBuffer("first\nsecond");

    buffer.moveHome();
    assertEquals(6, buffer.cursor());
    buffer.moveEnd();
    assertEquals(12, buffer.cursor());
  }

  @Test
  void controlCharactersAreNeverInserted() {
    EditorBuffer buffer = new EditorBuffer();

    buffer.handleKey(new KeyStroke('\u001b', false, false));
    buffer.handleKey(new KeyStroke('\u0007', false, false));

    assertEquals("", buffer.text());
  }

  @Test
  void leakedCsiSequenceIsSwallowedAfterEscape() {
    EditorBuffer buffer = new EditorBuffer();

    for (char character : "\u001b[27;2;13f".toCharArray()) {
      buffer.handleKey(new KeyStroke(character, false, false));
    }
    buffer.handleKey(new KeyStroke('x', false, false));

    assertEquals("x", buffer.text());
  }

  @Test
  void ctrlModifiedCharactersAreNotInsertedAsText() {
    EditorBuffer buffer = new EditorBuffer();

    buffer.handleKey(new KeyStroke('s', true, false));

    assertEquals("", buffer.text());
  }
}
