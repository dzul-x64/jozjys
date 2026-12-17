# Jozjyx — User Guide

## Requirements

- JDK 21 or newer.
- A terminal of at least 60 columns x 18 rows (80 columns enables the sidebar, 120
  columns adds the detail pane).

## Build and run

```sh
mvn verify
java -jar target/jozjyx-1.0.0.jar
```

Command-line options:

```text
--data-dir <path>   Use a specific data directory
--recover           Restore the workspace from the last backup snapshot
--export <path>     Export the workspace in the binary format and exit
--export-md <path>  Export the workspace as Markdown and exit
--import <path>     Replace the workspace with an exported file and exit
--snapshot <path>   Write the isolated Java Serialization snapshot and exit
-h, --help          Show help
```

The data directory defaults to `$JOZJYX_DATA_DIR`, or the platform location:
`%APPDATA%\jozjyx` (Windows), `~/Library/Application Support/jozjyx`
(macOS), `$XDG_DATA_HOME/jozjyx` or `~/.local/share/jozjyx` (Linux).

## Screen layout

```text
 Jozjyx                                             Inbox
 -------------------------------------------------------------
 SECTIONS        | Inbox (2)
   Overview      | > [in] Call the dentist
 > Inbox (2)     |   [ ] Write report  due 2026-05-01
   Tasks (1)     |   [N] Java notes
   Knowledge     |
   Collections   |
   Archive       |
 -------------------------------------------------------------
 N Capture  / Search  Enter Open  E Edit  A Archive ... Q Quit
```

The header shows the current section, the sidebar lists sections and collections, the
content area shows a list (plus a detail pane on wide terminals), and the footer shows
contextual shortcuts and the latest status or error message.

## Keyboard reference

Global (normal mode):

| Key | Action |
|---|---|
| Tab / Shift+Tab | Move focus between sidebar and content |
| Arrow keys | Navigate |
| Enter | Open / confirm |
| Esc | Cancel, clear collection filter, clear message |
| N | Quick capture to inbox |
| / | Global search |
| E | Edit selected entry |
| A | Archive selected entry |
| D | Delete selected entry (asks for confirmation) |
| C | Convert selected entry to another type |
| M | Manage collections of the selected entry |
| L | Link / unlink the selected entry |
| T | Add a tag |
| Ctrl+Z | Undo the last change |
| Ctrl+P | Command palette |
| ? | Help |
| Q | Quit |

Tasks section:

| Key | Action |
|---|---|
| Space | Complete / reopen |
| S | Start (in progress) |
| P | Cycle priority |
| D | Set or clear the deadline (`YYYY-MM-DD`) |

Collections section:

| Key | Action |
|---|---|
| N | New collection |
| R | Rename selected collection |
| D | Delete selected collection (entries are kept) |

Archive section: `R` restores the selected entry.

Editors: `Ctrl+S` saves a form, `Tab`/`Shift+Tab` moves between fields, `Esc` cancels.
In text prompts, `Enter` submits and `Esc` cancels.

## Common workflows

### Capture something quickly

Press `N`, type the text, press `Enter`. The item lands in the Inbox with no required
classification. Later open the Inbox and press `C` to convert it into a task, note, idea or
reference. Conversion keeps the identity, tags, collections and links; anything without a
native field in the target type is carried into the body and reported.

### Manage a task

Create one from the palette (`Ctrl+P` → New task) or convert an inbox item. In Tasks use
`P` for priority, `D` for a deadline, `Space` to complete or reopen, and `S` to start.
Overdue tasks are marked `!` and listed on the Overview.

### Organize with collections

Press `N` in Collections (or choose "New collection..." from `M` on an entry). Collections
are labels, not directories: an entry can be in several, and deleting a collection never
deletes entries. Select a collection in the sidebar to see its entries.

### Find things

`/` searches title, content and tags globally. `Ctrl+P` opens the command palette, which
filters as you type. Links (`L`) connect related entries in both directions.

### Recover from mistakes

`Ctrl+Z` undoes the last change (up to 50). `A` archives instead of deleting; restore from
Archive with `R`. Permanent deletion always asks for confirmation.

## Data, backup and recovery

The data directory contains:

- `workspace.dat` — current workspace;
- `workspace.bak` — previous snapshot, updated on every save;
- `workspace.lock` — prevents two instances from writing at once;
- `workspace.before-import.bak` — workspace replaced by the last import;
- `logs/` — diagnostic logs.

If the workspace is corrupted, the application refuses to start and suggests `--recover`.
Run `java -jar jozjyx-1.0.0.jar --recover` to promote the validated backup. Recovery
is never automatic.

## Interoperability

- `--export activity.dat` writes the versioned binary workspace.
- `--export-md notes.md` writes a human-readable Markdown summary.
- `--import activity.dat` validates the file, saves the current workspace to
  `workspace.before-import.bak`, and replaces it.
- `--snapshot snap.ser` writes the isolated educational Java Serialization snapshot;
  reading it back is covered by tests and guarded by an allow-list filter.

## Troubleshooting

| Symptom | Cause / fix |
|---|---|
| "Another Jozjyx instance is already running" | Close the other instance; the lock is released when it exits |
| "Workspace data is damaged" | Run with `--recover` to restore the backup |
| "Terminal too small" | Resize to at least 60x18 |
| Colors look odd | Everything is still readable: selection uses `>` and brackets, states use `[ ]`, `[~]`, `[x]`, `!` |
| No log file | Logging needs a writable data directory; the app still runs |

## Known limitations

- Undo history is in-memory and does not survive a restart.
- Esc cancels an editor without keeping a draft.
- Import replaces instead of merging (the previous workspace is backed up).
- Full XPRAX RC3 conformance was not audited; the interaction contract is the one in the
  project directive.
