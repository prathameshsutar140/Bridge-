package com.example.bridge.data.local;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;

/**
 * Thread-safe singleton RoomDatabase for BRIDGE local persistence.
 */
@Database(
        entities = {TranslationHistoryEntity.class},
        version = 1,
        exportSchema = false
)
public abstract class BridgeDatabase extends RoomDatabase {

    private static final String DATABASE_NAME = "bridge_database.db";
    private static volatile BridgeDatabase instance;

    public abstract TranslationHistoryDao translationHistoryDao();

    public static BridgeDatabase getInstance(Context context) {
        if (instance == null) {
            synchronized (BridgeDatabase.class) {
                if (instance == null) {
                    instance = Room.databaseBuilder(
                            context.getApplicationContext(),
                            BridgeDatabase.class,
                            DATABASE_NAME
                    ).build();
                }
            }
        }
        return instance;
    }
}
