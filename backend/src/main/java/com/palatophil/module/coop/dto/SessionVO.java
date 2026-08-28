package com.palatophil.module.coop.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SessionVO {

    private Long id;
    private Long ownerId;
    private String ownerNickname;
    private Long recipeId;
    private String recipeName;
    private String title;
    private String shareToken;
    /** ACTIVE / CLOSED / EXPIRED */
    private String status;
    private Integer maxPeople;
    private Integer onlineCount;
    private String expiresAt;
    private String closedAt;
    private String createdAt;
    private List<MemberVO> members;
}
