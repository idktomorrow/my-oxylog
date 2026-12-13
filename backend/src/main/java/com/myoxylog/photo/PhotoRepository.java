package com.myoxylog.photo;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class PhotoRepository {

    private final JdbcClient jdbc;

    PhotoRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    long insert(long accountId, String imagePath, String thumbnailPath, Instant now) {
        return jdbc.sql("""
                insert into photo (account_id, image_path, thumbnail_path, created_at)
                values (?, ?, ?, ?)
                returning id
                """)
                .params(accountId, imagePath, thumbnailPath, Timestamp.from(now))
                .query(Long.class)
                .single();
    }

    /** The photo if it belongs to this account. */
    Optional<Photo> findOwned(long accountId, long photoId) {
        return jdbc.sql("""
                select id, account_id, image_path, thumbnail_path from photo
                where id = ? and account_id = ?
                """)
                .params(photoId, accountId)
                .query(Photo.class)
                .optional();
    }

    /** Any photo by id, whoever owns it. Callers decide who may see it. */
    Optional<Photo> findById(long photoId) {
        return jdbc.sql("select id, account_id, image_path, thumbnail_path from photo where id = ?")
                .param(photoId)
                .query(Photo.class)
                .optional();
    }

    /**
     * Deletes the photo of one of the account's own readings. The reading stays; its photo_id becomes
     * null (foreign key), and its recognized values are kept. Returns the deleted photo so its files
     * can be removed; empty when the reading is not the account's or has no photo.
     */
    Optional<Photo> deleteOfOwnReading(long accountId, long readingId) {
        return jdbc.sql("""
                delete from photo p
                using reading r
                where r.id = ? and r.account_id = ? and p.id = r.photo_id
                returning p.id, p.account_id, p.image_path, p.thumbnail_path
                """)
                .params(readingId, accountId)
                .query(Photo.class)
                .optional();
    }

    /** Photos uploaded before {@code before} that no reading uses. */
    List<Photo> findUnattachedBefore(Instant before) {
        return jdbc.sql("""
                select p.id, p.account_id, p.image_path, p.thumbnail_path from photo p
                where p.created_at < ?
                  and not exists (select 1 from reading r where r.photo_id = p.id)
                """)
                .param(Timestamp.from(before))
                .query(Photo.class)
                .list();
    }

    /** Deletes the row only if still unattached (a reading may have claimed it meanwhile). */
    boolean deleteIfUnattached(long photoId) {
        return jdbc.sql("""
                delete from photo p
                where p.id = ? and not exists (select 1 from reading r where r.photo_id = p.id)
                """)
                .param(photoId)
                .update() == 1;
    }

    /** Deletes all photos of the account and returns them so their files can be removed. */
    List<Photo> deleteAllOf(long accountId) {
        return jdbc.sql("""
                delete from photo where account_id = ?
                returning id, account_id, image_path, thumbnail_path
                """)
                .param(accountId)
                .query(Photo.class)
                .list();
    }

    long countOf(long accountId) {
        return jdbc.sql("select count(*) from photo where account_id = ?")
                .param(accountId)
                .query(Long.class)
                .single();
    }

    boolean isAttached(long photoId) {
        return jdbc.sql("select exists (select 1 from reading where photo_id = ?)")
                .param(photoId)
                .query(Boolean.class)
                .single();
    }
}
