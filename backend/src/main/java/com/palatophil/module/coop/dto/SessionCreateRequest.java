package com.palatophil.module.coop.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class SessionCreateRequest {

    private Long recipeId;

    private String title;

    /**
     * 会话有效期（小时），默认 24
     */
    private Integer expireHours = 24;
}
