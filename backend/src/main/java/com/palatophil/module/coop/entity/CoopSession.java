package com.palatophil.module.coop.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("coop_session")
public class CoopSession {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long ownerId;
    private Long recipeId;
    private String title;
    private String shareToken;
    /** ACTIVE / CLOSED / EXPIRED */
    private String status;
    private Integer maxPeople;
    private LocalDateTime expiresAt;
    private LocalDateTime closedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @TableLogic
    private Integer deleted;

    /** 当前在线人数（不属于表字段，运行时统计） */
    @TableField(exist = false)
    private Integer onlineCount;
}
