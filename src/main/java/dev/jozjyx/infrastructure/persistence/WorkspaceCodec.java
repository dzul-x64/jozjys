package dev.jozjyx.infrastructure.persistence;

import dev.jozjyx.domain.exception.DomainException;
import dev.jozjyx.domain.model.Entry;
import dev.jozjyx.domain.model.EntryCollection;
import dev.jozjyx.domain.model.EntryId;
import dev.jozjyx.domain.model.EntryLink;
import dev.jozjyx.domain.model.EntryStatus;
import dev.jozjyx.domain.model.EntryType;
import dev.jozjyx.domain.model.Idea;
import dev.jozjyx.domain.model.InboxEntry;
import dev.jozjyx.domain.model.Note;
import dev.jozjyx.domain.model.Priority;
import dev.jozjyx.domain.model.Reference;
import dev.jozjyx.domain.model.Task;
import dev.jozjyx.domain.model.TaskStatus;
import dev.jozjyx.domain.model.Workspace;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.zip.CRC32;

/**
 * Deterministic binary encoding of a complete workspace.
 *
 * <p>File layout: magic identifier, schema version, payload length, payload, CRC-32 of the payload.
 * The payload contains entry records, collection records and relationship records. Decoding is
 * defensive: every count and string length is bounded, UTF-8 is validated, and the resulting
 * workspace must satisfy aggregate invariants.
 */
public final class WorkspaceCodec {

  /** "PHUB" in ASCII. */
  static final int MAGIC = 0x50485542;

  public static final int CURRENT_VERSION = 1;
  static final int MAX_PAYLOAD_BYTES = 64 * 1024 * 1024;
  static final int MAX_ENTRIES = 100_000;
  static final int MAX_COLLECTIONS = 10_000;
  static final int MAX_LINKS = 1_000_000;
  static final int MAX_STRING_BYTES = 1_000_000;
  static final int MAX_TAGS = 1_000;
  static final int MAX_COLLECTIONS_PER_ENTRY = 10_000;

  private static final int HEADER_BYTES = Integer.BYTES * 3;
  private static final int CHECKSUM_BYTES = Integer.BYTES;

  public byte[] encode(Workspace workspace) {
    Objects.requireNonNull(workspace, "workspace");
    byte[] payload = encodePayload(workspace);
    if (payload.length > MAX_PAYLOAD_BYTES) {
      throw new PersistenceException("Workspace exceeds the maximum supported size");
    }
    ByteBuffer buffer = ByteBuffer.allocate(HEADER_BYTES + payload.length + CHECKSUM_BYTES);
    buffer.putInt(MAGIC);
    buffer.putInt(CURRENT_VERSION);
    buffer.putInt(payload.length);
    buffer.put(payload);
    buffer.putInt(checksum(payload));
    return buffer.array();
  }

  public Workspace decode(byte[] data) {
    Objects.requireNonNull(data, "data");
    if (data.length < HEADER_BYTES + CHECKSUM_BYTES) {
      throw new CorruptedWorkspaceException("Workspace file is too short");
    }
    ByteBuffer buffer = ByteBuffer.wrap(data);
    int magic = buffer.getInt();
    if (magic != MAGIC) {
      throw new CorruptedWorkspaceException("Invalid workspace magic identifier");
    }
    int version = buffer.getInt();
    if (version != CURRENT_VERSION) {
      throw new UnsupportedSchemaVersionException(
          "Unsupported workspace schema version "
              + version
              + " (this build supports "
              + CURRENT_VERSION
              + ")");
    }
    int payloadLength = buffer.getInt();
    if (payloadLength < 0 || payloadLength > MAX_PAYLOAD_BYTES) {
      throw new CorruptedWorkspaceException("Invalid payload length: " + payloadLength);
    }
    if (buffer.remaining() != payloadLength + CHECKSUM_BYTES) {
      throw new CorruptedWorkspaceException("Workspace file length does not match its header");
    }
    byte[] payload = new byte[payloadLength];
    buffer.get(payload);
    int expectedChecksum = buffer.getInt();
    if (checksum(payload) != expectedChecksum) {
      throw new CorruptedWorkspaceException("Workspace checksum mismatch");
    }
    return decodePayload(payload);
  }

  // ---------------------------------------------------------------- encoding

