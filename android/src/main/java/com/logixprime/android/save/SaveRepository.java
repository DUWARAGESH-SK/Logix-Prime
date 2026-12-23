package com.logixprime.android.save;

/**
 * Save persistence boundary for Phase 2 (to be backed by Android SQLiteOpenHelper).
 */
public interface SaveRepository {
    int CURRENT_SCHEMA_VERSION = 1;

    void saveSnapshot(int schemaVersion, long tick, long seed, String payloadJson);

    String loadLatestSnapshotJson();
}
