# Jozjyx — Architecture

## 1. Style

A lightweight modular monolith with four layers and one composition root:

```text
Presentation ──> Application ──> Domain
                       ^            ^
                       |            |
          Infrastructure (implements ports)
                       |
                      Main
```

| Layer | Package | Depends on | Must not depend on |
|---|---|---|---|
| Domain | `dev.jozjyx.domain` | JDK only | Lanterna, persistence implementations, application, presentation |
| Application | `dev.jozjyx.application` | Domain | Presentation, concrete persistence |
| Infrastructure | `dev.jozjyx.infrastructure` | Domain | Presentation |
| Presentation | `dev.jozjyx.presentation` | Application, Domain, Lanterna | Persistence implementations |
| Composition root | `dev.jozjyx.Main` | All layers | — |

There are no DI frameworks, event buses, microservices or speculative layers.

## 2. Domain

- `Entry` (abstract) owns identity (`EntryId`), title, creation/modification timestamps,
  tags, collection ids, link ids and lifecycle `EntryStatus`. Concrete subclasses:
  `InboxEntry`, `Task`, and `KnowledgeEntry` (`Note`, `Idea`, `Reference`).
- `Task` owns priority, optional deadline and a `TaskStatus` state machine
  (`PENDING → IN_PROGRESS/COMPLETED`, `IN_PROGRESS → COMPLETED/PENDING`,
  `COMPLETED → PENDING`). Overdue is derived: open task with a past deadline.
- `Workspace` is the aggregate and implements `EntryRepository`. It owns the entry and
  collection maps, maintains symmetric links, and enforces aggregate invariants through
  `validate()`.
- `SearchQuery` is an immutable filter (text, type, collection, tag, archived) using
  streams and lambdas.
- Repository ports: generic `Repository<T, ID>`, specialized `EntryRepository` and
  `WorkspaceRepository` (persistence boundary).
- `EntryConverter` performs type conversion, preserving identity and relationships and
  reporting anything that had to be carried into the body.
- Domain errors: `DomainException` with `ValidationException`,
  `EntryNotFoundException`, `CollectionNotFoundException`, `RelationshipException`.

## 3. Application

`JozjyxService` is the use-case facade. Every mutation runs through:

1. `Workspace before = workspace.copy()` (memento).
2. Apply the domain change.
3. `repository.save(workspace)`; the binary repository validates, encodes and atomically
   replaces the file.
4. On success, push `before` into the bounded `UndoManager` (50 entries).
5. On any failure, restore `before` and rethrow; the undo history is untouched.

Undo pops a memento, persists it first, and only then swaps it into memory. If persistence
of the undo fails, the current state is pushed back so the operation remains retryable.

`Overview` is a derived record (inbox, open tasks, overdue, upcoming deadlines, recent
entries, collections); nothing is stored.

## 4. Persistence

### 4.1 File format

```text
int    magic           0x50485542 ("PHUB")
int    schemaVersion   currently 1
int    payloadLength
byte[] payload
int    CRC-32 of payload
```

Payload, written with `DataOutputStream`:

1. entry count, then per entry: type name, UUID, title, created/modified instants
   (epoch second + nano), status name, tags, collection UUIDs, subtype fields;
2. collection count, then per collection: UUID, name, timestamps;
3. relationship count, then per link: two UUIDs in canonical order.

`WorkspaceCodec.decode` bounds every count (100k entries, 10k collections, 1M links,
1k tags, 1MB per string) and the payload size (64MB), validates UTF-8 strictly, rejects
unknown enum values, duplicate ids/links, trailing bytes, bad magic, unsupported versions
and checksum mismatches. Domain invariants are validated after decoding.

### 4.2 Durable write

`BinaryWorkspaceRepository.save`:

1. `workspace.validate()`;
2. encode, then decode the exact bytes again (validate before replacing active state);
3. write `workspace.tmp` and `force(true)`;
4. copy the current `workspace.dat` to `workspace.bak` (previous valid snapshot);
5. atomic move `workspace.tmp` → `workspace.dat` (fallback when the filesystem has no
   atomic move);
6. best-effort directory sync.

A failure at any step leaves the previous `workspace.dat` readable. Load rejects oversized,
truncated or corrupted files instead of silently starting empty.

### 4.3 Recovery and concurrency

