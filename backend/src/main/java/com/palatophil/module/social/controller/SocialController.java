package com.palatophil.module.social.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.palatophil.common.Result;
import com.palatophil.module.social.entity.Favorite;
import com.palatophil.module.social.entity.FavoriteGroup;
import com.palatophil.module.social.entity.FollowRelation;
import com.palatophil.module.social.entity.Report;
import com.palatophil.module.social.mapper.FavoriteGroupMapper;
import com.palatophil.module.social.mapper.FavoriteMapper;
import com.palatophil.module.social.mapper.FollowRelationMapper;
import com.palatophil.module.social.mapper.ReportMapper;
import com.palatophil.module.social.service.SocialService;
import com.palatophil.security.JwtAuthFilter;
import com.palatophil.security.LoginUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Tag(name = "社交")
@RestController
@RequestMapping("/api/social")
@RequiredArgsConstructor
public class SocialController {

    private final SocialService socialService;
    private final FavoriteMapper favoriteMapper;
    private final FavoriteGroupMapper groupMapper;
    private final FollowRelationMapper followMapper;
    private final ReportMapper reportMapper;

    @Operation(summary = "点赞/取消点赞")
    @PostMapping("/likes/{recipeId}")
    public Result<Map<String, Object>> toggleLike(@PathVariable Long recipeId, HttpServletRequest request) {
        LoginUser u = mustLogin(request);
        boolean liked = socialService.toggleLike(recipeId, u.getUserId());
        return Result.ok(Map.of("liked", liked));
    }

    @Operation(summary = "收藏/取消收藏(重复调用带 groupId = 改分组)")
    @PostMapping("/favorites/{recipeId}")
    public Result<Map<String, Object>> toggleFavorite(
            @PathVariable Long recipeId,
            @RequestParam(required = false) Long groupId,
            HttpServletRequest request) {
        LoginUser u = mustLogin(request);
        boolean favorited = socialService.toggleFavorite(recipeId, u.getUserId(), groupId);
        return Result.ok(Map.of("favorited", favorited));
    }

    @Operation(summary = "我的收藏列表(可按分组筛)")
    @GetMapping("/favorites")
    public Result<List<Favorite>> myFavorites(
            @RequestParam(required = false) Long groupId,
            HttpServletRequest request) {
        LoginUser u = mustLogin(request);
        LambdaQueryWrapper<Favorite> q = new LambdaQueryWrapper<Favorite>()
                .eq(Favorite::getUserId, u.getUserId())
                .eq(Favorite::getDeleted, 0)
                .orderByDesc(Favorite::getCreatedAt);
        if (groupId != null) q.eq(Favorite::getGroupId, groupId);
        return Result.ok(favoriteMapper.selectList(q));
    }

    @Operation(summary = "我的收藏分组列表")
    @GetMapping("/fav-groups")
    public Result<List<FavoriteGroup>> myGroups(HttpServletRequest request) {
        LoginUser u = mustLogin(request);
        return Result.ok(groupMapper.selectList(new LambdaQueryWrapper<FavoriteGroup>()
                .eq(FavoriteGroup::getUserId, u.getUserId())
                .eq(FavoriteGroup::getDeleted, 0)
                .orderByAsc(FavoriteGroup::getSortOrder)
                .orderByAsc(FavoriteGroup::getId)));
    }

    @Operation(summary = "新建收藏分组")
    @PostMapping("/fav-groups")
    public Result<FavoriteGroup> createGroup(@RequestBody Map<String, String> body, HttpServletRequest request) {
        LoginUser u = mustLogin(request);
        String name = body.getOrDefault("name", "").trim();
        if (name.isEmpty()) {
            return Result.fail(com.palatophil.common.ErrorCode.BAD_REQUEST, "分组名不能为空");
        }
        FavoriteGroup g = new FavoriteGroup();
        g.setUserId(u.getUserId());
        g.setName(name.substring(0, Math.min(32, name.length())));
        g.setSortOrder(0);
        groupMapper.insert(g);
        return Result.ok(g);
    }

