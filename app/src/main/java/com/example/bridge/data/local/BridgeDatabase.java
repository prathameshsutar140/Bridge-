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
 * Version 2 adds language_packs; Version 3 adds optional text-only conversation tables.
 */
@Database(
        entities = {
                TranslationHistoryEntity.class,
                LanguagePackEntity.class,
                ConversationEntity.class,
                ConversationMessageEntity.class
        },
        version = 3,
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

    /**
     * Explicit migration from Phase 3 (v2) to Phase 4 (v3) adding conversation session tables.
     */
    public static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `conversations` ("
                            + "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                            + "`speaker_a_lang` TEXT NOT NULL, "
                            + "`speaker_b_lang` TEXT NOT NULL, "
                            + "`title` TEXT, "
                            + "`created_at` INTEGER NOT NULL, "
                            + "`updated_at` INTEGER NOT NULL)"
            );
            db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `conversation_messages` ("
                            + "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, "
                            + "`conversation_id` INTEGER NOT NULL, "
                            + "`speaker_role` INTEGER NOT NULL, "
                            + "`source_language` TEXT NOT NULL, "
                            + "`target_language` TEXT NOT NULL, "
                            + "`original_text` TEXT NOT NULL, "
                            + "`translated_text` TEXT NOT NULL, "
                            + "`engine_used` TEXT, "
                            + "`created_at` INTEGER NOT NULL, "
                            + "FOREIGN KEY(`conversation_id`) REFERENCES `conversations`(`id`) "
                            + "ON UPDATE NO ACTION ON DELETE CASCADE)"
            );
            db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_conversation_messages_conversation_id` "
                            + "ON `conversation_messages` (`conversation_id`)"
            );
        }
    };

    public abstract TranslationHistoryDao translationHistoryDao();

    public abstract LanguagePackDao languagePackDao();

    public abstract ConversationDao conversationDao();

    public static BridgeDatabase getInstance(Context context) {
        if (instance == null) {
            synchronized (BridgeDatabase.class) {
                if (instance == null) {
                    instance = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    BridgeDatabase.class,
                                    DATABASE_NAME
                            )
                            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                            .build();
                }
            }
        }
        return instance;
    }
}
