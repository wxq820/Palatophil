package com.palatophil.module.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("prep_order_item")
public class PrepOrderItem {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long orderId;

    private Long ingredientId;

    /** 合并后的采购量(克) */
    private BigDecimal amountG;

    /** 单价(元/500g) */
    private BigDecimal unitPrice;

    /** 小计 = amountG ÷ 500 × unitPrice */
    private BigDecimal subtotal;

    /** 已购: 0=否 1=是 */
    private Integer purchased;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    @TableLogic
    private Integer deleted;
}
