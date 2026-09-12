package com.palatophil.module.recipe.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * K 系数换算结果（双栏烹饪页数据源）
 * 左栏 = 标准用量，右栏 = 按实际份数换算后的用量
 */
@Data
public class RecipeScaleVO {
    private Long recipeId;
    private String name;
    private Integer standardServings;
    private BigDecimal actualServings;
    private BigDecimal k;
    /** K 的字符串形式（避免Jackson把kStr序列化成kstr） */
    private String kStr;

    @com.fasterxml.jackson.annotation.JsonProperty("kStr")
    public String getKStr() { return kStr; }
    private List<BlockVO> blocks;

    @Data
    public static class BlockVO {
        private Long id;
        private String name;
        private String blockType;
        private Integer sortOrder;
        private List<IngredientVO> ingredients;
    }

    @Data
    public static class IngredientVO {
        private Long ingredientId;
        private String ingredientName;
        private String category;
        private String note;
        /** 标准量（克，1 位小数） */
        private BigDecimal standardAmountG;
        /** 换算后用量 = round(标准量 × K, 1)，>0 但 <0.1g 时按 0.1g 展示 */
        private BigDecimal amountG;
    }
}
