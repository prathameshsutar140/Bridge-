package com.example.bridge.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

/**
 * Room Data Access Object for reading, searching, starring, and deleting translation records.
 */
@Dao
public interface TranslationHistoryDao {

    @Query("SELECT * FROM translation_history ORDER BY created_at DESC")
    LiveData<List<TranslationHistoryEntity>> getAllHistory();

    @Query("SELECT * FROM translation_history ORDER BY created_at DESC LIMIT :limit")
    LiveData<List<TranslationHistoryEntity>> getRecentHistory(int limit);

    @Query("SELECT * FROM translation_history "
            + "WHERE source_text LIKE '%' || :query || '%' "
            + "OR translated_text LIKE '%' || :query || '%' "
            + "ORDER BY created_at DESC")
    LiveData<List<TranslationHistoryEntity>> searchHistory(String query);

    @Query("SELECT * FROM translation_history WHERE is_favorite = 1 ORDER BY created_at DESC")
    LiveData<List<TranslationHistoryEntity>> getFavorites();

    @Query("SELECT * FROM translation_history "
            + "WHERE is_favorite = 1 AND (source_text LIKE '%' || :query || '%' "
            + "OR translated_text LIKE '%' || :query || '%') "
            + "ORDER BY created_at DESC")
    LiveData<List<TranslationHistoryEntity>> searchFavorites(String query);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    long insert(TranslationHistoryEntity entity);

    @Query("UPDATE translation_history SET is_favorite = :isFavorite WHERE id = :id")
    void updateFavorite(long id, boolean isFavorite);

    @Query("DELETE FROM translation_history WHERE id = :id")
    void deleteById(long id);

    @Query("DELETE FROM translation_history")
    void deleteAll();

    @Query("SELECT COUNT(*) FROM translation_history")
    int getCountSync();

    @Query("SELECT * FROM translation_history ORDER BY created_at DESC")
    List<TranslationHistoryEntity> getAllHistorySync();

    @Query("SELECT * FROM translation_history WHERE id = :id LIMIT 1")
    TranslationHistoryEntity getByIdSync(long id);

    @Query("SELECT * FROM translation_history WHERE created_at = :createdAt AND source_language = :sourceLang AND target_language = :targetLang AND source_text = :sourceText LIMIT 1")
    TranslationHistoryEntity findMatchingSync(long createdAt, String sourceLang, String targetLang, String sourceText);
}
