package com.jpaboard.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.sql.Timestamp;
import java.util.Date;

@Entity
@Table(name = "SECRET_VIDEOS")
@Data
public class Secret_videos {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "VIDEO_ID")
    private Long video_id;

    @Column(name = "TITLE", nullable = false, length = 200)
    private String title;

    @Lob
    @Column(name = "DESCRIPTION")
    private String description;

    @Column(name = "GENRE", length = 100)
    private String genre;

    @Column(name = "RELEASE_DATE")
    private Date release_date;

    @Column(name = "DURATION")
    private Integer duration;

    @Column(name = "LANGUAGE", length = 50)
    private String language;

    @Column(name = "AGE_RATING", length = 30)
    private String age_rating;

    @Column(name = "THUMBNAIL_URL", length = 500)
    private String thumbnail_url;

    @Column(name = "VIDEO_URL", nullable = false, length = 500)
    private String video_url;

    @Column(name = "CREATED_AT", nullable = false)
    private Timestamp created_at;

    @Column(name = "UPDATED_AT", nullable = false)
    private Timestamp updated_at;

    @Column(name = "subtitle_file_path", length = 500)
    private String subtitle_file_path;

    @PrePersist
    protected void onCreate() {
        Timestamp now = new Timestamp(System.currentTimeMillis());
        if (this.created_at == null) this.created_at = now;
        if (this.updated_at == null) this.updated_at = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updated_at = new Timestamp(System.currentTimeMillis());
    }
}
