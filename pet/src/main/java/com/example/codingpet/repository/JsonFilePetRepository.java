package com.example.codingpet.repository;

import com.example.codingpet.config.PetProperties;
import com.example.codingpet.domain.PetState;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantReadWriteLock;

@Repository
public class JsonFilePetRepository implements PetRepository {

    private final PetProperties petProperties;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final Path stateFilePath;
    private final ReentrantReadWriteLock lock = new ReentrantReadWriteLock();

    public JsonFilePetRepository(PetProperties petProperties, ObjectMapper objectMapper, Clock clock) {
        this.petProperties = Objects.requireNonNull(petProperties, "petProperties must not be null");
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null")
                .copy()
                .findAndRegisterModules()
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        this.stateFilePath = Path.of(petProperties.getStateFilePath());
    }

    @Override
    public PetState load(String username) {
        lock.readLock().lock();
        try {
            if (Files.exists(stateFilePath)) {
                return readStateFile();
            }
        } finally {
            lock.readLock().unlock();
        }

        lock.writeLock().lock();
        try {
            if (Files.exists(stateFilePath)) {
                return readStateFile();
            }
            String effectiveUsername = StringUtils.hasText(username)
                    ? username.trim()
                    : petProperties.getUsername();
            PetState initialState = PetState.createDefault(
                    effectiveUsername,
                    petProperties.getPetName(),
                    clock.instant()
            );
            writeAtomically(initialState);
            return initialState;
        } finally {
            lock.writeLock().unlock();
        }
    }

    @Override
    public void save(PetState state) {
        Objects.requireNonNull(state, "state must not be null");
        lock.writeLock().lock();
        try {
            writeAtomically(state);
        } finally {
            lock.writeLock().unlock();
        }
    }

    private PetState readStateFile() {
        try {
            PetState state = objectMapper.readValue(stateFilePath.toFile(), PetState.class);
            if (state.getLastSettledAt() == null) {
                state.setLastSettledAt(clock.instant());
            }
            return state;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to load pet state from " + stateFilePath, ex);
        }
    }

    private void writeAtomically(PetState state) {
        Path parent = stateFilePath.getParent();
        Path tempFile = null;
        try {
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path targetDir = parent != null ? parent : Path.of(".");
            tempFile = Files.createTempFile(targetDir, stateFilePath.getFileName().toString() + ".", ".tmp");
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(tempFile.toFile(), state);
            try {
                Files.move(tempFile, stateFilePath, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tempFile, stateFilePath, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (IOException cleanupEx) {
                    ex.addSuppressed(cleanupEx);
                }
            }
            throw new IllegalStateException("Failed to save pet state to " + stateFilePath, ex);
        }
    }
}
