package com.palatophil.module.recipe.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("recipe_version_snapshot")
public class RecipeVersionSnapshot {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long recipeId;

    private Integer version;

    /** JSON 字符串:基础信息 + blocks + tagIds */
    private String snapshot;

    private Long createdBy;

    private LocalDateTime createdAt;

    @TableLogic
    private Integer deleted;
}
