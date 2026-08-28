package com.palatophil.module.coop.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 草稿保存请求。
 * 前端 20s 自动上报 or 手动提交。
 * payload 结构：{ blocks: [{ name, blockType, sortOrder, ingredients: [{ ingredientId, amountG, isAnchor, note }] }] }
 */
@Data
public class DraftSaveRequest {

    @NotBlank(message = "draftPayload 不能为空")
    private String draftPayload;
}
