package dev.jozjyx.presentation.component;

import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;
import java.util.List;
import java.util.Objects;

/**
 * A small set of editable fields with one focused field. Used for entry editing and creation forms;
 * rendering and submission stay in the presentation layer.
 */
public final class FormEditor {

  public enum Result {
    HANDLED,
    SUBMIT,
    CANCEL
  }

  /** One labelled field; multiline fields receive Enter as a newline. */
  public record Field(String label, boolean multiline, EditorBuffer buffer) {
    public Field {
      Objects.requireNonNull(label, "label");
      Objects.requireNonNull(buffer, "buffer");
    }

    public static Field of(String label, boolean multiline, String value) {
      return new Field(label, multiline, new EditorBuffer(value));
    }
  }

  private final List<Field> fields;
  private int focused;

  public FormEditor(List<Field> fields) {
    if (fields == null || fields.isEmpty()) {
      throw new IllegalArgumentException("A form needs at least one field");
    }
    this.fields = List.copyOf(fields);
  }

  public List<Field> fields() {
    return fields;
  }

  public int focusedIndex() {
    return focused;
  }

  public Field focusedField() {
    return fields.get(focused);
  }

  public List<String> values() {
    return fields.stream().map(field -> field.buffer().text()).toList();
  }

  public void focusNext() {
    focused = (focused + 1) % fields.size();
  }

  public void focusPrevious() {
    focused = (focused - 1 + fields.size()) % fields.size();
  }

  public Result handleKey(KeyStroke key) {
    if (key == null) {
      return Result.HANDLED;
    }
    if (key.getKeyType() == KeyType.Escape) {
      return Result.CANCEL;
    }
    if (key.getKeyType() == KeyType.Tab) {
      focusNext();
      return Result.HANDLED;
    }
    if (key.getKeyType() == KeyType.ReverseTab) {
      focusPrevious();
      return Result.HANDLED;
    }
    if (key.getKeyType() == KeyType.Character
        && key.isCtrlDown()
        && key.getCharacter() != null
        && Character.toLowerCase(key.getCharacter()) == 's') {
      return Result.SUBMIT;
    }
    Field field = focusedField();
    if (key.getKeyType() == KeyType.Enter && !field.multiline()) {
      if (focused == fields.size() - 1) {
        return Result.SUBMIT;
      }
      focusNext();
      return Result.HANDLED;
    }
    field.buffer().handleKey(key);
    return Result.HANDLED;
  }
}
