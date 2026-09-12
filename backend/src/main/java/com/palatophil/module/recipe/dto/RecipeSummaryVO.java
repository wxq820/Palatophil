package com.palatophil.module.recipe.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class RecipeSummaryVO {

    private Long id;
    private String name;
    private String description;
    private String coverImage;
    private String visibility;
    private Integer auditStatus;
    private Integer version;
    private Integer servings;
    private Long ownerId;
    private String ownerNickname;
    private Integer ingredientCount;
    private Long likeCount;
    /** 当前用户是否已点赞/已收藏(未登录为 false) */
    private Boolean liked;
    private Boolean favorited;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
