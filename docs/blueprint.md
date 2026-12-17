# Jozjyx — Blueprint

Canonical design summary for the Jozjyx TUI. Decisions recorded here are the
authoritative ones; implementation details live in `docs/architecture.md`.

## 1. Mission

A local-first, keyboard-first personal information and task manager in Java: capture
anything quickly, classify later, manage tasks and knowledge, group with collections,
link related entries, search globally, and never lose data.

## 2. Authoritative references and how they were resolved

| Reference | Resolution |
|---|---|
| SES | `https://github.com/dzul-x64/software-engineering-standard` was cloned during execution. Its modules are proposed v0.1.0 standards with Rust/Python/TypeScript/Dart profiles; there is no Java profile. Principles applied; no rule-by-rule certification claimed. |
| XPRAX | Latest accessible material is the local XPRAX RC3 workspace plus the RC3 PDF. §8 of the project directive is used as the provisional interaction contract. Full RC3 conformance was not audited. |
| Java PBO materials | Not present in the workspace. The directive's concept table is the only available mapping; the coverage is treated as additional Java evidence rather than verified syllabus coverage. |

Unavailable references are not invented, and no unsupported compliance claim is made.

## 3. Technology

| Concern | Choice | Rationale |
|---|---|---|
| Language | Java 21 | Installed JDK (Semeru 21); records, pattern matching and sealed-friendly switches used where natural |
| Build | Maven 3.10 | Standard, reproducible quality gate |
| TUI | Lanterna 3.1.3 | Only application-level runtime dependency; owns terminal handling and rendering |
| Storage | Java NIO.2 + Data streams | Versioned binary workspace, atomic replacement |
| Serialization demo | Java Object Serialization | Isolated snapshot with an allow-list filter; never production state |
| Time | `java.time` | `Instant` for audit fields, `LocalDate` for deadlines |
| Logging | `java.util.logging` | File-only handler so the TUI is never corrupted |
| Testing | JUnit 5 | Unit tests (Surefire) and integration tests (Failsafe) |
| Static analysis | SpotBugs | With four documented, targeted exclusions |
| Formatting | google-java-format via `fmt-maven-plugin` | Enforced in `verify` |
| Distribution | Shaded executable JAR | `target/jozjyx-1.0.0.jar` |

No Spring, Hibernate, Jackson, Lombok, Guava or external database is used.

## 4. Functional scope

- **Overview**: derived summary of inbox, open/overdue tasks, upcoming deadlines, recent
  entries and collections. No dashboard statistics are persisted.
- **Inbox**: frictionless capture, edit, convert to task/note/idea/reference, tag,
  collections, archive, delete, search.
- **Tasks**: title, description, priority, optional deadline, pending/in-progress/completed
  status, collection membership, links, sorting, completion and reopening. Overdue is
  always derived.
- **Knowledge**: Note (text), Idea (description + supporting info, convertible to task),
  Reference (locator + description). Multiline editing, search and cross-linking.
- **Collections**: named groupings across types, multiple membership, rename/delete without
  deleting members, filtering.
- **Cross-cutting**: global search, contextual actions, command palette, quick capture,
  cross-links, type conversion, bounded undo, archive/restore, import/export.

Excluded by scope control: cloud sync, accounts, collaboration, AI, plugins, workflow
automation, session tracking, full project management, external databases, full Markdown
rendering and custom terminal rendering engines.

## 5. Domain model

```text
Entry (abstract)
├── InboxEntry
├── Task
└── KnowledgeEntry (abstract)
    ├── Note
    ├── Idea
    └── Reference

EntryCollection   EntryLink   EntryId   EntryType
EntryStatus       TaskStatus  Priority  SearchQuery
Workspace (aggregate, implements EntryRepository)
```

Invariants enforced in the model:

- Stable UUID identity; equality by identity; identity survives type conversion.
- Non-blank bounded titles; immutable creation timestamps; modification timestamps only
  advance on successful mutations.
- Tags, collection memberships and links are owned by `Entry`; links are symmetric and
  duplicate-free; collection membership uses collection UUIDs.
- Deleting a collection removes memberships but never entries; deleting an entry removes
  its links from the other side.
- Conversion preserves identity, tags, collections, links and archive state; information
  without a native target field is appended to the body and reported, never dropped.
- `Workspace.validate()` checks id/key consistency, dangling/asymmetric links, unknown
  collection memberships and duplicate collection names.

## 6. Architecture

```text
Presentation (Lanterna) ──> Application ──> Domain
                                  ^            ^
                                  |            |
                       Infrastructure (persistence implements ports)
                                  |
                                 Main (composition root)
```

- `dev.jozjyx.domain`: model, invariants, repository ports, domain exceptions.
- `dev.jozjyx.application`: `JozjyxService` use cases, transactions, undo,
  derived `Overview`.
- `dev.jozjyx.infrastructure.persistence`: binary codec, repository, lock, snapshot
  serialization, Markdown export, platform paths.
- `dev.jozjyx.presentation`: `JozjyxView` screen logic, `JozjyxTui` terminal loop,
  editor buffer, form editor, text layout.
- `Main` parses options and wires everything.

Dependency rules are enforced by review: the domain imports no Lanterna and no concrete
persistence; presentation imports no persistence implementation.

## 7. Persistence design

Single production store in the platform data directory:

```text
<data dir>/
├── workspace.dat              active snapshot
├── workspace.bak              previous valid snapshot
├── workspace.lock             exclusive instance lock
├── workspace.before-import.bak
└── logs/
```

Binary format: `magic ("PHUB") | schema version | payload length | payload | CRC-32`.
Payload: entry records (type, id, title, timestamps, status, tags, collections, subtype
fields), collection records, relationship records. Decoding bounds every count and string
length, validates UTF-8 and rejects trailing data.

Write path: validate workspace → encode → decode the exact bytes again → write and sync a
temporary file → copy the previous snapshot to `workspace.bak` → atomic move over
`workspace.dat` → sync the directory. Failure leaves the previous snapshot readable.
Explicit `--recover` promotes a validated backup; it never happens silently.

## 8. Interaction design (XPRAX provisional contract)

- Header, sidebar, content (list + detail on wide terminals), status bar.
- Adaptive: sidebar hidden below 80 columns, detail pane at 120+, resize guidance below
  60x18.
- Shortcuts: Tab/Shift+Tab focus, arrows navigate, Enter opens, Esc cancels, N capture,
  `/` search, E edit, A archive, D delete (confirmed), C convert, M collections, L link,
  T tag, Ctrl+Z undo, Ctrl+P palette, ? help, Q quit. Global shortcuts never intercept
  text input.
- Selection and focus are marked textually (`>` marker, brackets), not by color alone.
- Destructive deletion requires confirmation; archive is the default recoverable action.

## 9. Quality gates

`mvn verify` = format check + compilation + SpotBugs + unit tests + integration tests +
packaging. SpotBugs exclusions are four documented design justifications (constructor
validation of an abstract entity, intentional sharing of mutable domain entities and edit
buffers, and defensively copied snapshot lists).

## 10. Assumptions and provisional decisions

1. Java 21 is acceptable; no academic environment requiring 17 was available.
2. The working directory is the project root; artifact `dev.jozjyx:jozjyx`.
3. Import replaces the workspace after keeping the previous one as a backup file.
4. Undo history is bounded (50) and in-memory.
5. XPRAX and SES are applied at principle level, with the limits recorded above.
