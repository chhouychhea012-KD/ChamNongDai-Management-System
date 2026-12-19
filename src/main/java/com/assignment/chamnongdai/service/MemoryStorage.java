package com.assignment.chamnongdai.service;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/** Private, bounded filesystem storage. No user-controlled path is ever resolved. */
@Component
public class MemoryStorage {
    public static final long MAX_BYTES = 50L * 1024 * 1024;
    private final Path root;
    private final long limit;
    public MemoryStorage(@Value("${APP_MEMORY_ROOT:.data/memories}") String directory,
                         @Value("${APP_MEMORY_MAX_FILE_BYTES:52428800}") long limit) {
        if (directory.isBlank() || limit < 1 || limit > MAX_BYTES)
            throw new IllegalArgumentException("Invalid private memory storage policy.");
        root = Path.of(directory).toAbsolutePath().normalize();
        for (String publicRoot : List.of("src/main/resources/static", "src/main/resources/public", "target/classes/static", "target/classes/public")) {
            if (root.startsWith(Path.of(publicRoot).toAbsolutePath().normalize()))
                throw new IllegalArgumentException("Memory storage must be outside public resources.");
        }
        this.limit = limit;
    }

    public record Stored(UUID key, String name, String type, String kind, long size) {}

    private void checkDirectory() throws IOException {
        for (Path part = root; part != null; part = part.getParent()) {
            if (Files.isSymbolicLink(part)) throw new IOException("Private storage cannot contain symbolic links.");
        }
    }

    private void prepare() throws IOException {
        checkDirectory();
        Files.createDirectories(root);
        checkDirectory();
        if (Files.getFileStore(root).supportsFileAttributeView("posix"))
            Files.setPosixFilePermissions(root, PosixFilePermissions.fromString("rwx------"));
    }

    private Path path(UUID key) throws IOException {
        checkDirectory();
        Path file = root.resolve(key + ".bin");
        if (Files.isSymbolicLink(file)) throw new IOException("Invalid private media path.");
        return file;
    }

    private static String name(MultipartFile file) {
        String name = file.getOriginalFilename();
        if (name == null || name.isBlank() || name.length() > 255 || name.lastIndexOf('.') < 1
                || name.indexOf('/') >= 0 || name.indexOf('\\') >= 0 || name.indexOf(':') >= 0
                || name.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Choose a file with a plain filename up to 255 characters.");
        return name;
    }

    public Stored save(MultipartFile file) throws IOException {
        String name = name(file);
        String extension = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
        String type = switch (extension) {
            case "jpg", "jpeg" -> "image/jpeg";
            case "png" -> "image/png";
            case "mp4" -> "video/mp4";
            case "webm" -> "video/webm";
            default -> throw new IllegalArgumentException("Choose a JPEG, PNG, MP4 or WebM file.");
        };
        if (file.isEmpty() || file.getSize() > limit)
            throw new IllegalArgumentException("The memory file exceeds the configured size limit or is empty.");
        String declared = file.getContentType();
        if (declared != null && !declared.equalsIgnoreCase(type) && !declared.equalsIgnoreCase("application/octet-stream"))
            throw new IllegalArgumentException("The file type must match its filename.");
        boolean photo = type.startsWith("image/");
        // The existing decoder validates dimensions, bounds memory and strips photo metadata.
        byte[] normalized = photo ? PrivateImageService.decode(file).bytes() : null;
        if (normalized != null && normalized.length > limit)
            throw new IllegalArgumentException("The memory file exceeds the configured size limit or is empty.");
        prepare();
        UUID key = UUID.randomUUID();
        Path destination = path(key);
        boolean created = false;
        try {
            try (var output = Files.newOutputStream(destination, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS)) {
                created = true;
                if (Files.getFileStore(root).supportsFileAttributeView("posix"))
                    Files.setPosixFilePermissions(destination, PosixFilePermissions.fromString("rw-------"));
                if (normalized != null) output.write(normalized);
                else try (var input = file.getInputStream()) {
                    byte[] buffer = new byte[64 * 1024];
                    long written = 0;
                    for (int n; (n = input.read(buffer)) != -1;) {
                        written += n;
                        if (written > limit) throw new IllegalArgumentException("The memory file exceeds the configured size limit or is empty.");
                        output.write(buffer, 0, n);
                    }
                }
            }
            long size = Files.size(destination);
            if (size == 0) throw new IllegalArgumentException("The memory file exceeds the configured size limit or is empty.");
            if (!photo) validateVideo(destination, type);
            return new Stored(key, name, type, photo ? "PHOTO" : "VIDEO", size);
        } catch (IOException | RuntimeException failure) {
            if (created) Files.deleteIfExists(destination);
            throw failure;
        }
    }

    private static void validateVideo(Path path, String type) throws IOException {
        byte[] header;
        try (var input = Files.newInputStream(path, LinkOption.NOFOLLOW_LINKS)) { header = input.readNBytes(4096); }
        if (type.equals("video/mp4")) {
            boolean valid = header.length >= 16 && new String(header, 4, 4, StandardCharsets.US_ASCII).equals("ftyp");
            long boxSize = header.length >= 4 ? Integer.toUnsignedLong(ByteBuffer.wrap(header, 0, 4).getInt()) : 0;
            if (!valid || boxSize < 16 || boxSize > Files.size(path))
                throw new IllegalArgumentException("Choose a valid MP4 or WebM video container.");
        } else {
            boolean ebml = header.length >= 8 && (header[0] & 255) == 0x1a && (header[1] & 255) == 0x45
                && (header[2] & 255) == 0xdf && (header[3] & 255) == 0xa3;
            if (!ebml || !new String(header, StandardCharsets.ISO_8859_1).contains("webm"))
                throw new IllegalArgumentException("Choose a valid MP4 or WebM video container.");
        }
    }

    public Resource read(UUID key, long size) throws IOException {
        Path file = path(key);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) != size)
            throw new FileNotFoundException("Memory file unavailable.");
        return new FileSystemResource(file);
    }

    public void discard(UUID key) throws IOException { Files.deleteIfExists(path(key)); }
    public long limit() { return limit; }
}
