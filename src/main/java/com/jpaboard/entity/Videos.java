package com.jpaboard.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;

import java.sql.Timestamp;
import java.util.Date;
import java.util.List;

@Entity
@Table(name = "VIDEOS")
@Data
@AllArgsConstructor
@NoArgsConstructor
public class Videos {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "VIDEO_ID")
    private Long videoId;

    @Column(name = "TITLE", nullable = false, length = 200)
    private String title;

    @Column(name = "DESCRIPTION", length = 4000)
    private String description;

    @Column(name = "GENRE", length = 100)
    private String genre;

    @Column(name = "CONTENT_TYPE", length = 50)
    private String contentType = "MOVIE";

    @Column(name = "DIRECTOR", length = 100)
    private String director;

    @Column(name = "CAST_MEMBERS", length = 300)
    private String castMembers;

    @Column(name = "VIDEO_QUALITY", length = 30)
    private String videoQuality = "FHD 1080p";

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

    @Column(name = "SUBTITLE_FILE_PATH", length = 500)
    private String subtitle_file_path;

    @Column(name = "VIEW_COUNT")
    private Long viewCount = 0L;

    @Column(name = "FEATURED")
    private Boolean featured = false;

    @Column(name = "CREATED_AT", nullable = false)
    private Timestamp created_at;

    @Column(name = "UPDATED_AT", nullable = false)
    private Timestamp updated_at;

    @OneToMany(mappedBy = "video", cascade = CascadeType.ALL, orphanRemoval = true)
    @ToString.Exclude
    @JsonIgnore
    private List<VideoLikes> likes;

    @PrePersist
    protected void onCreate() {
        Timestamp now = new Timestamp(System.currentTimeMillis());
        if (this.created_at == null) this.created_at = now;
        if (this.updated_at == null) this.updated_at = now;
        if (this.viewCount == null) this.viewCount = 0L;
        if (this.featured == null) this.featured = false;
        if (this.contentType == null) this.contentType = "MOVIE";
        if (this.videoQuality == null) this.videoQuality = "FHD 1080p";
    }

    @PreUpdate
    protected void onUpdate() {
        this.updated_at = new Timestamp(System.currentTimeMillis());
    }

    public String getVideoQuality() {
        return (this.videoQuality == null || this.videoQuality.isBlank()) ? "FHD 1080p" : this.videoQuality;
    }

    public String getContentType() {
        return (this.contentType == null || this.contentType.isBlank()) ? "MOVIE" : this.contentType;
    }

    public Long getViewCount() {
        return this.viewCount == null ? 0L : this.viewCount;
    }

    public Boolean getFeatured() {
        return Boolean.TRUE.equals(this.featured);
    }
}
