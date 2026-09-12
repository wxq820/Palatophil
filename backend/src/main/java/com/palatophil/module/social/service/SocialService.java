package com.palatophil.module.social.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.palatophil.common.BizException;
import com.palatophil.common.ErrorCode;
import com.palatophil.module.recipe.entity.Recipe;
import com.palatophil.module.recipe.mapper.RecipeMapper;
import com.palatophil.module.social.entity.Favorite;
import com.palatophil.module.social.entity.FavoriteGroup;
import com.palatophil.module.social.entity.FollowRelation;
import com.palatophil.module.social.entity.RecipeLike;
import com.palatophil.module.social.entity.Report;
import com.palatophil.module.social.mapper.FavoriteGroupMapper;
import com.palatophil.module.social.mapper.FavoriteMapper;
import com.palatophil.module.social.mapper.FollowRelationMapper;
import com.palatophil.module.social.mapper.RecipeLikeMapper;
import com.palatophil.module.social.mapper.ReportMapper;
import com.palatophil.module.user.entity.SysUser;
import com.palatophil.module.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class SocialService {

    private static final Set<String> REPORT_TARGETS = Set.of("RECIPE", "USER");
    private static final Set<String> REPORT_ACTIONS = Set.of("RESOLVED", "REJECTED");

    private final RecipeLikeMapper likeMapper;
    private final FavoriteMapper favoriteMapper;
    private final FavoriteGroupMapper groupMapper;
    private final FollowRelationMapper followMapper;
    private final ReportMapper reportMapper;
    private final RecipeMapper recipeMapper;
    private final SysUserMapper userMapper;

    /** 点赞/取消点赞(返回 true=已点赞) */
    public boolean toggleLike(Long recipeId, Long userId) {
        ensureRecipe(recipeId);
        RecipeLike existing = findLike(recipeId, userId);
        if (existing != null) {
            likeMapper.deleteById(existing.getId());
            return false;
        }
        RecipeLike like = new RecipeLike();
        like.setRecipeId(recipeId);
        like.setUserId(userId);
        likeMapper.insert(like);
        return true;
    }

    /** 收藏/取消收藏(返回 true=已收藏);groupId 可选,重复收藏视为改分组 */
    public boolean toggleFavorite(Long recipeId, Long userId, Long groupId) {
        ensureRecipe(recipeId);
        Favorite existing = findFavorite(recipeId, userId);
        if (existing != null && groupId == null) {
            favoriteMapper.deleteById(existing.getId());
            return false;
        }
        if (existing != null) {
            if (groupId != null) {
                ensureGroup(groupId, userId);
                existing.setGroupId(groupId);
                favoriteMapper.updateById(existing);
            }
            return true;
        }
        if (groupId != null) ensureGroup(groupId, userId);
        Favorite fav = new Favorite();
        fav.setRecipeId(recipeId);
        fav.setUserId(userId);
        fav.setGroupId(groupId);
        favoriteMapper.insert(fav);
        return true;
    }

    /** 关注/取关(返回 true=已关注;不能关注自己) */
    public boolean toggleFollow(Long followeeId, Long userId) {
        if (followeeId.equals(userId)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "不能关注自己");
        }
        if (userMapper.selectById(followeeId) == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        FollowRelation existing = followMapper.selectOne(new LambdaQueryWrapper<FollowRelation>()
                .eq(FollowRelation::getFollowerId, userId)
                .eq(FollowRelation::getFolloweeId, followeeId)
                .eq(FollowRelation::getDeleted, 0));
        if (existing != null) {
            followMapper.deleteById(existing.getId());
            return false;
        }
        FollowRelation rel = new FollowRelation();
        rel.setFollowerId(userId);
        rel.setFolloweeId(followeeId);
        followMapper.insert(rel);
        return true;
    }

    /** 举报 */
    public void report(String targetType, Long targetId, String reason, Long userId) {
        if (!REPORT_TARGETS.contains(targetType)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "targetType 必须是 RECIPE 或 USER");
        }
        if (targetId == null || !org.springframework.util.StringUtils.hasText(reason)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "缺少举报对象或理由");
        }
        Report r = new Report();
        r.setReporterId(userId);
        r.setTargetType(targetType);
        r.setTargetId(targetId);
        r.setReason(reason.trim().substring(0, Math.min(200, reason.trim().length())));
        r.setStatus("PENDING");
        reportMapper.insert(r);
    }

    /** 举报处理(管理员):标记已处理/驳回 */
    public void handleReport(Long id, String action, Long adminId) {
        if (!REPORT_ACTIONS.contains(action)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "action 必须是 RESOLVED 或 REJECTED");
        }
        Report r = reportMapper.selectById(id);
        if (r == null || r.getDeleted() == 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "举报不存在");
        }
        if (!"PENDING".equals(r.getStatus())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "该举报已处理");
        }
        r.setStatus(action);
        r.setHandledBy(adminId);
        r.setHandledAt(LocalDateTime.now());
        reportMapper.updateById(r);
    }

    public boolean isLiked(Long recipeId, Long userId) {
        return userId != null && findLike(recipeId, userId) != null;
    }

    public boolean isFavorited(Long recipeId, Long userId) {
        return userId != null && findFavorite(recipeId, userId) != null;
    }

    public boolean isFollowing(Long followeeId, Long userId) {
        if (userId == null) return false;
        return followMapper.selectCount(new LambdaQueryWrapper<FollowRelation>()
                .eq(FollowRelation::getFollowerId, userId)
                .eq(FollowRelation::getFolloweeId, followeeId)
                .eq(FollowRelation::getDeleted, 0)) > 0;
    }

    private RecipeLike findLike(Long recipeId, Long userId) {
        return likeMapper.selectOne(new LambdaQueryWrapper<RecipeLike>()
                .eq(RecipeLike::getRecipeId, recipeId)
                .eq(RecipeLike::getUserId, userId)
                .eq(RecipeLike::getDeleted, 0));
    }

    private Favorite findFavorite(Long recipeId, Long userId) {
        return favoriteMapper.selectOne(new LambdaQueryWrapper<Favorite>()
                .eq(Favorite::getRecipeId, recipeId)
                .eq(Favorite::getUserId, userId)
                .eq(Favorite::getDeleted, 0));
    }

    private void ensureRecipe(Long recipeId) {
        Recipe r = recipeMapper.selectById(recipeId);
        if (r == null || r.getDeleted() == 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "食谱不存在");
        }
    }

    private void ensureGroup(Long groupId, Long userId) {
        FavoriteGroup g = groupMapper.selectById(groupId);
        if (g == null || g.getDeleted() == 1 || !g.getUserId().equals(userId)) {
            throw new BizException(ErrorCode.NOT_FOUND, "分组不存在");
        }
    }
}
