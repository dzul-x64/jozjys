package dev.jozjyx.infrastructure.persistence;

import dev.jozjyx.domain.exception.DomainException;
import dev.jozjyx.domain.model.Workspace;
import dev.jozjyx.domain.repository.WorkspaceRepository;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Workspace storage backed by one versioned binary file.
 *
 * <p>Writes are atomic: the new snapshot is fully written and synced to a temporary file, the
 * previous snapshot is preserved as {@code workspace.bak}, and only then is the temporary file
 * moved over the active file. A failed write therefore leaves the previous state readable.
 */
public final class BinaryWorkspaceRepository implements WorkspaceRepository {

  public static final String DATA_FILE_NAME = "workspace.dat";
  public static final String BACKUP_FILE_NAME = "workspace.bak";
  public static final String TEMP_FILE_NAME = "workspace.tmp";

  private static final Logger LOGGER = Logger.getLogger(BinaryWorkspaceRepository.class.getName());

  private final Path directory;
  private final WorkspaceCodec codec = new WorkspaceCodec();

  public BinaryWorkspaceRepository(Path directory) {
    this.directory = Objects.requireNonNull(directory, "directory").toAbsolutePath();
  }

  public Path directory() {
    return directory;
  }

  public Path dataFile() {
    return directory.resolve(DATA_FILE_NAME);
  }

  public Path backupFile() {
    return directory.resolve(BACKUP_FILE_NAME);
  }

  @Override
  public boolean exists() {
    return Files.exists(dataFile());
  }

  @Override
  public Workspace load() {
    Path file = dataFile();
    if (!Files.exists(file)) {
      return new Workspace();
    }
    try {
      if (Files.size(file) > WorkspaceCodec.MAX_PAYLOAD_BYTES + Integer.BYTES * 4L) {
        throw new CorruptedWorkspaceException("Workspace file is larger than the supported size");
      }
      Workspace workspace = codec.decode(Files.readAllBytes(file));
      workspace.validate();
      return workspace;
    } catch (IOException e) {
      throw new PersistenceException("Cannot read workspace file " + file, e);
    } catch (DomainException e) {
      throw new CorruptedWorkspaceException("Stored workspace violates invariants", e);
    }
  }

  @Override
  public void save(Workspace workspace) {
    Objects.requireNonNull(workspace, "workspace");
    try {
      workspace.validate();
      byte[] data = codec.encode(workspace);
      codec.decode(data);
      Files.createDirectories(directory);
      Path temp = directory.resolve(TEMP_FILE_NAME);
      writeAndSync(temp, data);
      Path dataFile = dataFile();
      if (Files.exists(dataFile)) {
        Files.copy(dataFile, backupFile(), StandardCopyOption.REPLACE_EXISTING);
      }
      atomicReplace(temp, dataFile);
      syncDirectory();
    } catch (IOException e) {
      throw new PersistenceException("Failed to save workspace in " + directory, e);
    } catch (DomainException e) {
      throw new PersistenceException(
          "Refusing to persist an invalid workspace: " + e.getMessage(), e);
    }
  }

  /**
   * Explicit recovery: validates the backup snapshot and promotes it to the active file. Never runs
   * automatically, so a damaged active file is not silently replaced.
   */
  public Workspace recoverFromBackup() {
    Path backup = backupFile();
    if (!Files.exists(backup)) {
      throw new CorruptedWorkspaceException("No backup snapshot is available for recovery");
    }
    try {
      Workspace workspace = codec.decode(Files.readAllBytes(backup));
      workspace.validate();
      Files.createDirectories(directory);
      Path temp = directory.resolve(TEMP_FILE_NAME);
      writeAndSync(temp, codec.encode(workspace));
      atomicReplace(temp, dataFile());
      syncDirectory();
      return workspace;
    } catch (IOException e) {
      throw new PersistenceException("Failed to recover workspace from backup", e);
    } catch (DomainException e) {
      throw new CorruptedWorkspaceException("Backup snapshot violates invariants", e);
    }
  }

