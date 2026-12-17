package dev.jozjyx.infrastructure.persistence;

import dev.jozjyx.domain.model.Entry;
import dev.jozjyx.domain.model.EntryCollection;
import dev.jozjyx.domain.model.Workspace;
import java.io.IOException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Isolated educational use of Java Object Serialization: exports a read-only snapshot, never the
 * production state. Deserialization is guarded by a restrictive allow-list filter so arbitrary
 * classes in a crafted stream are rejected.
 */
public final class SnapshotSerializer {

  public static final String FORMAT = "jozjyx-snapshot";
  public static final int FORMAT_VERSION = 1;

  private static final Set<String> ALLOWED_JDK_CLASSES =
      Set.of(
          "java.util.ArrayList",
          "java.util.CollSer",
          "java.util.ImmutableCollections$List12",
          "java.util.ImmutableCollections$ListN",
          "java.lang.String",
          "java.lang.Long",
          "java.lang.Integer");

  /** One entry rendered as plain serializable values. */
  public record SnapshotEntry(String type, String title, String summary, String tags)
      implements Serializable {
    private static final long serialVersionUID = 1L;
  }

  /** The complete snapshot payload. Uses only JDK value types and its own records. */
  public record SnapshotPayload(
      String format,
      int formatVersion,
      long exportedAtEpochMilli,
      List<SnapshotEntry> entries,
      List<String> collections)
      implements Serializable {
    private static final long serialVersionUID = 1L;

    public SnapshotPayload {
      entries = List.copyOf(entries);
      collections = List.copyOf(collections);
    }
  }

  public static SnapshotPayload from(Workspace workspace) {
    List<SnapshotEntry> entries =
        workspace.findAll().stream()
            .map(SnapshotSerializer::toSnapshotEntry)
            .collect(Collectors.toCollection(ArrayList::new));
    List<String> collections =
        workspace.collections().stream()
            .map(EntryCollection::getName)
            .collect(Collectors.toCollection(ArrayList::new));
    return new SnapshotPayload(
        FORMAT, FORMAT_VERSION, System.currentTimeMillis(), entries, collections);
  }

  private static SnapshotEntry toSnapshotEntry(Entry entry) {
    return new SnapshotEntry(
        entry.type().name(), entry.getTitle(), entry.summary(), String.join(",", entry.getTags()));
  }

  public void write(Workspace workspace, Path target) throws IOException {
    try (ObjectOutputStream out =
        new ObjectOutputStream(
            Files.newOutputStream(
                target,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE))) {
      out.writeObject(from(workspace));
    }
  }

  public SnapshotPayload read(Path source) throws IOException, ClassNotFoundException {
    try (ObjectInputStream in = new ObjectInputStream(Files.newInputStream(source))) {
      in.setObjectInputFilter(filter());
      Object object = in.readObject();
      if (object instanceof SnapshotPayload payload) {
        return payload;
      }
      throw new IOException("Snapshot stream does not contain a SnapshotPayload");
    }
  }

  /** Allow-list filter used for every snapshot deserialization. */
  static ObjectInputFilter filter() {
    return info -> {
      Class<?> serialClass = info.serialClass();
      if (serialClass == null) {
        return ObjectInputFilter.Status.UNDECIDED;
      }
      if (serialClass.isArray() && serialClass.getComponentType() == Object.class) {
        // Containers such as ArrayList serialize their elements as Object[]; every element class is
        // still checked individually by this filter.
        return ObjectInputFilter.Status.ALLOWED;
      }
      Class<?> type = serialClass.isArray() ? serialClass.getComponentType() : serialClass;
      if (type.isPrimitive()) {
        return ObjectInputFilter.Status.ALLOWED;
      }
      String name = type.getName();
      if (name.equals(SnapshotPayload.class.getName())
          || name.equals(SnapshotEntry.class.getName())
          || ALLOWED_JDK_CLASSES.contains(name)) {
        return ObjectInputFilter.Status.ALLOWED;
      }
      return ObjectInputFilter.Status.REJECTED;
    };
  }
}