    @Operation(summary = "重命名收藏分组")
    @PutMapping("/fav-groups/{id}")
    public Result<FavoriteGroup> renameGroup(@PathVariable Long id, @RequestBody Map<String, String> body,
                                             HttpServletRequest request) {
        LoginUser u = mustLogin(request);
        FavoriteGroup g = groupMapper.selectById(id);
        if (g == null || g.getDeleted() == 1 || !g.getUserId().equals(u.getUserId())) {
            return Result.fail(com.palatophil.common.ErrorCode.NOT_FOUND, "分组不存在");
        }
        String name = body.getOrDefault("name", "").trim();
        if (name.isEmpty()) {
            return Result.fail(com.palatophil.common.ErrorCode.BAD_REQUEST, "分组名不能为空");
        }
        g.setName(name.substring(0, Math.min(32, name.length())));
        groupMapper.updateById(g);
        return Result.ok(g);
    }

    @Operation(summary = "删除收藏分组(组内收藏移到未分组)")
    @DeleteMapping("/fav-groups/{id}")
    public Result<Void> deleteGroup(@PathVariable Long id, HttpServletRequest request) {
        LoginUser u = mustLogin(request);
        FavoriteGroup g = groupMapper.selectById(id);
        if (g == null || g.getDeleted() == 1 || !g.getUserId().equals(u.getUserId())) {
            return Result.fail(com.palatophil.common.ErrorCode.NOT_FOUND, "分组不存在");
        }
        // 组内收藏移到未分组(显式置空,updateById 默认忽略 null 字段)
        favoriteMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<Favorite>()
                        .eq(Favorite::getGroupId, id)
                        .eq(Favorite::getDeleted, 0)
                        .set(Favorite::getGroupId, null));
        groupMapper.deleteById(id);
        return Result.ok();
    }

    @Operation(summary = "关注/取关")
    @PostMapping("/follows/{userId}")
    public Result<Map<String, Object>> toggleFollow(@PathVariable Long userId, HttpServletRequest request) {
        LoginUser u = mustLogin(request);
        boolean following = socialService.toggleFollow(userId, u.getUserId());
        return Result.ok(Map.of("following", following));
    }

    @Operation(summary = "我关注的人")
    @GetMapping("/following")
    public Result<List<FollowRelation>> following(HttpServletRequest request) {
        LoginUser u = mustLogin(request);
        return Result.ok(followMapper.selectList(new LambdaQueryWrapper<FollowRelation>()
                .eq(FollowRelation::getFollowerId, u.getUserId())
                .eq(FollowRelation::getDeleted, 0)));
    }

    @Operation(summary = "提交举报(targetType: RECIPE/USER)")
    @PostMapping("/reports")
    public Result<Void> report(@RequestBody Map<String, Object> body, HttpServletRequest request) {
        LoginUser u = mustLogin(request);
        socialService.report(
                String.valueOf(body.get("targetType")),
                body.get("targetId") == null ? null : Long.valueOf(String.valueOf(body.get("targetId"))),
                String.valueOf(body.getOrDefault("reason", "")),
                u.getUserId());
        return Result.ok();
    }

    @Operation(summary = "举报列表(仅管理员,可按状态筛)")
    @GetMapping("/reports")
    public Result<List<Report>> reports(
            @RequestParam(required = false) String status,
            HttpServletRequest request) {
        mustAdmin(request);
        LambdaQueryWrapper<Report> q = new LambdaQueryWrapper<Report>()
                .eq(Report::getDeleted, 0)
                .orderByAsc(Report::getStatus)
                .orderByDesc(Report::getCreatedAt);
        if (status != null && !status.isEmpty()) q.eq(Report::getStatus, status);
        return Result.ok(reportMapper.selectList(q));
    }

    @Operation(summary = "处理举报(仅管理员,action: RESOLVED/REJECTED)")
    @PutMapping("/reports/{id}")
    public Result<Void> handleReport(@PathVariable Long id, @RequestBody Map<String, String> body,
                                     HttpServletRequest request) {
        LoginUser u = mustAdmin(request);
        socialService.handleReport(id, body.get("action"), u.getUserId());
        return Result.ok();
    }

    private LoginUser mustLogin(HttpServletRequest request) {
        LoginUser u = (LoginUser) request.getAttribute(JwtAuthFilter.USER_ATTR);
        if (u == null) {
            throw new com.palatophil.common.BizException(com.palatophil.common.ErrorCode.UNAUTHORIZED, "请先登录");
        }
        return u;
    }

    private LoginUser mustAdmin(HttpServletRequest request) {
        LoginUser u = mustLogin(request);
        if (!"ADMIN".equalsIgnoreCase(u.getRole())) {
            throw new com.palatophil.common.BizException(com.palatophil.common.ErrorCode.FORBIDDEN, "仅管理员");
        }
        return u;
    }
}
