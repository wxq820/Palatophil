package com.palatophil.module.social.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("report")
public class Report {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long reporterId;

    /** RECIPE / USER */
    private String targetType;

    private Long targetId;

    private String reason;

    /** PENDING / RESOLVED / REJECTED */
    private String status;

    private Long handledBy;

    private LocalDateTime handledAt;

    private LocalDateTime createdAt;

    @TableLogic
    private Integer deleted;
}
