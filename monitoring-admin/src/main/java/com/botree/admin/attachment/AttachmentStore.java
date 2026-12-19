package com.botree.admin.attachment;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.*;
import java.util.UUID;

/**
 * Disk-backed attachment storage. Files land under {@code app.attachment-dir}
 * in a per-alert sub-folder so ops can `tar` an incident's artefacts easily.
 * Returned {@code storage_ref} is the absolute path and is treated as opaque
 * by callers — if we swap to S3 later, only this service changes.
 */
@Slf4j
@Service
public class AttachmentStore {

    @Value("${app.attachment-dir:/var/lib/monitoring-admin/attachments}")
    private String rootDir;

    /** Saves the stream and returns the storage_ref to persist. */
    public String save(Long alertId, String filename, InputStream in) throws IOException {
        Path dir = Paths.get(rootDir, String.valueOf(alertId));
        Files.createDirectories(dir);
        String safe = sanitize(filename);
        Path file = dir.resolve(UUID.randomUUID() + "-" + safe);
        Files.copy(in, file, StandardCopyOption.REPLACE_EXISTING);
        log.debug("attachment saved: {} ({} bytes)", file, Files.size(file));
        return file.toAbsolutePath().toString();
    }

    public InputStream open(String storageRef) throws IOException {
        return Files.newInputStream(Paths.get(storageRef));
    }

    public void delete(String storageRef) {
        try { Files.deleteIfExists(Paths.get(storageRef)); }
        catch (IOException e) { log.warn("attachment delete failed: {}", e.getMessage()); }
    }

    /** Strips path separators and null bytes; keeps extension readable. */
    private String sanitize(String name) {
        if (name == null || name.isBlank()) return "file";
        String s = name.replaceAll("[\\\\/\\0\\n\\r]", "_");
        return s.length() > 200 ? s.substring(0, 200) : s;
    }
}
