package com.assignment.chamnongdai.service;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import static org.junit.jupiter.api.Assertions.*;

class MemoryStorageTest {
    @TempDir Path root;
    static MockMultipartFile photo() throws Exception {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(8,8,BufferedImage.TYPE_INT_RGB), "png", bytes);
        return new MockMultipartFile("file", "ceremony.png", "image/png", bytes.toByteArray());
    }
    @Test void photosAreValidatedAndStoredOutsideUserFilenamePaths() throws Exception {
        var storage = new MemoryStorage(root.toString(), 1024);
        var stored = storage.save(photo());
        assertEquals("PHOTO", stored.kind()); assertEquals("image/png", stored.type());
        assertNotEquals("ceremony.png", stored.key() + ".bin");
        assertArrayEquals(photo().getBytes(), storage.read(stored.key(), stored.size()).getContentAsByteArray());
        storage.discard(stored.key());
        assertThrows(java.io.FileNotFoundException.class, () -> storage.read(stored.key(), stored.size()));
    }
    @Test void invalidTypesPathsAndVideoContainersLeaveNoBlobs() throws Exception {
        var storage = new MemoryStorage(root.toString(), 1024);
        for (var upload : new MockMultipartFile[] {
            new MockMultipartFile("file", "../photo.png", "image/png", photo().getBytes()),
            new MockMultipartFile("file", "x.svg", "image/svg+xml", "<svg/>".getBytes()),
            new MockMultipartFile("file", "x.mp4", "video/mp4", "<script>invalid</script>".getBytes()),
            new MockMultipartFile("file", "x.png", "video/mp4", photo().getBytes()),
            new MockMultipartFile("file", "x.webm", "video/webm", new byte[1025])
        }) assertThrows(IllegalArgumentException.class, () -> storage.save(upload));
        try (var files = Files.list(root)) { assertEquals(0, files.count()); }
    }
    @Test void refusesWebResourceDirectoriesAndUnexpectedSizes() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> new MemoryStorage("src/main/resources/static/memories", 1024));
        var storage = new MemoryStorage(root.toString(), 1024);
        var stored = storage.save(photo());
        assertThrows(java.io.FileNotFoundException.class, () -> storage.read(stored.key(), stored.size() + 1));
    }
}
