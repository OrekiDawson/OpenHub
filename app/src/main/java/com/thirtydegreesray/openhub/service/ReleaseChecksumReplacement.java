package com.thirtydegreesray.openhub.service;

import com.thirtydegreesray.openhub.util.Checksums;
import com.thirtydegreesray.openhub.util.ReleaseChecksums;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;

/** Keeps a verified copy available while GitHub changes the canonical asset name. */
final class ReleaseChecksumReplacement {
    private static final String STAGED = "SHA256SUMS-openhub-stage-";
    private static final String BACKUP = "SHA256SUMS-openhub-backup-";
    private static final String LABEL = "OpenHub checksum replacement v1";

    record Asset(String id, String name, String label, String state, String digest) {
        boolean uploaded() {
            return "uploaded".equals(state);
        }
    }

    interface Store {
        Asset upload(String name, String label, byte[] content) throws IOException;
        Asset rename(Asset asset, String name, String label) throws IOException;
        void delete(Asset asset) throws IOException;
    }

    private ReleaseChecksumReplacement() {
    }

    static boolean isReplacementAsset(Asset asset) {
        String prefix = asset.name().startsWith(STAGED) ? STAGED : BACKUP + asset.id() + "-";
        if (!asset.name().startsWith(prefix)) return false;
        String digest = asset.name().substring(prefix.length());
        return digest.matches("[0-9a-f]{64}") && (LABEL + " " + digest).equals(asset.label());
    }

    static void replace(List<Asset> assets, byte[] content, Store store) throws IOException {
        String digest = Checksums.sha256(new ByteArrayInputStream(content));
        String label = LABEL + " " + digest;
        Asset current = find(assets, ReleaseChecksums.FILE_NAME);
        if (matches(current, digest)) {
            cleanBackups(assets, label, store);
            return;
        }

        String stagedName = STAGED + digest;
        Asset staged = find(assets, stagedName);
        if (staged != null && isReplacementAsset(staged)) {
            String stagedDigest = Checksums.sha256Of(staged.digest());
            if ("starter".equals(staged.state())
                    || (staged.uploaded() && stagedDigest != null && !digest.equals(stagedDigest))) {
                store.delete(staged);
                staged = null;
            }
        }
        if (staged == null) staged = store.upload(stagedName, label, content);
        if (!stagedName.equals(staged.name()) || !isReplacementAsset(staged) || !matches(staged, digest)) {
            throw new IOException("GitHub did not confirm the staged checksum asset");
        }

        Asset backup = null;
        if (current != null) {
            if (current.uploaded()) {
                String backupName = BACKUP + current.id() + "-" + digest;
                backup = store.rename(current, backupName, label);
                if (!backup.uploaded() || !backup.id().equals(current.id()) || !isReplacementAsset(backup)
                        || !backup.name().equals(backupName)) {
                    throw new IOException("GitHub did not confirm the checksum backup");
                }
            } else if ("starter".equals(current.state())) {
                store.delete(current);
            } else {
                throw new IOException("Unknown state for the current checksum asset");
            }
        }

        Asset promoted = store.rename(staged, ReleaseChecksums.FILE_NAME, "");
        if (!promoted.id().equals(staged.id()) || !ReleaseChecksums.FILE_NAME.equals(promoted.name())
                || !matches(promoted, digest)) {
            throw new IOException("GitHub did not confirm the replacement checksum asset");
        }
        if (backup != null) store.delete(backup);
        cleanBackups(assets, label, store);
    }

    private static boolean matches(Asset asset, String digest) {
        return asset != null && asset.uploaded() && digest.equals(Checksums.sha256Of(asset.digest()));
    }

    private static Asset find(List<Asset> assets, String name) {
        return assets.stream().filter(asset -> name.equals(asset.name())).findFirst().orElse(null);
    }

    private static void cleanBackups(List<Asset> assets, String label, Store store) throws IOException {
        for (Asset asset : assets) {
            if (asset.name().startsWith(BACKUP) && label.equals(asset.label()) && isReplacementAsset(asset)) {
                store.delete(asset);
            }
        }
    }
}
