package com.godot.game;

import android.content.Context;
import java.io.File;
import java.util.List;

public final class LocalSaveSnapshotManager {
    public static final class Snapshot {
        public String id;
        public String reason;
        public long createdAtMs;
        public long sizeBytes;
        public int fileCount;
        public String profileId;
        public String accountRoot;
    }

    public static final class Status {
        public File snapshotRoot;
        public int retentionLimit;
        public List<Snapshot> snapshots;
    }

    public LocalSaveSnapshotManager(Context context) {}
    public Snapshot createManualSnapshot() throws Exception { return null; }
    public Snapshot restoreSnapshot(String id) throws Exception { return null; }
    public List<Snapshot> listSnapshots() { return null; }
    public Status getStatus() { return null; }
    public int getRetentionLimit() { return 0; }
    public void setRetentionLimit(int limit) {}
}
