package com.palatophil.module.recipe.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("recipe_tag")
public class RecipeTag {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private Integer isSystem;
    /** PUBLIC=公共(后台建) PRIVATE=私人(用户建,仅私有食谱) */
    private String tagScope;
    private Long creatorId;
    private LocalDateTime createdAt;
    @TableLogic
    private Integer deleted;
}
