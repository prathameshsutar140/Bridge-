package com.example.bridge.data.local;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Ignore;
import androidx.room.PrimaryKey;

/**
 * Room Entity tracking on-device ML Kit translation model status for each language.
 */
@Entity(tableName = "language_packs")
public class LanguagePackEntity {

    public static final String STATUS_NOT_DOWNLOADED = "NOT_DOWNLOADED";
    public static final String STATUS_DOWNLOADING = "DOWNLOADING";
    public static final String STATUS_DOWNLOADED = "DOWNLOADED";
    public static final String STATUS_FAILED = "FAILED";
    public static final String STATUS_UNSUPPORTED = "UNSUPPORTED";

    @PrimaryKey
    @NonNull
    @ColumnInfo(name = "language_code")
    private String languageCode = "";

    @ColumnInfo(name = "language_name")
    private String languageName;

    @ColumnInfo(name = "download_status")
    private String downloadStatus;

    @ColumnInfo(name = "last_updated")
    private long lastUpdated;

    public LanguagePackEntity() {
    }

    @Ignore
    public LanguagePackEntity(
            @NonNull String languageCode,
            String languageName,
            String downloadStatus,
            long lastUpdated) {
        this.languageCode = languageCode;
        this.languageName = languageName;
        this.downloadStatus = downloadStatus;
        this.lastUpdated = lastUpdated;
    }

    @NonNull
    public String getLanguageCode() {
        return languageCode;
    }

    public void setLanguageCode(@NonNull String languageCode) {
        this.languageCode = languageCode;
    }

    public String getLanguageName() {
        return languageName;
    }

    public void setLanguageName(String languageName) {
        this.languageName = languageName;
    }

    public String getDownloadStatus() {
        return downloadStatus;
    }

    public void setDownloadStatus(String downloadStatus) {
        this.downloadStatus = downloadStatus;
    }

    public long getLastUpdated() {
        return lastUpdated;
    }

    public void setLastUpdated(long lastUpdated) {
        this.lastUpdated = lastUpdated;
    }

    public boolean isDownloaded() {
        return STATUS_DOWNLOADED.equals(downloadStatus);
    }
}
