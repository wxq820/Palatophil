package com.palatophil.module.coop.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("coop_session_draft")
public class CoopSessionDraft {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long sessionId;
    private Long userId;
    /** 完整草稿 JSON：{blocks:[{name, ingredients:[{ingredientId, amountG, isAnchor, note}]}]} */
    private String draftPayload;
    private LocalDateTime lastSaveAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;
}
