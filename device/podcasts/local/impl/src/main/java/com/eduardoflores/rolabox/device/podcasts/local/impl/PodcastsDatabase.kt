package com.eduardoflores.rolabox.device.podcasts.local.impl

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * The podcasts' own database. Every table is the user's data: each change has a
 * migration in [MIGRATIONS], tested against the schema exported into `schemas/`.
 */
@Database(
    entities = [
        ShowEntity::class,
        EpisodeEntity::class,
        ProgressEntity::class,
        FollowEntity::class,
        EpisodeOrderEntity::class,
        ProgressSyncEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
internal abstract class PodcastsDatabase : RoomDatabase() {
    abstract fun podcastsDao(): PodcastsDao

    abstract fun progressDao(): ProgressDao

    abstract fun progressSyncDao(): ProgressSyncDao

    companion object {
        const val NAME = "podcasts.db"

        /** Every migration, from the first version to the last. */
        val MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
    }
}

/** podcasts/09's record of when an episode left its feed. Every row stays, as it was. */
internal val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `episodes` ADD COLUMN `leftFeedAt` INTEGER")
    }
}

/**
 * The order of a show's episodes: the feed's `itunes:type` on each show, unknown until the feed is read again,
 * and the user's choices, none yet. Every row stays, as it was.
 */
internal val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `shows` ADD COLUMN `kind` TEXT")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `episodeOrders` (`directoryId` TEXT NOT NULL, `value` TEXT NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`directoryId`))",
        )
    }
}

/**
 * Progress that syncs: each row is kept by what names its episode across phones, and waits to be uploaded. An episode
 * that was played gets the time its position was last stored, the closest there is to when it was played.
 */
internal val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `progress` RENAME TO `progressBefore`")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `progress` (`directoryId` TEXT NOT NULL, `itemKey` TEXT NOT NULL, " +
                "`positionMillis` INTEGER NOT NULL, `playedAt` INTEGER, `playerLengthMillis` INTEGER, " +
                "`lastPlayedAt` INTEGER NOT NULL, `pendingUpload` INTEGER NOT NULL, `fromSync` INTEGER NOT NULL, " +
                "PRIMARY KEY(`directoryId`, `itemKey`))",
        )
        db.execSQL(
            "INSERT INTO `progress` SELECT s.directoryId, e.itemKey, p.positionMillis, " +
                "CASE WHEN p.played THEN p.lastPlayedAt END, p.playerLengthMillis, p.lastPlayedAt, 1, 0 " +
                "FROM `progressBefore` p JOIN episodes e ON e.id = p.episodeId JOIN shows s ON s.id = e.showId",
        )
        db.execSQL("DROP TABLE `progressBefore`")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `progressSync` (`id` INTEGER NOT NULL, `userId` TEXT NOT NULL, " +
                "`readUpTo` INTEGER, PRIMARY KEY(`id`))",
        )
    }
}
