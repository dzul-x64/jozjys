package dev.jozjyx.infrastructure.persistence;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Exclusive advisory lock on a data directory, held for the lifetime of the application. Prevents
 * two instances from overwriting each other's workspace.
 */
public final class WorkspaceLock implements AutoCloseable {

  private static final Logger LOGGER = Logger.getLogger(WorkspaceLock.class.getName());
  private static final String LOCK_FILE_NAME = "workspace.lock";

  private final FileChannel channel;
  private final FileLock lock;

  private WorkspaceLock(FileChannel channel, FileLock lock) {
    this.channel = channel;
    this.lock = lock;
  }

  public static WorkspaceLock acquire(Path directory) {
    Objects.requireNonNull(directory, "directory");
    FileChannel channel = null;
    try {
      Files.createDirectories(directory);
      channel =
          FileChannel.open(
              directory.resolve(LOCK_FILE_NAME),
              StandardOpenOption.CREATE,
              StandardOpenOption.WRITE);
      FileLock lock;
      try {
        lock = channel.tryLock();
      } catch (OverlappingFileLockException e) {
        lock = null;
      }
      if (lock == null) {
        throw new WorkspaceLockedException("Another Jozjyx instance is already using " + directory);
      }
      WorkspaceLock acquired = new WorkspaceLock(channel, lock);
      channel = null;
      return acquired;
    } catch (IOException e) {
      throw new PersistenceException("Cannot acquire workspace lock in " + directory, e);
    } finally {
      if (channel != null) {
        try {
          channel.close();
        } catch (IOException e) {
          LOGGER.log(Level.FINE, "Failed to close lock channel", e);
        }
      }
    }
  }

  @Override
  public void close() {
    try {
      if (lock.isValid()) {
        lock.release();
      }
    } catch (IOException e) {
      throw new PersistenceException("Failed to release the workspace lock", e);
    } finally {
      try {
        channel.close();
      } catch (IOException e) {
        LOGGER.log(Level.WARNING, "Failed to close the workspace lock file", e);
      }
    }
  }
}
