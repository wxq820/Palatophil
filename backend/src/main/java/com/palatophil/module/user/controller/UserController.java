package com.palatophil.module.user.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.palatophil.common.Result;
import com.palatophil.module.coop.entity.CoopSession;
import com.palatophil.module.coop.entity.CoopSessionDraft;
import com.palatophil.module.coop.entity.CoopSessionMember;
import com.palatophil.module.coop.mapper.CoopSessionDraftMapper;
import com.palatophil.module.coop.mapper.CoopSessionMapper;
import com.palatophil.module.coop.mapper.CoopSessionMemberMapper;
import com.palatophil.module.order.entity.PrepOrder;
import com.palatophil.module.order.entity.PrepOrderItem;
import com.palatophil.module.order.mapper.PrepOrderItemMapper;
import com.palatophil.module.order.mapper.PrepOrderMapper;
import com.palatophil.module.recipe.entity.Recipe;
import com.palatophil.module.recipe.mapper.RecipeMapper;
import com.palatophil.module.social.entity.Favorite;
import com.palatophil.module.social.entity.FavoriteGroup;
import com.palatophil.module.social.entity.FollowRelation;
import com.palatophil.module.social.entity.RecipeLike;
import com.palatophil.module.social.mapper.FavoriteGroupMapper;
import com.palatophil.module.social.mapper.FavoriteMapper;
import com.palatophil.module.social.mapper.FollowRelationMapper;
import com.palatophil.module.social.mapper.RecipeLikeMapper;
import com.palatophil.module.user.entity.SysUser;
import com.palatophil.module.user.mapper.SysUserMapper;
import com.palatophil.security.JwtAuthFilter;
import com.palatophil.security.LoginUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Tag(name = "用户")
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final SysUserMapper userMapper;
    private final RecipeMapper recipeMapper;
    private final FavoriteMapper favoriteMapper;
    private final FavoriteGroupMapper favoriteGroupMapper;
    private final FollowRelationMapper followMapper;
    private final RecipeLikeMapper likeMapper;
    private final CoopSessionMapper sessionMapper;
    private final CoopSessionMemberMapper memberMapper;
    private final CoopSessionDraftMapper draftMapper;
    private final PrepOrderMapper orderMapper;
    private final PrepOrderItemMapper orderItemMapper;
    private final com.palatophil.module.coop.service.DishNoteService dishNoteService;

    public record UserItem(Long id, String nickname, String role, Integer status, String lastLoginAt) {}

    @Operation(summary = "用户列表(仅管理员,转让/管理用)")
    @GetMapping
    public Result<List<UserItem>> list(HttpServletRequest request) {
        mustAdmin(request);
        List<SysUser> users = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getDeleted, 0)
                .orderByAsc(SysUser::getId));
        return Result.ok(users.stream().map(u -> new UserItem(
                u.getId(), u.getNickname(), u.getRole(), u.getStatus(),
                u.getLastLoginAt() != null ? u.getLastLoginAt().toLocalDate().toString() : null)).toList());
    }

    @Operation(summary = "注销账号(级联:私有食谱删/公开食谱转孤儿/社交与采购数据清理)")
    @PostMapping("/deactivate")
    public Result<Void> deactivate(HttpServletRequest request) {
        LoginUser u = (LoginUser) request.getAttribute(JwtAuthFilter.USER_ATTR);
        if (u == null) {
            return Result.fail(com.palatophil.common.ErrorCode.UNAUTHORIZED, "请先登录");
        }
        Long uid = u.getUserId();

        // 1. 私有食谱逻辑删;公开食谱 owner 置空成孤儿
        List<Recipe> mine = recipeMapper.selectList(new LambdaQueryWrapper<Recipe>()
                .eq(Recipe::getOwnerId, uid)
                .eq(Recipe::getDeleted, 0));
        for (Recipe r : mine) {
            if ("PRIVATE".equalsIgnoreCase(r.getVisibility())) {
                recipeMapper.deleteById(r.getId());
            } else {
                recipeMapper.update(null,
                        new LambdaUpdateWrapper<Recipe>()
                                .eq(Recipe::getId, r.getId())
                                .set(Recipe::getOwnerId, null));
            }        }

        // 2. 社交数据级联清理
        deleteByUser(favoriteMapper, Favorite::getUserId, uid);
        deleteByUser(likeMapper, RecipeLike::getUserId, uid);
        deleteByUser(followMapper, FollowRelation::getFollowerId, uid);
        followMapper.delete(new LambdaQueryWrapper<FollowRelation>()
                .eq(FollowRelation::getFolloweeId, uid));
        List<FavoriteGroup> groups = favoriteGroupMapper.selectList(new LambdaQueryWrapper<FavoriteGroup>()
                .eq(FavoriteGroup::getUserId, uid));
        for (FavoriteGroup g : groups) favoriteGroupMapper.deleteById(g.getId());

        // 2.5 会话菜品忌口备注（本人发布的）
        dishNoteService.deleteByUser(uid);

        // 3. 会话:我创建的逻辑删;我在的成员记录标记退出;我的草稿删
        List<CoopSession> mySessions = sessionMapper.selectList(new LambdaQueryWrapper<CoopSession>()
                .eq(CoopSession::getOwnerId, uid)
                .eq(CoopSession::getDeleted, 0));
        for (CoopSession s : mySessions) sessionMapper.deleteById(s.getId());
        CoopSessionMember leave = new CoopSessionMember();
        leave.setLeftAt(LocalDateTime.now());
        memberMapper.update(leave, new LambdaQueryWrapper<CoopSessionMember>()
                .eq(CoopSessionMember::getUserId, uid)
                .isNull(CoopSessionMember::getLeftAt));
        List<CoopSessionDraft> drafts = draftMapper.selectList(new LambdaQueryWrapper<CoopSessionDraft>()
                .eq(CoopSessionDraft::getUserId, uid));
        for (CoopSessionDraft d : drafts) draftMapper.deleteById(d.getId());

        // 4. 历史采购单级联删
        List<PrepOrder> orders = orderMapper.selectList(new LambdaQueryWrapper<PrepOrder>()
                .eq(PrepOrder::getOwnerId, uid));
        for (PrepOrder o : orders) {
            orderItemMapper.delete(new LambdaQueryWrapper<PrepOrderItem>()
                    .eq(PrepOrderItem::getOrderId, o.getId()));
            orderMapper.deleteById(o.getId());
        }

        // 5. 用户本体逻辑删(token 随查询不到用户而失效)
        userMapper.deleteById(uid);
        return Result.ok();
    }

    @SuppressWarnings("unchecked")
    private <T> void deleteByUser(com.baomidou.mybatisplus.core.mapper.BaseMapper<T> mapper,
                                  com.baomidou.mybatisplus.core.toolkit.support.SFunction<T, ?> column, Long uid) {
        mapper.delete(new LambdaQueryWrapper<T>().eq(column, uid));
    }

    private void mustAdmin(HttpServletRequest request) {
        LoginUser u = (LoginUser) request.getAttribute(JwtAuthFilter.USER_ATTR);
        if (u == null) {
            throw new com.palatophil.common.BizException(com.palatophil.common.ErrorCode.UNAUTHORIZED, "请先登录");
        }
        if (!"ADMIN".equalsIgnoreCase(u.getRole())) {
            throw new com.palatophil.common.BizException(com.palatophil.common.ErrorCode.FORBIDDEN, "仅管理员");
        }
    }
}
