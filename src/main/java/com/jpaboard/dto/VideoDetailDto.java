package com.jpaboard.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class VideoDetailDto {
    private Long videoId;
    private String title;
    private String videoUrl;
    private String subtitleFilePath;
    private String thumbnailUrl;
    private Date releaseDate;
    private Integer duration;
    private String ageRating;
    private String genre;
    private String language;
    private String description;
    private String director;
    private String castMembers;
    private String videoQuality;
    private String contentType;
    private Long viewCount;
    private Long likeCount;
    private Integer isLikedByUser;
    private Boolean isInWatchlist;
    private Double averageRating;
    private Long reviewCount;
    private Long lastPositionSeconds;
}
