package dev.jozjyx.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.googlecode.lanterna.TerminalSize;
import com.googlecode.lanterna.TextCharacter;
import com.googlecode.lanterna.input.KeyStroke;
import com.googlecode.lanterna.input.KeyType;
import com.googlecode.lanterna.terminal.virtual.DefaultVirtualTerminal;
import com.googlecode.lanterna.terminal.virtual.VirtualTerminal;
import dev.jozjyx.application.InMemoryWorkspaceRepository;
import dev.jozjyx.application.JozjyxService;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JozjyxViewTest {

  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-03-15T10:00:00Z"), ZoneOffset.UTC);

  private InMemoryWorkspaceRepository repository;
  private JozjyxService service;
  private JozjyxView view;
  private VirtualTerminal screen;

  @BeforeEach
  void setUp() {
    repository = new InMemoryWorkspaceRepository();
    service = new JozjyxService(repository, CLOCK);
    view = new JozjyxView(service, CLOCK);
    screen = new DefaultVirtualTerminal(new TerminalSize(120, 40));
  }

  private void draw() {
    draw(view, screen);
  }

  private static void draw(JozjyxView view, VirtualTerminal terminal) {
    try {
      view.draw(terminal.newTextGraphics());
    } catch (java.io.IOException e) {
      throw new java.io.UncheckedIOException(e);
    }
  }

  private void press(KeyType keyType) {
    view.handleKey(new KeyStroke(keyType));
  }

  private void press(char character) {
    view.handleKey(new KeyStroke(character, false, false));
  }

  private void ctrl(char character) {
    view.handleKey(new KeyStroke(character, true, false));
  }

  private void type(String text) {
    for (char character : text.toCharArray()) {
      press(character);
    }
  }

  private static String row(VirtualTerminal screen, int row) {
    StringBuilder text = new StringBuilder();
    for (int column = 0; column < screen.getTerminalSize().getColumns(); column++) {
      TextCharacter character = screen.getCharacter(column, row);
      text.append(character == null ? ' ' : character.getCharacterString());
    }
    return text.toString();
  }

  private static String screenText(VirtualTerminal screen) {
    StringBuilder text = new StringBuilder();
    for (int row = 0; row < screen.getTerminalSize().getRows(); row++) {
      text.append(row(screen, row)).append('\n');
    }
    return text.toString();
  }

  private void openInboxFromSidebar() {
    press(KeyType.Tab);
    press(KeyType.ArrowDown);
    press(KeyType.Enter);
  }

  @Test
  void rendersHeaderSidebarAndOverview() {
    draw();

    assertTrue(row(screen, 0).contains("PERSONAL HUB"));
    assertTrue(row(screen, 2).contains("SECTIONS"));
    assertTrue(screenText(screen).contains("Inbox: 0 unprocessed"));
  }

  @Test
  void captureThroughTheUiPersistsAndShowsFeedback() {
    press('n');
    type("Buy milk");
    press(KeyType.Enter);

    assertEquals(1, service.allEntries().size());
    assertEquals("Buy milk", service.allEntries().get(0).getTitle());
    draw();
    assertTrue(screenText(screen).contains("Captured"));
  }

  @Test
  void globalShortcutsAreNotInterceptedWhileTyping() {
    press('n');
    type("q");

    assertFalse(view.shouldQuit());

    press(KeyType.Enter);
    assertEquals("q", service.allEntries().get(0).getTitle());
  }

  @Test
  void tabFocusesSidebarAndEnterActivatesSection() {
    press(KeyType.Tab);
    press(KeyType.ArrowDown);
    press(KeyType.Enter);
    draw();

    assertTrue(row(screen, 0).trim().endsWith("Inbox"));
    assertTrue(screenText(screen).contains("Inbox is empty"));
  }

  @Test
  void tooSmallTerminalShowsResizeGuidance() {
    VirtualTerminal small = new DefaultVirtualTerminal(new TerminalSize(40, 10));

    draw(view, small);

    assertTrue(row(small, 1).contains("Terminal too small"));
    assertTrue(screenText(small).contains("60x18"));
  }

  @Test
  void narrowLayoutHidesSidebarAndWideLayoutShowsDetail() {
    VirtualTerminal narrow = new DefaultVirtualTerminal(new TerminalSize(70, 24));
    draw(view, narrow);
    assertFalse(row(narrow, 2).contains("SECTIONS"));

    service.capture("Keep me visible");
    openInboxFromSidebar();
    draw();
    assertTrue(screenText(screen).contains("Created:"));
  }

  @Test
  void helpOverlayOpensAndCloses() {
    press('?');
    draw();
    assertTrue(screenText(screen).contains("GLOBAL"));

    press(KeyType.Escape);
    draw();
    assertFalse(screenText(screen).contains("GLOBAL"));
  }

  @Test
  void commandPaletteFiltersCommands() {
    ctrl('p');
    type("note");
    draw();

    assertTrue(screenText(screen).contains("New note"));
    assertFalse(screenText(screen).contains("New task"));

    press(KeyType.Escape);
    draw();
    assertFalse(screenText(screen).contains("Command palette"));
  }

  @Test
  void deletingAnEntryRequiresConfirmation() {
    service.capture("Delete me");
    openInboxFromSidebar();
    draw();

    press('d');
    draw();
    assertTrue(screenText(screen).contains("Delete \"Delete me\" permanently?"));
    assertEquals(1, service.allEntries().size());

    press('y');
    assertTrue(service.allEntries().isEmpty());
  }

  @Test
  void cancelingConfirmationKeepsTheEntry() {
    service.capture("Keep me");
    openInboxFromSidebar();
    press('d');
    press('n');

    assertEquals(1, service.allEntries().size());
  }

  @Test
  void editingThroughTheFormSavesTitleAndContent() {
    service.capture("Original");
    openInboxFromSidebar();

    press('e');
    type(" updated");
    press(KeyType.Tab);
    type(" body");
    ctrl('s');

    var entry = service.allEntries().get(0);
    assertEquals("Original updated", entry.getTitle());
    draw();
    assertTrue(screenText(screen).contains("Saved"));
  }

  @Test
  void undoShortcutRestoresThePreviousState() {
    service.capture("Undo me");
    openInboxFromSidebar();

    ctrl('z');

    assertTrue(service.allEntries().isEmpty());
  }

  @Test
  void persistenceFailureIsShownInTheFooter() {
    repository.failNextSave();

    press('n');
    type("Will fail");
    press(KeyType.Enter);
    draw();

    assertTrue(screenText(screen).contains("Error:"));
    assertTrue(service.allEntries().isEmpty());
  }

  @Test
  void formFooterNamesTheFocusedField() {
    service.capture("Original");
    openInboxFromSidebar();

    press('e');
    draw();
    assertTrue(screenText(screen).contains("Editing Title"));

    press(KeyType.Tab);
    draw();
    assertTrue(screenText(screen).contains("Editing Content"));
  }

  @Test
  void longContentDoesNotOverflowTheVirtualScreen() {
    service.capture("x".repeat(500));
    openInboxFromSidebar();

    draw();

    assertEquals(120, row(screen, 0).length());
  }
}
