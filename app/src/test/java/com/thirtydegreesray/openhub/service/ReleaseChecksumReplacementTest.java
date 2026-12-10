package com.thirtydegreesray.openhub.service;

import com.thirtydegreesray.openhub.util.Checksums;
import com.thirtydegreesray.openhub.util.ReleaseChecksums;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class ReleaseChecksumReplacementTest {
    private static final String CANONICAL = ReleaseChecksums.FILE_NAME;
    private static final String OLD = "sha256:" + "a".repeat(64);
    private static final byte[] NEW = "updated checksums\n".getBytes(StandardCharsets.UTF_8);

    @Test
    public void 中断每一步仍保留校验文件且重试可继续() throws IOException {
        for (int operation = 1; operation <= 4; operation++) {
            for (boolean responseLost : new boolean[]{false, true}) {
                var store = new MemoryStore();
                store.addOriginal();
                store.failAt = operation;
                store.responseLost = responseLost;
                assertThrows(IOException.class, () -> store.replace());
                assertTrue(store.assets.values().stream().anyMatch(asset ->
                        asset.uploaded() && (CANONICAL.equals(asset.name())
                                || ReleaseChecksumReplacement.isReplacementAsset(asset))));
                if (operation == 1) assertEquals(OLD, store.find(CANONICAL).digest());
                store.failAt = 0;
                store.replace();
                assertEquals(newDigest(), store.find(CANONICAL).digest());
                assertEquals(1, store.assets.size());
            }
        }
    }

    @Test
    public void 首次生成可恢复且已确认的文件不重复写入() throws IOException {
        var store = new MemoryStore();
        store.failAt = 2;
        assertThrows(IOException.class, () -> store.replace());
        assertEquals(1, store.assets.size());
        store.failAt = 0;
        store.replace();
        assertNotNull(store.find(CANONICAL));
        int operations = store.operations;
        store.replace();
        assertEquals(operations, store.operations);
    }

    @Test
    public void 暂存文件摘要不符时保留正式文件() throws IOException {
        var store = new MemoryStore();
        store.addOriginal();
        store.mismatchedDigest = true;
        assertThrows(IOException.class, () -> store.replace());
        assertEquals(1, store.operations);
        assertEquals(OLD, store.find(CANONICAL).digest());
        store.mismatchedDigest = false;
        store.replace();
        assertEquals(newDigest(), store.find(CANONICAL).digest());
        assertEquals(1, store.assets.size());
    }

    @Test
    public void 同名暂存文件属于用户时不会删除或更名() throws IOException {
        var store = new MemoryStore();
        store.addOriginal();
        String reserved = "SHA256SUMS-openhub-stage-" + Checksums.sha256Of(newDigest());
        store.assets.put("2", new ReleaseChecksumReplacement.Asset("2", reserved, "User", "uploaded", newDigest()));
        assertThrows(IOException.class, () -> store.replace());
        assertEquals(0, store.operations);
        assertEquals("User", store.find(reserved).label());
        assertEquals(OLD, store.find(CANONICAL).digest());
    }

    private static String newDigest() throws IOException {
        return "sha256:" + Checksums.sha256(new ByteArrayInputStream(NEW));
    }

    private static final class MemoryStore implements ReleaseChecksumReplacement.Store {
        private final Map<String, ReleaseChecksumReplacement.Asset> assets = new LinkedHashMap<>();
        private int operations;
        private int failAt;
        private boolean responseLost;
        private boolean mismatchedDigest;
        private int nextId = 10;

        void addOriginal() {
            assets.put("1", new ReleaseChecksumReplacement.Asset("1", CANONICAL, "", "uploaded", OLD));
        }

        void replace() throws IOException {
            ReleaseChecksumReplacement.replace(new ArrayList<>(assets.values()), NEW, this);
        }

        ReleaseChecksumReplacement.Asset find(String name) {
            return assets.values().stream().filter(asset -> name.equals(asset.name())).findFirst().orElse(null);
        }

        @Override
        public ReleaseChecksumReplacement.Asset upload(String name, String label, byte[] content) throws IOException {
            before();
            if (find(name) != null) throw new IOException("Duplicate");
            String id = Integer.toString(nextId++);
            String digest = mismatchedDigest ? OLD : "sha256:" + Checksums.sha256(new ByteArrayInputStream(content));
            return put(new ReleaseChecksumReplacement.Asset(id, name, label, "uploaded", digest));
        }

        @Override
        public ReleaseChecksumReplacement.Asset rename(ReleaseChecksumReplacement.Asset asset, String name, String label)
                throws IOException {
            before();
            if (find(name) != null || !assets.containsKey(asset.id())) throw new IOException("Conflict");
            return put(new ReleaseChecksumReplacement.Asset(asset.id(), name, label, asset.state(), asset.digest()));
        }

        @Override
        public void delete(ReleaseChecksumReplacement.Asset asset) throws IOException {
            before();
            assets.remove(asset.id());
            after();
        }

        private ReleaseChecksumReplacement.Asset put(ReleaseChecksumReplacement.Asset asset) throws IOException {
            assets.put(asset.id(), asset);
            after();
            return asset;
        }

        private void before() throws IOException {
            operations++;
            if (operations == failAt && !responseLost) throw new IOException("Interrupted before request");
        }

        private void after() throws IOException {
            if (operations == failAt && responseLost) throw new IOException("Response lost");
        }
    }
}
