package com.palatophil.module.recipe.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.palatophil.common.BizException;
import com.palatophil.common.ErrorCode;
import com.palatophil.common.PageResult;
import com.palatophil.module.ingredient.entity.StandardIngredient;
import com.palatophil.module.ingredient.mapper.StandardIngredientMapper;
import com.palatophil.module.algorithm.core.AmountFormatter;
import com.palatophil.module.algorithm.core.KCalculator;
import com.palatophil.module.recipe.dto.RecipeSaveRequest;
import com.palatophil.module.recipe.dto.RecipeScaleVO;
import com.palatophil.module.recipe.dto.RecipeSummaryVO;
import com.palatophil.module.recipe.dto.RecipeVO;
import com.palatophil.module.recipe.entity.Recipe;
import com.palatophil.module.recipe.entity.RecipeBlock;
import com.palatophil.module.recipe.entity.RecipeIngredient;
import com.palatophil.module.recipe.entity.RecipeTag;
import com.palatophil.module.recipe.entity.RecipeTagRel;
import com.palatophil.module.recipe.mapper.RecipeBlockMapper;
import com.palatophil.module.recipe.mapper.RecipeIngredientMapper;
import com.palatophil.module.recipe.mapper.RecipeMapper;
import com.palatophil.module.recipe.mapper.RecipeTagMapper;
import com.palatophil.module.recipe.mapper.RecipeTagRelMapper;
import com.palatophil.module.social.entity.Favorite;
import com.palatophil.module.social.entity.RecipeLike;
import com.palatophil.module.social.mapper.FavoriteMapper;
import com.palatophil.module.social.mapper.FollowRelationMapper;
import com.palatophil.module.social.mapper.RecipeLikeMapper;
import com.palatophil.module.user.entity.SysUser;
import com.palatophil.module.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class RecipeService {

    private static final Set<String> VIS = Set.of("PRIVATE", "PUBLIC");
    private static final Set<String> BTYPES = Set.of("SINGLE", "MULTI");

    private final RecipeMapper recipeMapper;
    private final RecipeBlockMapper blockMapper;
    private final RecipeIngredientMapper ingredientMapper;
    private final RecipeTagMapper tagMapper;
    private final RecipeTagRelMapper tagRelMapper;
    private final StandardIngredientMapper standardIngredientMapper;
    private final SysUserMapper userMapper;
    private final com.palatophil.module.recipe.mapper.RecipeVersionSnapshotMapper versionSnapshotMapper;
    private final com.fasterxml.jackson.databind.ObjectMapper objectMapper;
    private final com.palatophil.module.social.mapper.RecipeLikeMapper likeMapper;
    private final com.palatophil.module.social.mapper.FavoriteMapper favoriteMapper;
    private final com.palatophil.module.social.mapper.FollowRelationMapper followMapper;

    public PageResult<RecipeSummaryVO> page(long page, long size, String keyword, String visibility,
                                            Integer auditStatus, Long ownerId, boolean isAdmin, Boolean orphan) {
        LambdaQueryWrapper<Recipe> q = new LambdaQueryWrapper<>();
        // 孤儿筛选(管理员):owner 为空的公开食谱
        if (Boolean.TRUE.equals(orphan) && isAdmin) {
            q.isNull(Recipe::getOwnerId);
        }
        // 审核状态：默认 1=已通过；管理员可传 0=待审核 2=已拒绝 4=全部
        if (auditStatus != null && auditStatus == 0) {
            q.eq(Recipe::getAuditStatus, 0);
        } else if (auditStatus != null && auditStatus == 2) {
            q.eq(Recipe::getAuditStatus, 2);
        } else if (auditStatus != null && auditStatus == 4) {
            // 全部
        } else {
            q.eq(Recipe::getAuditStatus, 1);
        }
        if ("PUBLIC".equalsIgnoreCase(visibility)) {
            q.eq(Recipe::getVisibility, "PUBLIC");
        } else if ("PRIVATE".equalsIgnoreCase(visibility)) {
            q.eq(Recipe::getVisibility, "PRIVATE")
                    .eq(Recipe::getOwnerId, ownerId);
        } else {
            // 默认可见性规则：PUBLIC + (PRIVATE 且 owner = me)；管理员查看待审核时忽略此规则
            if (!(isAdmin && auditStatus != null && auditStatus == 0)) {
                q.and(w -> w.eq(Recipe::getVisibility, "PUBLIC")
                        .or(w2 -> w2.eq(Recipe::getVisibility, "PRIVATE").eq(Recipe::getOwnerId, ownerId)));
            }
        }
        if (StringUtils.hasText(keyword)) {
            q.like(Recipe::getName, keyword.trim())
                    .or().like(Recipe::getDescription, keyword.trim());
        }
        q.orderByDesc(Recipe::getUpdatedAt);

        Page<Recipe> pg = recipeMapper.selectPage(Page.of(page, size), q);

        // 食材数
        Map<Long, Integer> ingCount = new HashMap<>();
        if (!pg.getRecords().isEmpty()) {
            List<Long> ids = pg.getRecords().stream().map(Recipe::getId).toList();
            LambdaQueryWrapper<RecipeIngredient> iq = new LambdaQueryWrapper<>();
            iq.in(RecipeIngredient::getRecipeId, ids);
            for (RecipeIngredient ri : ingredientMapper.selectList(iq)) {
                ingCount.merge(ri.getRecipeId(), 1, Integer::sum);
            }
        }
        // 创建者昵称
        Map<Long, String> nicknameByOwner = loadOwnerNickname(
                pg.getRecords().stream().map(Recipe::getOwnerId).filter(java.util.Objects::nonNull).toList());

        List<RecipeSummaryVO> list = pg.getRecords().stream().map(r -> {
            RecipeSummaryVO v = new RecipeSummaryVO();
            v.setId(r.getId());
            v.setName(r.getName());
            v.setDescription(r.getDescription());
            v.setCoverImage(r.getCoverImage());
            v.setVisibility(r.getVisibility());
            v.setAuditStatus(r.getAuditStatus());
            v.setVersion(r.getVersion());
            v.setServings(r.getServings());
            v.setOwnerId(r.getOwnerId());
            v.setOwnerNickname(nicknameByOwner.get(r.getOwnerId()));
            v.setIngredientCount(ingCount.getOrDefault(r.getId(), 0));
            v.setCreatedAt(r.getCreatedAt());
            v.setUpdatedAt(r.getUpdatedAt());
            return v;
        }).toList();

        fillSocial(list, ownerId);
        return PageResult.of(pg.getTotal(), pg.getCurrent(), pg.getSize(), list);
    }

    /** 批量填充点赞数/当前用户点赞收藏状态 */
    private void fillSocial(List<RecipeSummaryVO> list, Long userId) {
        if (list == null || list.isEmpty()) return;
        List<Long> ids = list.stream().map(RecipeSummaryVO::getId).toList();
        Map<Long, Long> likeCounts = new HashMap<>();
        for (RecipeLike l : likeMapper.selectList(new LambdaQueryWrapper<RecipeLike>()
                .in(RecipeLike::getRecipeId, ids)
                .eq(RecipeLike::getDeleted, 0))) {
            likeCounts.merge(l.getRecipeId(), 1L, Long::sum);
        }
        Set<Long> likedIds = new HashSet<>();
        Set<Long> favIds = new HashSet<>();
        if (userId != null) {
            for (RecipeLike l : likeMapper.selectList(new LambdaQueryWrapper<RecipeLike>()
                    .in(RecipeLike::getRecipeId, ids).eq(RecipeLike::getUserId, userId)
                    .eq(RecipeLike::getDeleted, 0))) {
                likedIds.add(l.getRecipeId());
            }
            for (Favorite f : favoriteMapper.selectList(new LambdaQueryWrapper<Favorite>()
                    .in(Favorite::getRecipeId, ids).eq(Favorite::getUserId, userId)
                    .eq(Favorite::getDeleted, 0))) {
                favIds.add(f.getRecipeId());
            }
        }
        for (RecipeSummaryVO v : list) {
            v.setLikeCount(likeCounts.getOrDefault(v.getId(), 0L));
            v.setLiked(likedIds.contains(v.getId()));
            v.setFavorited(favIds.contains(v.getId()));
        }
    }

    /** 首页随机推荐：PUBLIC + 审核通过，随机抽取 limit 条 */
    public List<RecipeSummaryVO> random(int limit, Long viewerId) {
        final int n = Math.max(1, Math.min(limit <= 0 ? 12 : limit, 50));
        // 候选池:最近 200 个公开已通过食谱
        LambdaQueryWrapper<Recipe> q = new LambdaQueryWrapper<>();
        q.eq(Recipe::getVisibility, "PUBLIC")
                .eq(Recipe::getAuditStatus, 1)
                .last("ORDER BY updated_at DESC LIMIT 200");
        List<Recipe> pool = recipeMapper.selectList(q);
        if (pool.isEmpty()) {
            return List.of();
        }
        List<Long> poolIds = pool.stream().map(Recipe::getId).toList();

        // 点赞数
        Map<Long, Long> likeCounts = new HashMap<>();
        for (RecipeLike l : likeMapper.selectList(new LambdaQueryWrapper<RecipeLike>()
                .in(RecipeLike::getRecipeId, poolIds)
                .eq(RecipeLike::getDeleted, 0))) {
            likeCounts.merge(l.getRecipeId(), 1L, Long::sum);
        }
        // 我关注的人
        Set<Long> followedOwners = new HashSet<>();
        if (viewerId != null) {
            for (com.palatophil.module.social.entity.FollowRelation fr : followMapper.selectList(
                    new LambdaQueryWrapper<com.palatophil.module.social.entity.FollowRelation>()
                            .eq(com.palatophil.module.social.entity.FollowRelation::getFollowerId, viewerId)
                            .eq(com.palatophil.module.social.entity.FollowRelation::getDeleted, 0))) {
                followedOwners.add(fr.getFolloweeId());
            }
        }

        // 评分:点赞×2 + 关注作者×5 + 随机打散(0~1)
        Map<Long, Double> score = new HashMap<>();
        for (Recipe r : pool) {
            double s = likeCounts.getOrDefault(r.getId(), 0L) * 2.0
                    + (r.getOwnerId() != null && followedOwners.contains(r.getOwnerId()) ? 5.0 : 0.0)
                    + Math.random();
            score.put(r.getId(), s);
        }
        List<Recipe> records = pool.stream()
                .sorted((a, b) -> Double.compare(score.get(b.getId()), score.get(a.getId())))
                .limit(n)
                .toList();

        Map<Long, Integer> ingCount = new HashMap<>();
        if (!records.isEmpty()) {
            List<Long> ids = records.stream().map(Recipe::getId).toList();
            LambdaQueryWrapper<RecipeIngredient> iq = new LambdaQueryWrapper<>();
            iq.in(RecipeIngredient::getRecipeId, ids);
            for (RecipeIngredient ri : ingredientMapper.selectList(iq)) {
                ingCount.merge(ri.getRecipeId(), 1, Integer::sum);
            }
        }
        Map<Long, String> nicknameByOwner = loadOwnerNickname(
                records.stream().map(Recipe::getOwnerId).filter(java.util.Objects::nonNull).toList());

        List<RecipeSummaryVO> list = records.stream().map(r -> {
            RecipeSummaryVO v = new RecipeSummaryVO();
            v.setId(r.getId());
            v.setName(r.getName());
            v.setDescription(r.getDescription());
            v.setCoverImage(r.getCoverImage());
            v.setVisibility(r.getVisibility());
            v.setAuditStatus(r.getAuditStatus());
            v.setVersion(r.getVersion());
            v.setServings(r.getServings());
            v.setOwnerId(r.getOwnerId());
            v.setOwnerNickname(nicknameByOwner.get(r.getOwnerId()));
            v.setIngredientCount(ingCount.getOrDefault(r.getId(), 0));
            v.setCreatedAt(r.getCreatedAt());
            v.setUpdatedAt(r.getUpdatedAt());
            return v;
        }).toList();
        fillSocial(list, viewerId);
        return list;
    }

    public RecipeVO detail(Long id, Long viewerId) {
        Recipe r = recipeMapper.selectById(id);
        if (r == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "食谱不存在");
        }
        // 私有食谱：仅本人可见
        if ("PRIVATE".equalsIgnoreCase(r.getVisibility())) {
            if (viewerId == null || !viewerId.equals(r.getOwnerId())) {
                throw new BizException(ErrorCode.FORBIDDEN, "该食谱为私有");
            }
        }
        RecipeVO vo = toDetail(r);

        // 食材块
        List<RecipeBlock> blocks = blockMapper.selectList(
                new LambdaQueryWrapper<RecipeBlock>()
                        .eq(RecipeBlock::getRecipeId, id)
                        .orderByAsc(RecipeBlock::getSortOrder));
        // 食材明细
        List<RecipeIngredient> details = ingredientMapper.selectList(
                new LambdaQueryWrapper<RecipeIngredient>()
                        .eq(RecipeIngredient::getRecipeId, id));
        // 标准食材信息（name + category）
        Map<Long, StandardIngredient> ingMap = new HashMap<>();
        if (!details.isEmpty()) {
            List<Long> ingIds = details.stream().map(RecipeIngredient::getIngredientId).toList();
            for (StandardIngredient si : standardIngredientMapper.selectBatchIds(ingIds)) {
                ingMap.put(si.getId(), si);
            }
        }
        // 分组
        Map<Long, List<RecipeIngredient>> byBlock = new HashMap<>();
        for (RecipeIngredient ri : details) {
            byBlock.computeIfAbsent(ri.getBlockId(), k -> new ArrayList<>()).add(ri);
        }

        List<RecipeVO.BlockVO> blockVos = new ArrayList<>();
        for (RecipeBlock b : blocks) {
            RecipeVO.BlockVO bv = new RecipeVO.BlockVO();
            bv.setId(b.getId());
            bv.setName(b.getName());
            bv.setBlockType(b.getBlockType());
            bv.setSortOrder(b.getSortOrder());
            bv.setIngredients(new ArrayList<>());
            for (RecipeIngredient ri : byBlock.getOrDefault(b.getId(), List.of())) {
                RecipeVO.IngredientVO iv = new RecipeVO.IngredientVO();
                iv.setId(ri.getId());
                iv.setIngredientId(ri.getIngredientId());
                iv.setAmountG(ri.getAmountG());
                iv.setNote(ri.getNote());
                StandardIngredient si = ingMap.get(ri.getIngredientId());
                if (si != null) {
                    iv.setIngredientName(si.getName());
                    iv.setCategory(si.getCategory());
                }
                bv.getIngredients().add(iv);
            }
            blockVos.add(bv);
        }
        vo.setBlocks(blockVos);

        // tags
        List<RecipeTagRel> rels = tagRelMapper.selectList(
                new LambdaQueryWrapper<RecipeTagRel>().eq(RecipeTagRel::getRecipeId, id));
        List<RecipeVO.TagVO> tags = new ArrayList<>();
        if (!rels.isEmpty()) {
            List<Long> tagIds = rels.stream().map(RecipeTagRel::getTagId).toList();
            Map<Long, String> nameById = new HashMap<>();
            for (RecipeTag t : tagMapper.selectBatchIds(tagIds)) {
                nameById.put(t.getId(), t.getName());
            }
            for (Long tid : tagIds) {
                RecipeVO.TagVO tv = new RecipeVO.TagVO();
                tv.setId(tid);
                tv.setName(nameById.get(tid));
                tags.add(tv);
            }
        }
        vo.setTags(tags);

        // 社交状态(当前用户视角)
        vo.setLikeCount(likeMapper.selectCount(new LambdaQueryWrapper<RecipeLike>()
                .eq(RecipeLike::getRecipeId, id).eq(RecipeLike::getDeleted, 0)));
        if (viewerId != null) {
            vo.setLiked(likeMapper.selectCount(new LambdaQueryWrapper<RecipeLike>()
                    .eq(RecipeLike::getRecipeId, id).eq(RecipeLike::getUserId, viewerId)
                    .eq(RecipeLike::getDeleted, 0)) > 0);
            vo.setFavorited(favoriteMapper.selectCount(new LambdaQueryWrapper<Favorite>()
                    .eq(Favorite::getRecipeId, id).eq(Favorite::getUserId, viewerId)
                    .eq(Favorite::getDeleted, 0)) > 0);
            vo.setFollowing(followMapper.selectCount(new LambdaQueryWrapper<com.palatophil.module.social.entity.FollowRelation>()
                    .eq(com.palatophil.module.social.entity.FollowRelation::getFollowerId, viewerId)
                    .eq(com.palatophil.module.social.entity.FollowRelation::getFolloweeId, r.getOwnerId())
                    .eq(com.palatophil.module.social.entity.FollowRelation::getDeleted, 0)) > 0);
        }
        return vo;
    }

    /**
     * K 系数换算：实际份数 / 标准份数 = K，各食材换算量 = round(标准量 × K, 1)
     * 数值边界规则见 AmountFormatter（>0 但 <0.1g 按 0.1g 展示）
     */
    public RecipeScaleVO scale(Long id, java.math.BigDecimal actualServings, Long viewerId) {
        RecipeVO vo = detail(id, viewerId);
        int std = (vo.getServings() == null || vo.getServings() <= 0) ? 1 : vo.getServings();
        java.math.BigDecimal stdServings = java.math.BigDecimal.valueOf(std);
        if (actualServings == null || actualServings.signum() <= 0) {
            actualServings = stdServings;
        }
        java.math.BigDecimal k = actualServings.divide(stdServings, 4, java.math.RoundingMode.HALF_UP);

        RecipeScaleVO out = new RecipeScaleVO();
        out.setRecipeId(vo.getId());
        out.setName(vo.getName());
        out.setStandardServings(std);
        out.setActualServings(actualServings);
        out.setK(k);
        out.setKStr(k.toPlainString());

        List<RecipeScaleVO.BlockVO> blockVos = new ArrayList<>();
        for (RecipeVO.BlockVO b : vo.getBlocks()) {
            RecipeScaleVO.BlockVO bv = new RecipeScaleVO.BlockVO();
            bv.setId(b.getId());
            bv.setName(b.getName());
            bv.setBlockType(b.getBlockType());
            bv.setSortOrder(b.getSortOrder());
            List<RecipeScaleVO.IngredientVO> ingVos = new ArrayList<>();
            for (RecipeVO.IngredientVO iv : b.getIngredients()) {
                RecipeScaleVO.IngredientVO ov = new RecipeScaleVO.IngredientVO();
                ov.setIngredientId(iv.getIngredientId());
                ov.setIngredientName(iv.getIngredientName());
                ov.setCategory(iv.getCategory());
                ov.setNote(iv.getNote());
                ov.setStandardAmountG(AmountFormatter.roundToTenth(iv.getAmountG()));
                ov.setAmountG(KCalculator.apply(iv.getAmountG(), k));
                ingVos.add(ov);
            }
            bv.setIngredients(ingVos);
            blockVos.add(bv);
        }
        out.setBlocks(blockVos);
        return out;
    }

    @Transactional
    public RecipeVO create(RecipeSaveRequest req, Long ownerId) {
        validate(req);
        verifyIngredients(req);

        Recipe r = new Recipe();
        r.setName(req.getName().trim());
        r.setDescription(req.getDescription());
        r.setCoverImage(req.getCoverImage());
        r.setVisibility(StringUtils.hasText(req.getVisibility()) ? req.getVisibility().toUpperCase() : "PRIVATE");
        r.setAuditStatus("PUBLIC".equalsIgnoreCase(r.getVisibility()) ? 0 : 1);
        r.setVersion(1);
        r.setServings(req.getServings());
        r.setOwnerId(ownerId);
        recipeMapper.insert(r);

        saveBlocks(r.getId(), req.getBlocks());
        saveTags(r.getId(), req.getTagIds(), r.getVisibility(), ownerId);
        saveVersionSnapshot(r.getId(), r.getVersion(), req, ownerId);
        return detail(r.getId(), ownerId);
    }

    @Transactional
    public RecipeVO update(Long id, RecipeSaveRequest req, Long operatorId, boolean isAdmin) {
        Recipe r = recipeMapper.selectById(id);
        if (r == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "食谱不存在");
        }
        if (r.getOwnerId() == null || !r.getOwnerId().equals(operatorId)) {
            if (!isAdmin) {
                throw new BizException(ErrorCode.FORBIDDEN, "只能修改自己的食谱");
            }
        }
        validate(req);
        verifyIngredients(req);

        r.setName(req.getName().trim());
        r.setDescription(req.getDescription());
        r.setCoverImage(req.getCoverImage());
        if (StringUtils.hasText(req.getVisibility())) {
            r.setVisibility(req.getVisibility().toUpperCase());
        }
        // 重新提交审核
        r.setAuditStatus("PUBLIC".equalsIgnoreCase(r.getVisibility()) ? 0 : 1);
        r.setVersion(r.getVersion() == null ? 1 : r.getVersion() + 1);
        r.setServings(req.getServings());
        recipeMapper.updateById(r);

        // 清旧块 / 食材
        blockMapper.delete(new LambdaQueryWrapper<RecipeBlock>().eq(RecipeBlock::getRecipeId, id));
        ingredientMapper.delete(new LambdaQueryWrapper<RecipeIngredient>().eq(RecipeIngredient::getRecipeId, id));
        tagRelMapper.delete(new LambdaQueryWrapper<RecipeTagRel>().eq(RecipeTagRel::getRecipeId, id));

        saveBlocks(id, req.getBlocks());
        saveTags(id, req.getTagIds(), r.getVisibility(), r.getOwnerId());
        saveVersionSnapshot(id, r.getVersion(), req, operatorId);

        return detail(id, operatorId);
    }

    @Transactional
    public void delete(Long id, Long operatorId, boolean isAdmin) {
        Recipe r = recipeMapper.selectById(id);
        if (r == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "食谱不存在");
        }
        if (r.getOwnerId() == null || !r.getOwnerId().equals(operatorId)) {
            if (!isAdmin) {
                throw new BizException(ErrorCode.FORBIDDEN, "只能删除自己的食谱");
            }
        }
        recipeMapper.deleteById(id);
        blockMapper.delete(new LambdaQueryWrapper<RecipeBlock>().eq(RecipeBlock::getRecipeId, id));
        ingredientMapper.delete(new LambdaQueryWrapper<RecipeIngredient>().eq(RecipeIngredient::getRecipeId, id));
        tagRelMapper.delete(new LambdaQueryWrapper<RecipeTagRel>().eq(RecipeTagRel::getRecipeId, id));
    }

    @Transactional
    public RecipeVO copy(Long sourceId, Long operatorId) {
        Recipe src = recipeMapper.selectById(sourceId);
        if (src == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "源食谱不存在");
        }
        // 拷贝主表
        Recipe copy = new Recipe();
        copy.setName(src.getName() + " (副本)");
        copy.setDescription(src.getDescription());
        copy.setCoverImage(src.getCoverImage());
        copy.setSourceRecipeId(src.getId());
        copy.setOwnerId(operatorId);
        copy.setVisibility("PRIVATE");
        copy.setAuditStatus(1);
        copy.setVersion(1);
        copy.setServings(src.getServings());
        recipeMapper.insert(copy);

        // 拷贝块 + 明细
        List<RecipeBlock> blocks = blockMapper.selectList(
                new LambdaQueryWrapper<RecipeBlock>().eq(RecipeBlock::getRecipeId, sourceId));
        Map<Long, Long> blockIdMap = new HashMap<>();
        for (RecipeBlock b : blocks) {
            RecipeBlock nb = new RecipeBlock();
            nb.setRecipeId(copy.getId());
            nb.setName(b.getName());
            nb.setBlockType(b.getBlockType());
            nb.setSortOrder(b.getSortOrder());
            blockMapper.insert(nb);
            blockIdMap.put(b.getId(), nb.getId());
        }
        List<RecipeIngredient> details = ingredientMapper.selectList(
                new LambdaQueryWrapper<RecipeIngredient>().eq(RecipeIngredient::getRecipeId, sourceId));
        for (RecipeIngredient ri : details) {
            RecipeIngredient ni = new RecipeIngredient();
            ni.setRecipeId(copy.getId());
            ni.setBlockId(blockIdMap.get(ri.getBlockId()));
            ni.setIngredientId(ri.getIngredientId());
            ni.setAmountG(ri.getAmountG());
            ni.setNote(ri.getNote());
            ingredientMapper.insert(ni);
        }
        // 标签
        List<RecipeTagRel> rels = tagRelMapper.selectList(
                new LambdaQueryWrapper<RecipeTagRel>().eq(RecipeTagRel::getRecipeId, sourceId));
        for (RecipeTagRel r : rels) {
            RecipeTagRel nr = new RecipeTagRel();
            nr.setRecipeId(copy.getId());
            nr.setTagId(r.getTagId());
            tagRelMapper.insert(nr);
        }
        return detail(copy.getId(), operatorId);
    }

    // -- helpers -----------------------------------------------------------------

    /**
     * 审核食谱（管理员）：0=待审核 1=通过 2=拒绝
     */
    @Transactional
    public RecipeVO audit(Long id, Integer status) {
        if (status == null || (status != 0 && status != 1 && status != 2)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "auditStatus 必须是 0/1/2");
        }
        Recipe r = recipeMapper.selectById(id);
        if (r == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "食谱不存在");
        }
        r.setAuditStatus(status);
        recipeMapper.updateById(r);
        return detail(id, null);
    }

    private void validate(RecipeSaveRequest req) {
        if (req.getBlocks() == null || req.getBlocks().isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "至少提交 1 个食材块");
        }
        if (StringUtils.hasText(req.getVisibility())
                && !VIS.contains(req.getVisibility().toUpperCase())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "visibility 必须是 PRIVATE 或 PUBLIC");
        }
        for (RecipeSaveRequest.BlockInput b : req.getBlocks()) {
            if (StringUtils.hasText(b.getBlockType()) && !BTYPES.contains(b.getBlockType().toUpperCase())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "blockType 必须是 SINGLE 或 MULTI");
            }
            if (b.getIngredients() == null || b.getIngredients().isEmpty()) {
                throw new BizException(ErrorCode.BAD_REQUEST, "块「" + b.getName() + "」至少 1 个食材");
            }
        }
    }

    private void verifyIngredients(RecipeSaveRequest req) {
        Set<Long> ids = new HashSet<>();
        for (RecipeSaveRequest.BlockInput b : req.getBlocks()) {
            for (RecipeSaveRequest.BlockInput.IngredientInput in : b.getIngredients()) {
                if (in.getIngredientId() != null) {
                    ids.add(in.getIngredientId());
                }
            }
        }
        if (ids.isEmpty()) {
            return;
        }
        // 转成 List<Long>（selectBatchIds 对 Set 拼接有时会出错）
        List<Long> idList = new ArrayList<>(ids);
        List<StandardIngredient> existing = standardIngredientMapper.selectBatchIds(idList);
        if (existing.size() != idList.size()) {
            throw new BizException(ErrorCode.NOT_FOUND, "部分食材不存在或已删除");
        }
    }

    private void saveBlocks(Long recipeId, List<RecipeSaveRequest.BlockInput> blocks) {
        for (RecipeSaveRequest.BlockInput b : blocks) {
            RecipeBlock block = new RecipeBlock();
            block.setRecipeId(recipeId);
            block.setName(b.getName() == null || b.getName().isBlank() ? "主料" : b.getName().trim());
            block.setBlockType(StringUtils.hasText(b.getBlockType()) ? b.getBlockType().toUpperCase() : "SINGLE");
            block.setSortOrder(b.getSortOrder() == null ? 0 : b.getSortOrder());
            blockMapper.insert(block);

            for (RecipeSaveRequest.BlockInput.IngredientInput in : b.getIngredients()) {
                RecipeIngredient ri = new RecipeIngredient();
                ri.setRecipeId(recipeId);
                ri.setBlockId(block.getId());
                ri.setIngredientId(in.getIngredientId());
                ri.setAmountG(in.getAmountG());
                ri.setNote(in.getNote());
                ingredientMapper.insert(ri);
            }
        }
    }

    /** 转让孤儿食谱给用户(仅管理员) */
    @Transactional
    public RecipeVO transfer(Long recipeId, Long toUserId, Long adminId) {
        Recipe r = recipeMapper.selectById(recipeId);
        if (r == null || r.getDeleted() == 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "食谱不存在");
        }
        if (r.getOwnerId() != null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "仅孤儿食谱可转让");
        }
        SysUser target = userMapper.selectById(toUserId);
        if (target == null || target.getDeleted() == 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "目标用户不存在");
        }
        r.setOwnerId(toUserId);
        recipeMapper.updateById(r);
        return detail(recipeId, toUserId);
    }

    // === 版本快照 ===

    private void saveVersionSnapshot(Long recipeId, Integer version, RecipeSaveRequest req, Long operatorId) {
        try {
            var snap = new java.util.HashMap<String, Object>();
            snap.put("name", req.getName());
            snap.put("description", req.getDescription());
            snap.put("servings", req.getServings());
            snap.put("visibility", req.getVisibility());
            snap.put("blocks", req.getBlocks());
            snap.put("tagIds", req.getTagIds());
            var entity = new com.palatophil.module.recipe.entity.RecipeVersionSnapshot();
            entity.setRecipeId(recipeId);
            entity.setVersion(version == null ? 1 : version);
            entity.setSnapshot(objectMapper.writeValueAsString(snap));
            entity.setCreatedBy(operatorId);
            versionSnapshotMapper.insert(entity);
        } catch (Exception e) {
            log.warn("版本快照写入失败(不影响保存): recipeId={} {}", recipeId, e.getMessage());
        }
    }

    /** 版本列表(私有谱仅本人可看) */
    public List<Map<String, Object>> versions(Long recipeId, Long viewerId) {
        ensureVisible(recipeId, viewerId);
        List<com.palatophil.module.recipe.entity.RecipeVersionSnapshot> snaps =
                versionSnapshotMapper.selectList(new LambdaQueryWrapper<com.palatophil.module.recipe.entity.RecipeVersionSnapshot>()
                        .eq(com.palatophil.module.recipe.entity.RecipeVersionSnapshot::getRecipeId, recipeId)
                        .eq(com.palatophil.module.recipe.entity.RecipeVersionSnapshot::getDeleted, 0)
                        .orderByDesc(com.palatophil.module.recipe.entity.RecipeVersionSnapshot::getVersion));
        List<Map<String, Object>> out = new ArrayList<>();
        for (var sn : snaps) {
            Map<String, Object> m = new HashMap<>();
            m.put("version", sn.getVersion());
            m.put("createdAt", sn.getCreatedAt() != null ? sn.getCreatedAt().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) : null);
            out.add(m);
        }
        return out;
    }

    /** 单个版本快照内容 */
    public Map<String, Object> versionDetail(Long recipeId, Integer version, Long viewerId) {
        ensureVisible(recipeId, viewerId);
        var sn = versionSnapshotMapper.selectOne(new LambdaQueryWrapper<com.palatophil.module.recipe.entity.RecipeVersionSnapshot>()
                .eq(com.palatophil.module.recipe.entity.RecipeVersionSnapshot::getRecipeId, recipeId)
                .eq(com.palatophil.module.recipe.entity.RecipeVersionSnapshot::getVersion, version)
                .eq(com.palatophil.module.recipe.entity.RecipeVersionSnapshot::getDeleted, 0)
                .last("LIMIT 1"));
        if (sn == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "该版本快照不存在");
        }
        try {
            return objectMapper.readValue(sn.getSnapshot(), Map.class);
        } catch (Exception e) {
            throw new BizException(ErrorCode.BAD_REQUEST, "快照解析失败");
        }
    }

    /** 回滚:把旧快照内容作为一次新保存,版本号继续 +1 */
    @Transactional
    public RecipeVO rollback(Long recipeId, Integer version, Long operatorId, boolean isAdmin) {
        Recipe r = recipeMapper.selectById(recipeId);
        if (r == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "食谱不存在");
        }
        if (!r.getOwnerId().equals(operatorId) && !isAdmin) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能回滚自己的食谱");
        }
        Map<String, Object> snap = versionDetail(recipeId, version, operatorId);
        RecipeSaveRequest req = new RecipeSaveRequest();
        req.setName((String) snap.get("name"));
        req.setDescription((String) snap.get("description"));
        Object servings = snap.get("servings");
        req.setServings(servings == null ? 1 : ((Number) servings).intValue());
        req.setVisibility((String) snap.get("visibility"));
        req.setTagIds(((List<Number>) snap.getOrDefault("tagIds", List.of()))
                .stream().map(Number::longValue).toList());
        // blocks: Map 结构反序列化为 RecipeSaveRequest.BlockInput
        List<Map<String, Object>> blockMaps = (List<Map<String, Object>>) snap.getOrDefault("blocks", List.of());
        List<RecipeSaveRequest.BlockInput> blocks = new ArrayList<>();
        for (Map<String, Object> bm : blockMaps) {
            RecipeSaveRequest.BlockInput bi = new RecipeSaveRequest.BlockInput();
            bi.setName((String) bm.get("name"));
            bi.setBlockType((String) bm.get("blockType"));
            Object sortOrder = bm.get("sortOrder");
            bi.setSortOrder(sortOrder == null ? 0 : ((Number) sortOrder).intValue());
            List<Map<String, Object>> ingMaps = (List<Map<String, Object>>) bm.getOrDefault("ingredients", List.of());
            List<RecipeSaveRequest.BlockInput.IngredientInput> ings = new ArrayList<>();
            for (Map<String, Object> im : ingMaps) {
                RecipeSaveRequest.BlockInput.IngredientInput ii = new RecipeSaveRequest.BlockInput.IngredientInput();
                ii.setIngredientId(((Number) im.get("ingredientId")).longValue());
                ii.setAmountG(new java.math.BigDecimal(String.valueOf(im.get("amountG"))));
                ii.setNote((String) im.get("note"));
                ings.add(ii);
            }
            bi.setIngredients(ings);
            blocks.add(bi);
        }
        req.setBlocks(blocks);
        return update(recipeId, req, operatorId, isAdmin);
    }

    private void ensureVisible(Long recipeId, Long viewerId) {
        Recipe r = recipeMapper.selectById(recipeId);
        if (r == null || r.getDeleted() == 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "食谱不存在");
        }
        if ("PRIVATE".equalsIgnoreCase(r.getVisibility())
                && (viewerId == null || !viewerId.equals(r.getOwnerId()))) {
            throw new BizException(ErrorCode.FORBIDDEN, "该食谱为私有");
        }
    }

    private void saveTags(Long recipeId, List<Long> tagIds, String visibility, Long ownerId) {
        if (tagIds == null || tagIds.isEmpty()) {
            return;
        }
        // 去重
        List<Long> distinct = tagIds.stream().distinct().toList();
        List<RecipeTag> tags = tagMapper.selectBatchIds(distinct);
        if (tags.size() != distinct.size()) {
            throw new BizException(ErrorCode.NOT_FOUND, "部分标签不存在");
        }
        // 公开食谱只能使用公共标签;私人标签仅创建者自己的私有食谱可用
        for (RecipeTag t : tags) {
            if ("PRIVATE".equalsIgnoreCase(t.getTagScope())) {
                if ("PUBLIC".equalsIgnoreCase(visibility)) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "公开食谱只能使用公共标签");
                }
                if (ownerId == null || t.getCreatorId() == null || !t.getCreatorId().equals(ownerId)) {
                    throw new BizException(ErrorCode.FORBIDDEN, "私人标签「" + t.getName() + "」不属于你");
                }
            }
        }
        for (Long tid : distinct) {
            RecipeTagRel rel = new RecipeTagRel();
            rel.setRecipeId(recipeId);
            rel.setTagId(tid);
            tagRelMapper.insert(rel);
        }
    }

    private Map<Long, String> loadOwnerNickname(List<Long> ownerIds) {
        if (ownerIds.isEmpty()) return new HashMap<>(); // 可变空 Map:容忍 ownerId 为 null(孤儿食谱)
        Map<Long, String> map = new HashMap<>();
        for (SysUser u : userMapper.selectBatchIds(ownerIds)) {
            map.put(u.getId(), u.getNickname());
        }
        return map;
    }

    private RecipeVO toDetail(Recipe r) {
        RecipeVO vo = new RecipeVO();
        vo.setId(r.getId());
        vo.setName(r.getName());
        vo.setDescription(r.getDescription());
        vo.setCoverImage(r.getCoverImage());
        vo.setSourceRecipeId(r.getSourceRecipeId());
        vo.setOwnerId(r.getOwnerId());
        vo.setVisibility(r.getVisibility());
        vo.setAuditStatus(r.getAuditStatus());
        vo.setVersion(r.getVersion());
        vo.setServings(r.getServings());
        vo.setCreatedAt(r.getCreatedAt() == null ? null : r.getCreatedAt().toString());
        vo.setUpdatedAt(r.getUpdatedAt() == null ? null : r.getUpdatedAt().toString());
        if (r.getOwnerId() != null) {
            SysUser u = userMapper.selectById(r.getOwnerId());
            if (u != null) vo.setOwnerNickname(u.getNickname());
        }
        return vo;
    }
}
