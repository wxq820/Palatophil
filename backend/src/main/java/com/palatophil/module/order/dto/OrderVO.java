package com.palatophil.module.order.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class OrderVO {
    private Long id;
    private Long sessionId;
    private String sessionTitle;
    private Long ownerId;
    private String ownerNickname;
    private String title;
    private String status;
    private BigDecimal actualCost;
    private Long itemCount;
    private String createdAt;
    private List<ItemVO> items;

    @Data
    public static class ItemVO {
        private Long id;
        private Long ingredientId;
        private String ingredientName;
        private String category;
        private BigDecimal amountG;
        private BigDecimal unitPrice;
        private BigDecimal subtotal;
        private Integer purchased;
    }
}