  /** Reads and validates a workspace exported in the binary format. */
  public Workspace readFrom(Path source) {
    Objects.requireNonNull(source, "source");
    try {
      Workspace workspace = codec.decode(Files.readAllBytes(source));
      workspace.validate();
      return workspace;
    } catch (IOException e) {
      throw new PersistenceException("Cannot read workspace export " + source, e);
    } catch (DomainException e) {
      throw new CorruptedWorkspaceException("Exported workspace violates invariants", e);
    }
  }

  /** Writes the workspace in the binary format to an arbitrary path, atomically. */
  public void writeTo(Path target, Workspace workspace) {
    Objects.requireNonNull(target, "target");
    Objects.requireNonNull(workspace, "workspace");
    try {
      workspace.validate();
      byte[] data = codec.encode(workspace);
      codec.decode(data);
      Path absolute = target.toAbsolutePath();
      Path parent = absolute.getParent();
      if (parent != null) {
        Files.createDirectories(parent);
      }
      Path temp = absolute.resolveSibling(absolute.getFileName() + ".tmp");
      writeAndSync(temp, data);
      atomicReplace(temp, absolute);
    } catch (IOException e) {
      throw new PersistenceException("Cannot write workspace export to " + target, e);
    } catch (DomainException e) {
      throw new PersistenceException("Refusing to export an invalid workspace", e);
    }
  }

  /** Writes a human-readable Markdown export. */
  public void writeMarkdownTo(Path target, Workspace workspace) {
    Objects.requireNonNull(target, "target");
    Objects.requireNonNull(workspace, "workspace");
    try {
      Path absolute = target.toAbsolutePath();
      Path parent = absolute.getParent();
      if (parent != null) {
        Files.createDirectories(parent);
      }
      Files.writeString(
          absolute,
          MarkdownExporter.render(workspace),
          StandardCharsets.UTF_8,
          StandardOpenOption.CREATE,
          StandardOpenOption.TRUNCATE_EXISTING,
          StandardOpenOption.WRITE);
    } catch (IOException e) {
      throw new PersistenceException("Cannot write Markdown export to " + target, e);
    }
  }

  /** Writes the isolated educational Java Serialization snapshot. */
  public void writeSerializedSnapshotTo(Path target, Workspace workspace) {
    Objects.requireNonNull(target, "target");
    Objects.requireNonNull(workspace, "workspace");
    try {
      Path absolute = target.toAbsolutePath();
      Path parent = absolute.getParent();
      if (parent != null) {
        Files.createDirectories(parent);
      }
      new SnapshotSerializer().write(workspace, absolute);
    } catch (IOException e) {
      throw new PersistenceException("Cannot write serialization snapshot to " + target, e);
    }
  }

  private static void writeAndSync(Path file, byte[] data) throws IOException {
    try (FileChannel channel =
        FileChannel.open(
            file,
            StandardOpenOption.CREATE,
            StandardOpenOption.TRUNCATE_EXISTING,
            StandardOpenOption.WRITE)) {
      ByteBuffer buffer = ByteBuffer.wrap(data);
      while (buffer.hasRemaining()) {
        channel.write(buffer);
      }
      channel.force(true);
    }
  }

  private static void atomicReplace(Path temp, Path target) throws IOException {
    try {
      Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    } catch (AtomicMoveNotSupportedException e) {
      LOGGER.log(Level.FINE, "Atomic move unsupported, falling back to a regular move", e);
      Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
    }
  }

  private void syncDirectory() {
    try (FileChannel channel = FileChannel.open(directory, StandardOpenOption.READ)) {
      channel.force(true);
    } catch (IOException e) {
      // Some platforms do not allow syncing a directory; the file itself is already synced.
      LOGGER.log(Level.FINE, "Directory sync not supported for " + directory, e);
    }
  }
}
