package dev.jozjyx.presentation;

import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;
import com.googlecode.lanterna.screen.Screen;
import com.googlecode.lanterna.screen.TerminalScreen;
import com.googlecode.lanterna.terminal.DefaultTerminalFactory;
import com.googlecode.lanterna.terminal.Terminal;
import dev.jozjyx.application.JozjyxService;
import java.io.IOException;
import java.util.Objects;

/**
 * Terminal lifecycle and the interactive loop. The view owns all screen content; this class only
 * starts the Lanterna screen, pumps keys and guarantees terminal cleanup.
 */
public final class JozjyxTui {

  private final JozjyxView view;

  public JozjyxTui(JozjyxService service) {
    this(new JozjyxView(Objects.requireNonNull(service, "service")));
  }

  public JozjyxTui(JozjyxView view) {
    this.view = Objects.requireNonNull(view, "view");
  }

  public void run() throws IOException {
    Terminal terminal = new DefaultTerminalFactory().createTerminal();
    Screen screen = new TerminalScreen(terminal);
    try {
      screen.startScreen();
      terminal.setCursorVisible(false);
      // Some terminals enable xterm's modifyOtherKeys mode, which encodes modified keys as
      // CSI 27;modifier;code~ sequences that Lanterna does not decode. Disable it so keys arrive
      // in their plain form.
      terminal.putString("\u001b[>4;0m");
      terminal.flush();
      while (!view.shouldQuit()) {
        // Polling the size triggers Lanterna's resize listener even when SIGWINCH is not
        // delivered (for example in embedded terminals).
        terminal.getTerminalSize();
        screen.doResizeIfNecessary();
        view.draw(screen.newTextGraphics());
        screen.setCursorPosition(null);
        screen.refresh();
        KeyStroke key = screen.readInput();
        if (key == null) {
          continue;
        }
        if (key.getKeyType() == KeyType.EOF) {
          break;
        }
        if (key.isCtrlDown() && key.getCharacter() != null && key.getCharacter() == 'c') {
          break;
        }
        view.handleKey(key);
      }
    } finally {
      screen.stopScreen();
    }
  }
}
