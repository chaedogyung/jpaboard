package com.jpaboard.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@Entity
@Table(
        name = "video_likes",
        uniqueConstraints = {
                @UniqueConstraint(columnNames = {"userid", "video_id"})
        }
)
public class VideoLikes {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "like_id")
    private Long like_id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "userid", nullable = false, foreignKey = @ForeignKey(name = "fk_video_likes_user"))
    private Member userid;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "video_id", nullable = false, foreignKey = @ForeignKey(name = "fk_video_likes_video"))
    private Videos video;

    @Column(name = "liked_at", nullable = false, updatable = false)
    private LocalDateTime liked_at;

    @PrePersist
    protected void onCreate() {
        if (this.liked_at == null) {
            this.liked_at = LocalDateTime.now();
        }
    }
}
