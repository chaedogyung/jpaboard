package com.jpaboard.entity;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.sql.Timestamp;

@Entity
@Table(
        name = "VIEWING_HISTORY",
        uniqueConstraints = @UniqueConstraint(columnNames = {"USERID", "VIDEO_ID"})
)
@Data
@NoArgsConstructor
public class ViewingHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "HISTORY_ID")
    private Long history_id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "USERID", nullable = false)
    private Member userid;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "VIDEO_ID", nullable = false)
    private Videos video_id;

    @Column(name = "VIEWED_AT", nullable = false)
    private Timestamp viewed_at;

    @Column(name = "DURATION_WATCHED")
    private Long duration_watched = 0L;

    @Column(name = "LAST_POSITION_SECONDS")
    private Long lastPositionSeconds = 0L;

    @Column(name = "TOTAL_DURATION_SECONDS")
    private Long totalDurationSeconds = 0L;

    @Column(name = "PROGRESS_PERCENT")
    private Integer progressPercent = 0;

    @Column(name = "IS_COMPLETED", length = 1)
    private String is_completed = "N";

    @PrePersist
    @PreUpdate
    protected void onTouch() {
        this.viewed_at = new Timestamp(System.currentTimeMillis());
        if (this.is_completed == null) this.is_completed = "N";
        if (this.progressPercent == null) this.progressPercent = 0;
    }
}
