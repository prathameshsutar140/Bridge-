package com.example.bridge.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

/**
 * Room DAO for querying and updating offline language pack statuses.
 */
@Dao
public interface LanguagePackDao {

    @Query("SELECT * FROM language_packs ORDER BY language_name ASC")
    LiveData<List<LanguagePackEntity>> getAllPacks();

    @Query("SELECT * FROM language_packs ORDER BY language_name ASC")
    List<LanguagePackEntity> getAllPacksSync();

    @Query("SELECT * FROM language_packs WHERE language_code = :code LIMIT 1")
    LanguagePackEntity getPackByCodeSync(String code);

    @Query("SELECT COUNT(*) FROM language_packs WHERE download_status = 'DOWNLOADED'")
    LiveData<Integer> getDownloadedCount();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsertAll(List<LanguagePackEntity> packs);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(LanguagePackEntity pack);

    @Query("UPDATE language_packs SET download_status = :status, last_updated = :updatedAt WHERE language_code = :code")
    void updateStatus(String code, String status, long updatedAt);
}