  private static byte[] encodePayload(Workspace workspace) {
    try (ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes)) {
      List<Entry> entries = workspace.findAll();
      requireBound(entries.size(), MAX_ENTRIES, "entries");
      out.writeInt(entries.size());
      for (Entry entry : entries) {
        writeEntry(out, entry);
      }

      List<EntryCollection> collections = workspace.collections();
      requireBound(collections.size(), MAX_COLLECTIONS, "collections");
      out.writeInt(collections.size());
      for (EntryCollection collection : collections) {
        writeCollection(out, collection);
      }

      List<EntryLink> links = workspace.links();
      requireBound(links.size(), MAX_LINKS, "links");
      out.writeInt(links.size());
      for (EntryLink link : links) {
        writeUuid(out, link.first().value());
        writeUuid(out, link.second().value());
      }

      out.flush();
      return bytes.toByteArray();
    } catch (IOException e) {
      // ByteArrayOutputStream never performs real I/O; treat the impossible case as a bug.
      throw new PersistenceException("Unexpected failure while encoding workspace", e);
    }
  }

  private static void writeEntry(DataOutputStream out, Entry entry) throws IOException {
    writeString(out, entry.type().name());
    writeUuid(out, entry.getId().value());
    writeString(out, entry.getTitle());
    writeInstant(out, entry.getCreatedAt());
    writeInstant(out, entry.getModifiedAt());
    writeString(out, entry.getStatus().name());

    out.writeInt(entry.getTags().size());
    for (String tag : entry.getTags()) {
      writeString(out, tag);
    }
    out.writeInt(entry.getCollectionIds().size());
    for (UUID collectionId : entry.getCollectionIds()) {
      writeUuid(out, collectionId);
    }

    switch (entry) {
      case InboxEntry inbox -> writeString(out, inbox.getContent());
      case Task task -> {
        writeString(out, task.getDescription());
        writeString(out, task.getPriority().name());
        out.writeBoolean(task.getDeadline() != null);
        if (task.getDeadline() != null) {
          out.writeLong(task.getDeadline().toEpochDay());
        }
        writeString(out, task.getTaskStatus().name());
      }
      case Note note -> writeString(out, note.getContent());
      case Idea idea -> {
        writeString(out, idea.getContent());
        writeString(out, idea.getSupportingInfo());
      }
      case Reference reference -> {
        writeString(out, reference.getUri());
        writeString(out, reference.getContent());
      }
      default -> throw new PersistenceException("Unsupported entry type: " + entry.getClass());
    }
  }

  private static void writeCollection(DataOutputStream out, EntryCollection collection)
      throws IOException {
    writeUuid(out, collection.getId());
    writeString(out, collection.getName());
    writeInstant(out, collection.getCreatedAt());
    writeInstant(out, collection.getModifiedAt());
  }

  private static void writeUuid(DataOutputStream out, UUID uuid) throws IOException {
    out.writeLong(uuid.getMostSignificantBits());
    out.writeLong(uuid.getLeastSignificantBits());
  }

  private static void writeInstant(DataOutputStream out, Instant instant) throws IOException {
    out.writeLong(instant.getEpochSecond());
    out.writeInt(instant.getNano());
  }

  private static void writeString(DataOutputStream out, String value) throws IOException {
    byte[] bytes = Objects.requireNonNull(value, "value").getBytes(StandardCharsets.UTF_8);
    if (bytes.length > MAX_STRING_BYTES) {
      throw new PersistenceException("Text exceeds the maximum stored length");
    }
    out.writeInt(bytes.length);
    out.write(bytes);
  }

  private static void requireBound(int value, int maximum, String what) {
    if (value > maximum) {
      throw new PersistenceException(
          "Too many " + what + ": " + value + " (maximum " + maximum + ")");
    }
  }

  private static int checksum(byte[] payload) {
    CRC32 crc = new CRC32();
    crc.update(payload);
    return (int) crc.getValue();
  }

  // ---------------------------------------------------------------- decoding

  private static Workspace decodePayload(byte[] payload) {
    try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload))) {
      Workspace workspace = new Workspace();
      Set<EntryId> entryIds = new HashSet<>();
      List<Entry> entries = new ArrayList<>();
      int entryCount = readCount(in, MAX_ENTRIES, "entry");
      for (int index = 0; index < entryCount; index++) {
        Entry entry = readEntry(in);
        if (!entryIds.add(entry.getId())) {
          throw new CorruptedWorkspaceException("Duplicate entry identifier: " + entry.getId());
        }
        workspace.save(entry);
        entries.add(entry);
      }

      Set<UUID> collectionIds = new HashSet<>();
      int collectionCount = readCount(in, MAX_COLLECTIONS, "collection");
      for (int index = 0; index < collectionCount; index++) {
        EntryCollection collection = readCollection(in);
        if (!collectionIds.add(collection.getId())) {
          throw new CorruptedWorkspaceException(
              "Duplicate collection identifier: " + collection.getId());
        }
        workspace.addCollection(collection);
      }

      int linkCount = readCount(in, MAX_LINKS, "link");
      Set<EntryLink> seenLinks = new HashSet<>();
      Map<EntryId, Set<EntryId>> adjacency = new HashMap<>();
      for (int index = 0; index < linkCount; index++) {
        EntryLink link = new EntryLink(new EntryId(readUuid(in)), new EntryId(readUuid(in)));
        if (!seenLinks.add(link)) {
          throw new CorruptedWorkspaceException("Duplicate relationship record");
        }
        adjacency.computeIfAbsent(link.first(), key -> new LinkedHashSet<>()).add(link.second());
        adjacency.computeIfAbsent(link.second(), key -> new LinkedHashSet<>()).add(link.first());
      }

      if (in.available() != 0) {
        throw new CorruptedWorkspaceException("Unexpected trailing data in workspace payload");
      }

      for (Entry entry : entries) {
        entry.rehydrate(
            new LinkedHashSet<>(entry.getTags()),
            new LinkedHashSet<>(entry.getCollectionIds()),
            adjacency.getOrDefault(entry.getId(), Set.of()),
            entry.getStatus());
      }
      workspace.validate();
      return workspace;
    } catch (EOFException e) {
      throw new CorruptedWorkspaceException("Workspace data ends unexpectedly", e);
    } catch (IOException e) {
      throw new CorruptedWorkspaceException("Malformed workspace payload: " + e.getMessage(), e);
    } catch (DomainException e) {
      throw new CorruptedWorkspaceException("Invalid workspace data: " + e.getMessage(), e);
    }
  }

  private static Entry readEntry(DataInputStream in) throws IOException {
    EntryType type = readEnum(in, EntryType.class);
    EntryId id = new EntryId(readUuid(in));
    String title = readString(in);
    Instant createdAt = readInstant(in);
    Instant modifiedAt = readInstant(in);
    EntryStatus status = readEnum(in, EntryStatus.class);

    int tagCount = readCount(in, MAX_TAGS, "tag");
    Set<String> tags = new LinkedHashSet<>();
    for (int index = 0; index < tagCount; index++) {
      tags.add(readString(in));
    }
    int collectionCount = readCount(in, MAX_COLLECTIONS_PER_ENTRY, "collection membership");
    Set<UUID> collections = new LinkedHashSet<>();
    for (int index = 0; index < collectionCount; index++) {
      collections.add(readUuid(in));
    }

    Entry entry =
        switch (type) {
          case INBOX -> new InboxEntry(id, title, readString(in), createdAt, modifiedAt);
          case TASK ->
              new Task(
                  id,
                  title,
                  readString(in),
                  readEnum(in, Priority.class),
                  readOptionalDate(in),
                  readEnum(in, TaskStatus.class),
                  createdAt,
                  modifiedAt);
          case NOTE -> new Note(id, title, readString(in), createdAt, modifiedAt);
          case IDEA -> new Idea(id, title, readString(in), readString(in), createdAt, modifiedAt);
          case REFERENCE ->
              new Reference(id, title, readString(in), readString(in), createdAt, modifiedAt);
        };
    entry.rehydrate(tags, collections, Set.of(), status);
    return entry;
  }

  private static EntryCollection readCollection(DataInputStream in) throws IOException {
    UUID id = readUuid(in);
    String name = readString(in);
    Instant createdAt = readInstant(in);
    Instant modifiedAt = readInstant(in);
    return new EntryCollection(id, name, createdAt, modifiedAt);
  }

  private static LocalDate readOptionalDate(DataInputStream in) throws IOException {
    return in.readBoolean() ? LocalDate.ofEpochDay(in.readLong()) : null;
  }

  private static UUID readUuid(DataInputStream in) throws IOException {
    return new UUID(in.readLong(), in.readLong());
  }

  private static Instant readInstant(DataInputStream in) throws IOException {
    long seconds = in.readLong();
    int nanos = in.readInt();
    if (nanos < 0 || nanos > 999_999_999) {
      throw new CorruptedWorkspaceException("Invalid timestamp precision: " + nanos);
    }
    try {
      return Instant.ofEpochSecond(seconds, nanos);
    } catch (RuntimeException e) {
      throw new CorruptedWorkspaceException("Timestamp out of range", e);
    }
  }

  private static String readString(DataInputStream in) throws IOException {
    int length = in.readInt();
    if (length < 0 || length > MAX_STRING_BYTES) {
      throw new CorruptedWorkspaceException("Invalid string length: " + length);
    }
    byte[] bytes = new byte[length];
    in.readFully(bytes);
    try {
      return StandardCharsets.UTF_8
          .newDecoder()
          .onMalformedInput(CodingErrorAction.REPORT)
          .onUnmappableCharacter(CodingErrorAction.REPORT)
          .decode(ByteBuffer.wrap(bytes))
          .toString();
    } catch (CharacterCodingException e) {
      throw new CorruptedWorkspaceException("Invalid UTF-8 text in workspace", e);
    }
  }

  private static int readCount(DataInputStream in, int maximum, String what) throws IOException {
    int count = in.readInt();
    if (count < 0 || count > maximum) {
      throw new CorruptedWorkspaceException("Invalid " + what + " count: " + count);
    }
    return count;
  }

  private static <E extends Enum<E>> E readEnum(DataInputStream in, Class<E> type)
      throws IOException {
    String name = readString(in);
    try {
      return Enum.valueOf(type, name);
    } catch (IllegalArgumentException e) {
      throw new CorruptedWorkspaceException(
          "Unknown " + type.getSimpleName() + " value: " + name, e);
    }
  }
}
