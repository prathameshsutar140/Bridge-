package com.example.bridge.data.local;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

/**
 * Thread-safe singleton RoomDatabase for BRIDGE local persistence.
 * Version 2 adds the language_packs table via an explicit non-destructive migration.
 */
@Database(
        entities = {TranslationHistoryEntity.class, LanguagePackEntity.class},
        version = 2,
        exportSchema = false
)
public abstract class BridgeDatabase extends RoomDatabase {

    private static final String DATABASE_NAME = "bridge_database.db";
    private static volatile BridgeDatabase instance;

    /**
     * Explicit migration from Phase 2 (v1) to Phase 3 (v2) preserving all history and favorites.
     */
    public static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `language_packs` ("
                            + "`language_code` TEXT NOT NULL, "
                            + "`language_name` TEXT, "
                            + "`download_status` TEXT, "
                            + "`last_updated` INTEGER NOT NULL, "
                            + "PRIMARY KEY(`language_code`))"
            );
        }
    };

    public abstract TranslationHistoryDao translationHistoryDao();

    public abstract LanguagePackDao languagePackDao();

    public static BridgeDatabase getInstance(Context context) {
        if (instance == null) {
            synchronized (BridgeDatabase.class) {
                if (instance == null) {
                    instance = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    BridgeDatabase.class,
                                    DATABASE_NAME
                            )
                            .addMigrations(MIGRATION_1_2)
                            .build();
                }
            }
        }
        return instance;
    }
}
