package com.palatophil.module.ingredient.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class IngredientVO {

    private Long id;
    private String name;
    private List<String> aliases;
    private String category;
    private BigDecimal unitDensity;
    private Integer isSystem;
    private Integer auditStatus;
    private Long ownerId;
    private String createdAt;
    private String updatedAt;
    /** 用户自建食材是否可删：无外部引用（或引用均为本人私有食谱）时为 true */
    private Boolean deletable;
}