- `--recover` promotes a validated `workspace.bak`. Recovery is never automatic.
- `WorkspaceLock` holds an exclusive `FileLock` on `workspace.lock` for the application
  lifetime; a second instance gets `WorkspaceLockedException`. The same check covers two
  processes and two instances in one JVM (`OverlappingFileLockException`).

### 4.4 Serialization demonstration

`SnapshotSerializer` is the only Java Object Serialization use: a plain-value
`SnapshotPayload` (records of strings/lists) is written to an explicit file and read back
through an allow-list `ObjectInputFilter`. It never touches production state, and arbitrary
classes in a crafted stream are rejected.

## 5. Error handling

| Boundary | Behaviour |
|---|---|
| Domain | Throws specific unchecked exceptions for invalid input/state |
| Persistence | `PersistenceException` with `CorruptedWorkspaceException`, `UnsupportedSchemaVersionException`, `WorkspaceLockedException` |
| Application | Rolls back in-memory state on persistence failure; never reports success early |
| Presentation | Catches failures from user actions, logs them with `java.util.logging`, shows one-line feedback in the footer, never a stack trace |
| Main | Classifies startup failures (lock, corruption, storage, terminal, unexpected), prints guidance and a non-zero exit code |
| Terminal | `JozjyxTui` restores the terminal in a `finally` block |

## 6. Presentation

- `JozjyxTui`: Lanterna `Terminal`/`TerminalScreen` lifecycle, key loop, resize polling,
  guaranteed `stopScreen()`.
- `JozjyxView`: entire screen state and rendering via `TextGraphics`; modes `NORMAL`, `TEXT`,
  `CHOICE`, `CONFIRM`, `HELP`, `FORM`, `PALETTE`. Global shortcuts are only interpreted in
  `NORMAL`, so typing in a modal never triggers them.
- Layout: header + rule, sidebar (≥80 columns), content, footer. Content shows a list and,
  at ≥120 columns, a detail pane. Below 60x18 a resize message replaces the layout.
- `EditorBuffer` and `FormEditor` implement multiline editing and field focus without
  pulling terminal rendering into the model.
- Colour is decorative only: selection uses a `>` marker and brackets in addition to
  reverse video; overdue uses `!`; task state uses `[ ]`, `[~]`, `[x]`.

## 7. Standards application

### SES

The SES modules are proposed v0.1.0 standards without a Java profile. Applied principles:

- declared architecture and dependency direction (Architecture Standard);
- specific error types per boundary, no swallowed exceptions (Error Handling);
- comments that state intent, invariants and trade-offs, Javadoc for meaningful public
  contracts (Comment Standard);
- try-with-resources for channels, streams and locks (Resource Management);
- file-based diagnostics via `java.util.logging` (Observability);
- repository documentation set: README plus the docs in `docs/` (Repository Documentation);
- reproducible Maven build with a unified verification gate and pinned versions (Delivery).

No rule-by-rule certification is claimed.

### XPRAX

Applied from the directive's provisional contract (§8): keyboard-first navigation, stable
focus/selection distinction, contextual shortcuts, progressive disclosure, confirmation of
destructive actions, archive-first recoverability, bounded undo, adaptive layout and
immediate textual feedback. The full RC3 specification was not audited.

## 8. Deliberate trade-offs

- One full-screen view class instead of a widget tree keeps behavior testable with a
  virtual terminal and avoids a speculative UI framework.
- Workspace-level mementos make undo trivially invariant-preserving, at the cost of memory
  proportional to workspace size (bounded to 50 snapshots).
- Import replaces rather than merges: simpler, fully validated, and the previous workspace
  is preserved as a backup.
- SpotBugs exclusions (see `spotbugs-exclude.xml`): constructor validation in the abstract
  `Entry` (no finalizers exist; concrete types are final), intentional sharing of mutable
  domain entities (`EntryConverter.Result`) and live edit buffers (`FormEditor.Field`), and
  the defensively copied immutable lists of `SnapshotPayload`.

## 9. Verification evidence

`mvn verify` runs: `fmt:check`, compilation, 84 unit tests, SpotBugs (0 findings with the
documented filter), 8 integration tests and shaded-JAR packaging. Integration tests cover
round trips, restart, failed writes, corruption, backup recovery, double-instance locking,
capture-to-task workflow and interchange formats.
