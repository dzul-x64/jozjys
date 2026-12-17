# Jozjyx

Jozjyx is a local-first, keyboard-first personal information and task manager for people who
work in a terminal: capture anything without classifying it first, then turn it into tasks,
notes, ideas or references, and keep everything on your own machine. It provides an inbox,
tasks with priorities and deadlines, knowledge entries, collections, tags, cross-links,
global search, a command palette, bounded undo, archive/restore and atomic local
persistence.

## Install and run

**Prerequisites:** JDK 21+ and a terminal of at least 60x18 cells (80 columns shows the
sidebar, 120 columns adds the detail pane). Maven 3.9+ is needed only to build.

1. Build and verify the project:
   ```sh
   mvn verify
   ```
2. Run the application:
   ```sh
   java -jar target/jozjyx-1.0.0.jar
   ```
3. **Expected result:** the Jozjyx screen opens on the Overview. Press `N`, type a
   sentence and press `Enter` to capture your first inbox entry, then press `Q` to quit.

Useful variants:

```sh
java -jar target/jozjyx-1.0.0.jar --data-dir ~/jozjyx-data
java -jar target/jozjyx-1.0.0.jar --export-md notes.md
java -jar target/jozjyx-1.0.0.jar --help
```

Data lives in the platform data directory by default (`$JOZJYX_DATA_DIR` overrides it).

## Limitations

- Full XPRAX RC3 conformance was not audited; the interaction contract follows the project
  directive.
- Undo history is in-memory (at most 50 steps) and does not survive a restart.
- Import replaces the workspace after backing it up; it does not merge.
- No cloud synchronization, accounts, collaboration or plugins by design.

## Documentation and policies

- [User guide](docs/user-guide.md) — shortcuts, workflows, data and recovery.
- [Architecture](docs/architecture.md) — layers, persistence protocol, error handling.
- [Blueprint](docs/blueprint.md) — canonical design decisions and assumptions.
- [License](LICENSE) — MIT, Copyright (c) 2026 Dzulkifli Anwar.
