package com.palatophil.module.recipe.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.palatophil.common.BizException;
import com.palatophil.common.ErrorCode;
import com.palatophil.common.Result;
import com.palatophil.module.recipe.entity.RecipeTag;
import com.palatophil.module.recipe.mapper.RecipeTagMapper;
import com.palatophil.security.JwtAuthFilter;
import com.palatophil.security.LoginUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Tag(name = "食谱标签")
@RestController
@RequestMapping("/api/recipe-tags")
@RequiredArgsConstructor
public class RecipeTagController {

    private final RecipeTagMapper tagMapper;

    @Operation(summary = "可用标签列表:公共标签 + 自己的私人标签")
    @GetMapping
    public Result<List<RecipeTag>> list(HttpServletRequest request) {
        LoginUser u = (LoginUser) request.getAttribute(JwtAuthFilter.USER_ATTR);
        LambdaQueryWrapper<RecipeTag> q = new LambdaQueryWrapper<RecipeTag>()
                .eq(RecipeTag::getDeleted, 0)
                .and(w -> w.eq(RecipeTag::getTagScope, "PUBLIC")
                        .or(u != null, w2 -> w2.eq(RecipeTag::getTagScope, "PRIVATE")
                                .eq(RecipeTag::getCreatorId, u.getUserId())))
                .orderByDesc(RecipeTag::getTagScope)
                .orderByAsc(RecipeTag::getId);
        return Result.ok(tagMapper.selectList(q));
    }

    @Operation(summary = "新建私人标签(登录用户,仅私有食谱可用)")
    @PostMapping("/private")
    public Result<RecipeTag> createPrivate(@RequestBody Map<String, String> body, HttpServletRequest request) {
        LoginUser u = (LoginUser) request.getAttribute(JwtAuthFilter.USER_ATTR);
        if (u == null) {
            return Result.fail(ErrorCode.UNAUTHORIZED, "请先登录");
        }
        String name = body.getOrDefault("name", "").trim();
        if (!StringUtils.hasText(name)) {
            return Result.fail(ErrorCode.BAD_REQUEST, "标签名不能为空");
        }
        RecipeTag t = new RecipeTag();
        t.setName(name.substring(0, Math.min(32, name.length())));
        t.setIsSystem(0);
        t.setTagScope("PRIVATE");
        t.setCreatorId(u.getUserId());
        tagMapper.insert(t);
        return Result.ok(t);
    }

    @Operation(summary = "新建公共标签(仅管理员)")
    @PostMapping
    public Result<RecipeTag> createPublic(@RequestBody Map<String, String> body, HttpServletRequest request) {
        mustAdmin(request);
        String name = body.getOrDefault("name", "").trim();
        if (!StringUtils.hasText(name)) {
            return Result.fail(ErrorCode.BAD_REQUEST, "标签名不能为空");
        }
        RecipeTag t = new RecipeTag();
        t.setName(name.substring(0, Math.min(32, name.length())));
        t.setIsSystem(0);
        t.setTagScope("PUBLIC");
        tagMapper.insert(t);
        return Result.ok(t);
    }

    @Operation(summary = "重命名公共标签(仅管理员)")
    @PutMapping("/{id}")
    public Result<RecipeTag> rename(@PathVariable Long id, @RequestBody Map<String, String> body,
                                    HttpServletRequest request) {
        mustAdmin(request);
        RecipeTag t = tagMapper.selectById(id);
        if (t == null || t.getDeleted() == 1 || !"PUBLIC".equalsIgnoreCase(t.getTagScope())) {
            throw new BizException(ErrorCode.NOT_FOUND, "公共标签不存在");
        }
        String name = body.getOrDefault("name", "").trim();
        if (StringUtils.hasText(name)) {
            t.setName(name.substring(0, Math.min(32, name.length())));
            tagMapper.updateById(t);
        }
        return Result.ok(t);
    }

    @Operation(summary = "删除公共标签(仅管理员)")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id, HttpServletRequest request) {
        mustAdmin(request);
        RecipeTag t = tagMapper.selectById(id);
        if (t == null || t.getDeleted() == 1 || !"PUBLIC".equalsIgnoreCase(t.getTagScope())) {
            throw new BizException(ErrorCode.NOT_FOUND, "公共标签不存在");
        }
        tagMapper.deleteById(id);
        return Result.ok();
    }

    private void mustAdmin(HttpServletRequest request) {
        LoginUser u = (LoginUser) request.getAttribute(JwtAuthFilter.USER_ATTR);
        if (u == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "请先登录");
        }
        if (!"ADMIN".equalsIgnoreCase(u.getRole())) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅管理员");
        }
    }
}
