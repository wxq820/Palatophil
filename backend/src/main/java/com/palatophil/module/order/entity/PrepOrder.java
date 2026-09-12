package com.palatophil.module.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("prep_order")
public class PrepOrder {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long sessionId;

    private Long ownerId;

    private String title;

    /** OPEN / CONFIRMED / ARCHIVED */
    private String status;

    private BigDecimal totalCost;

    /** 已录价食材的合计 */
    private BigDecimal actualCost;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}
