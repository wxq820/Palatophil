package com.palatophil.module.order.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.palatophil.common.BizException;
import com.palatophil.common.ErrorCode;
import com.palatophil.common.PageResult;
import com.palatophil.module.algorithm.core.AmountFormatter;
import com.palatophil.module.algorithm.core.IngredientMerger;
import com.palatophil.module.coop.entity.CoopSession;
import com.palatophil.module.coop.entity.CoopSessionDraft;
import com.palatophil.module.coop.mapper.CoopSessionDraftMapper;
import com.palatophil.module.coop.mapper.CoopSessionMapper;
import com.palatophil.module.ingredient.entity.StandardIngredient;
import com.palatophil.module.ingredient.mapper.StandardIngredientMapper;
import com.palatophil.module.order.dto.OrderVO;
import com.palatophil.module.order.entity.PrepOrder;
import com.palatophil.module.order.entity.PrepOrderItem;
import com.palatophil.module.order.mapper.PrepOrderItemMapper;
import com.palatophil.module.order.mapper.PrepOrderMapper;
import com.palatophil.module.recipe.entity.RecipeBlock;
import com.palatophil.module.recipe.entity.RecipeIngredient;
import com.palatophil.module.recipe.mapper.RecipeBlockMapper;
import com.palatophil.module.recipe.mapper.RecipeIngredientMapper;
import com.palatophil.module.user.entity.SysUser;
import com.palatophil.module.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private static final DateTimeFormatter DTF = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Set<String> STATUSES = Set.of("OPEN", "CONFIRMED", "ARCHIVED");

    private final PrepOrderMapper orderMapper;
    private final PrepOrderItemMapper itemMapper;
    private final CoopSessionMapper sessionMapper;
    private final CoopSessionDraftMapper draftMapper;
    private final com.palatophil.module.recipe.mapper.RecipeMapper recipeMapper;
    private final RecipeBlockMapper blockMapper;
    private final RecipeIngredientMapper recipeIngredientMapper;
    private final StandardIngredientMapper standardIngredientMapper;
    private final SysUserMapper userMapper;
    private final ObjectMapper objectMapper;

    /**
     * 从会话生成合并采购单:
     * 汇总各成员已提交草稿的调整量按食材去重累加;无任何草稿时回退标准菜谱量(K=1)
     */
    @Transactional
    public OrderVO generate(Long sessionId, Long userId) {
        CoopSession s = sessionMapper.selectById(sessionId);
        if (s == null || s.getDeleted() == 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "会话不存在");
        }
        if (!userId.equals(s.getOwnerId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅会话创建者可生成采购单");
        }
        if (!"CLOSED".equals(s.getStatus())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请先关闭会话再生成采购单");
        }

        PrepOrder existing = findSessionOrder(sessionId, "OPEN");
        if (existing != null) {
            // 重新生成:覆盖未确认的旧清单
            List<PrepOrderItem> oldItems = itemMapper.selectList(new LambdaQueryWrapper<PrepOrderItem>()
                    .eq(PrepOrderItem::getOrderId, existing.getId()));
            for (PrepOrderItem it : oldItems) {
                itemMapper.deleteById(it.getId());
            }
            orderMapper.deleteById(existing.getId());
        }
        if (findSessionOrder(sessionId, "CONFIRMED") != null || findSessionOrder(sessionId, "ARCHIVED") != null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "该会话已生成过确认清单,不可重新生成");
        }

        // 合并各成员草稿
        List<IngredientMerger.Item> merged = new ArrayList<>();
        int draftCount = 0;
        List<CoopSessionDraft> drafts = draftMapper.selectList(new LambdaQueryWrapper<CoopSessionDraft>()
                .eq(CoopSessionDraft::getSessionId, sessionId)
                .eq(CoopSessionDraft::getDeleted, 0));
        for (CoopSessionDraft d : drafts) {
            List<IngredientMerger.Item> items = parseDraft(d.getDraftPayload());
            if (!items.isEmpty()) {
                draftCount++;
                merged.addAll(items);
            }
        }
        if (merged.isEmpty()) {
            // 回退:会话食谱标准量
            merged.addAll(standardItemsOf(s.getRecipeId()));
        }

        Map<Long, BigDecimal> totals = IngredientMerger.merge(merged);

        PrepOrder order = new PrepOrder();
        order.setSessionId(sessionId);
        order.setOwnerId(s.getOwnerId());
        order.setTitle(s.getTitle() == null ? "采购清单" : s.getTitle() + " · 采购清单");
        order.setStatus("OPEN");
        order.setTotalCost(BigDecimal.ZERO);
        order.setActualCost(BigDecimal.ZERO);
        orderMapper.insert(order);

        List<PrepOrderItem> items = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal> e : totals.entrySet()) {
            BigDecimal amount = AmountFormatter.roundToTenth(e.getValue());
            if (amount.signum() <= 0) continue;
            PrepOrderItem it = new PrepOrderItem();
            it.setOrderId(order.getId());
            it.setIngredientId(e.getKey());
            it.setAmountG(amount);
            it.setUnitPrice(BigDecimal.ZERO);
            it.setSubtotal(BigDecimal.ZERO);
            it.setPurchased(0);
            itemMapper.insert(it);
            items.add(it);
        }
        log.info("采购单生成: orderId={} session={} drafts={} items={}", order.getId(), sessionId, draftCount, items.size());
        return detail(order.getId(), userId);
    }

    /** 我的采购单列表 */
    public PageResult<OrderVO> my(long page, long size, Long userId) {
        Page<PrepOrder> pg = orderMapper.selectPage(Page.of(page, size),
                new LambdaQueryWrapper<PrepOrder>()
                        .eq(PrepOrder::getOwnerId, userId)
                        .orderByDesc(PrepOrder::getCreatedAt));
        return toPageVO(pg);
    }

    /** 全部采购单(后台管理员) */
    public PageResult<OrderVO> all(long page, long size) {
        Page<PrepOrder> pg = orderMapper.selectPage(Page.of(page, size),
                new LambdaQueryWrapper<PrepOrder>().orderByDesc(PrepOrder::getCreatedAt));
        return toPageVO(pg);
    }

    private PageResult<OrderVO> toPageVO(Page<PrepOrder> pg) {
        List<OrderVO> list = pg.getRecords().stream().map(o -> {
            OrderVO v = new OrderVO();
            v.setId(o.getId());
            v.setSessionId(o.getSessionId());
            v.setOwnerId(o.getOwnerId());
            v.setTitle(o.getTitle());
            v.setStatus(o.getStatus());
            v.setActualCost(o.getActualCost());
            v.setCreatedAt(o.getCreatedAt() != null ? o.getCreatedAt().format(DTF) : null);
            Long cnt = itemMapper.selectCount(new LambdaQueryWrapper<PrepOrderItem>()
                    .eq(PrepOrderItem::getOrderId, o.getId()));
            v.setItemCount(cnt == null ? 0L : cnt);
            return v;
        }).toList();
        return PageResult.of(pg.getTotal(), pg.getCurrent(), pg.getSize(), list);
    }

    /** 详情(创建者或会话成员可见) */
    public OrderVO detail(Long id, Long userId) {
        PrepOrder o = orderMapper.selectById(id);
        if (o == null || o.getDeleted() == 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "采购单不存在");
        }
        // 查看权限:登录即可见(家庭成员共享);修改操作在 mustOwned 中限制为创建者
        SysUser ownerUser = userMapper.selectById(o.getOwnerId());
        String sessionTitle = null;
        if (o.getSessionId() != null) {
            CoopSession s = sessionMapper.selectById(o.getSessionId());
            sessionTitle = s != null ? s.getTitle() : null;
        }

        OrderVO v = new OrderVO();
        v.setId(o.getId());
        v.setSessionId(o.getSessionId());
        v.setSessionTitle(sessionTitle);
        v.setOwnerId(o.getOwnerId());
        v.setOwnerNickname(ownerUser != null ? ownerUser.getNickname() : null);
        v.setTitle(o.getTitle());
        v.setStatus(o.getStatus());
        v.setActualCost(o.getActualCost());
        v.setCreatedAt(o.getCreatedAt() != null ? o.getCreatedAt().format(DTF) : null);

        List<PrepOrderItem> items = itemMapper.selectList(new LambdaQueryWrapper<PrepOrderItem>()
                .eq(PrepOrderItem::getOrderId, o.getId())
                .orderByAsc(PrepOrderItem::getIngredientId));
        Map<Long, StandardIngredient> ingMap = new HashMap<>();
        if (!items.isEmpty()) {
            List<Long> ids = items.stream().map(PrepOrderItem::getIngredientId).toList();
            for (StandardIngredient si : standardIngredientMapper.selectBatchIds(ids)) {
                ingMap.put(si.getId(), si);
            }
        }
        List<OrderVO.ItemVO> itemVos = new ArrayList<>();
        for (PrepOrderItem it : items) {
            OrderVO.ItemVO iv = new OrderVO.ItemVO();
            iv.setId(it.getId());
            iv.setIngredientId(it.getIngredientId());
            StandardIngredient si = ingMap.get(it.getIngredientId());
            iv.setIngredientName(si != null ? si.getName() : "未知食材");
            iv.setCategory(si != null ? si.getCategory() : null);
            iv.setAmountG(it.getAmountG());
            iv.setUnitPrice(it.getUnitPrice());
            iv.setSubtotal(it.getSubtotal());
            iv.setPurchased(it.getPurchased());
            itemVos.add(iv);
        }
        v.setItems(itemVos);
        return v;
    }

    /** 更新条目:单价(元/500g)和/或已购勾选;归档后只读 */
    @Transactional
    public OrderVO updateItem(Long orderId, Long itemId, BigDecimal unitPrice, Integer purchased, Long userId) {
        PrepOrder o = mustOwned(orderId, userId);
        if ("ARCHIVED".equals(o.getStatus())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "已归档清单只读");
        }
        PrepOrderItem it = itemMapper.selectById(itemId);
        if (it == null || !it.getOrderId().equals(orderId) || it.getDeleted() == 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "条目不存在");
        }
        if (unitPrice != null) {
            if (unitPrice.signum() < 0) {
                throw new BizException(ErrorCode.BAD_REQUEST, "单价不能为负");
            }
            it.setUnitPrice(unitPrice.setScale(2, RoundingMode.HALF_UP));
            BigDecimal subtotal = it.getAmountG()
                    .divide(new BigDecimal("500"), 6, RoundingMode.HALF_UP)
                    .multiply(unitPrice)
                    .setScale(2, RoundingMode.HALF_UP);
            it.setSubtotal(unitPrice.signum() == 0 ? BigDecimal.ZERO : subtotal);
        }
        if (purchased != null) {
            it.setPurchased(purchased == 0 ? 0 : 1);
        }
        itemMapper.updateById(it);
        recalcTotal(o);
        return detail(orderId, userId);
    }

    /** 新建空采购单(不经会话,烹饪页/编辑页「添加到采购单」用) */
    @Transactional
    public OrderVO createEmpty(Long userId, String title) {
        PrepOrder o = new PrepOrder();
        o.setOwnerId(userId);
        o.setTitle(org.springframework.util.StringUtils.hasText(title) ? title.trim() : "我的采购单");
        o.setStatus("OPEN");
        o.setTotalCost(BigDecimal.ZERO);
        o.setActualCost(BigDecimal.ZERO);
        orderMapper.insert(o);
        return detail(o.getId(), userId);
    }

    /**
     * 并入食材条目(烹饪页换算结果/食谱标准量):同食材克数累加,仅 OPEN 可并入
     */
    @Transactional
    public OrderVO mergeItems(Long orderId, List<IngredientMerger.Item> items, Long userId) {
        PrepOrder o = mustOwned(orderId, userId);
        if (!"OPEN".equals(o.getStatus())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "仅待确认的采购单可并入,已确认/已归档不可修改");
        }
        for (IngredientMerger.Item item : items) {
            BigDecimal amount = AmountFormatter.roundToTenth(item.getAmount());
            if (item.getIngredientId() == null || amount.signum() <= 0) continue;
            PrepOrderItem existing = itemMapper.selectOne(new LambdaQueryWrapper<PrepOrderItem>()
                    .eq(PrepOrderItem::getOrderId, orderId)
                    .eq(PrepOrderItem::getIngredientId, item.getIngredientId())
                    .eq(PrepOrderItem::getDeleted, 0)
                    .last("LIMIT 1"));
            if (existing != null) {
                existing.setAmountG(AmountFormatter.roundToTenth(existing.getAmountG().add(amount)));
                itemMapper.updateById(existing);
            } else {
                PrepOrderItem it = new PrepOrderItem();
                it.setOrderId(orderId);
                it.setIngredientId(item.getIngredientId());
                it.setAmountG(amount);
                it.setUnitPrice(BigDecimal.ZERO);
                it.setSubtotal(BigDecimal.ZERO);
                it.setPurchased(0);
                itemMapper.insert(it);
            }
        }
        return detail(orderId, userId);
    }

    /** 状态流转:OPEN→CONFIRMED→ARCHIVED */    @Transactional
    public OrderVO updateStatus(Long orderId, String status, Long userId) {
        PrepOrder o = mustOwned(orderId, userId);
        if (!STATUSES.contains(status)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "非法状态");
        }
        String cur = o.getStatus();
        boolean valid = ("CONFIRMED".equals(status) && "OPEN".equals(cur))
                || ("ARCHIVED".equals(status) && "CONFIRMED".equals(cur));
        if (!valid) {
            throw new BizException(ErrorCode.BAD_REQUEST, "状态只能 OPEN→CONFIRMED→ARCHIVED 单向流转");
        }
        o.setStatus(status);
        orderMapper.updateById(o);
        return detail(orderId, userId);
    }

    private PrepOrder mustOwned(Long orderId, Long userId) {
        PrepOrder o = orderMapper.selectById(orderId);
        if (o == null || o.getDeleted() == 1) {
            throw new BizException(ErrorCode.NOT_FOUND, "采购单不存在");
        }
        if (!userId.equals(o.getOwnerId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅创建者可操作");
        }
        return o;
    }

    private void recalcTotal(PrepOrder o) {
        List<PrepOrderItem> items = itemMapper.selectList(new LambdaQueryWrapper<PrepOrderItem>()
                .eq(PrepOrderItem::getOrderId, o.getId()));
        BigDecimal sum = items.stream()
                .map(PrepOrderItem::getSubtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        o.setActualCost(sum.setScale(2, RoundingMode.HALF_UP));
        orderMapper.updateById(o);
    }

    private PrepOrder findSessionOrder(Long sessionId, String status) {
        return orderMapper.selectOne(new LambdaQueryWrapper<PrepOrder>()
                .eq(PrepOrder::getSessionId, sessionId)
                .eq(PrepOrder::getStatus, status)
                .eq(PrepOrder::getDeleted, 0)
                .last("LIMIT 1"));
    }

    /** 解析成员草稿 payload: {blocks:[{ingredients:[{ingredientId, amountG}]}]} */
    private List<IngredientMerger.Item> parseDraft(String payload) {
        List<IngredientMerger.Item> out = new ArrayList<>();
        if (payload == null || payload.isBlank()) return out;
        try {
            JsonNode root = objectMapper.readTree(payload);
            JsonNode blocks = root.path("blocks");
            for (JsonNode b : blocks) {
                for (JsonNode ing : b.path("ingredients")) {
                    long ingredientId = ing.path("ingredientId").asLong(0);
                    BigDecimal amount = ing.path("amountG").decimalValue();
                    if (ingredientId > 0 && amount != null && amount.signum() > 0) {
                        out.add(new IngredientMerger.Item(ingredientId, amount));
                    }
                }
            }
        } catch (Exception e) {
            log.warn("草稿解析失败,跳过: {}", e.getMessage());
        }
        return out;
    }

    /** 会话食谱的标准食材量(无草稿回退) */
    private List<IngredientMerger.Item> standardItemsOf(Long recipeId) {
        List<IngredientMerger.Item> out = new ArrayList<>();
        if (recipeId == null) return out;
        List<RecipeBlock> blocks = blockMapper.selectList(new LambdaQueryWrapper<RecipeBlock>()
                .eq(RecipeBlock::getRecipeId, recipeId));
        Set<Long> blockIds = new HashSet<>();
        for (RecipeBlock b : blocks) blockIds.add(b.getId());
        if (blockIds.isEmpty()) return out;
        List<RecipeIngredient> details = recipeIngredientMapper.selectList(
                new LambdaQueryWrapper<RecipeIngredient>()
                        .in(RecipeIngredient::getBlockId, blockIds));
        for (RecipeIngredient ri : details) {
            if (ri.getIngredientId() != null && ri.getAmountG() != null && ri.getAmountG().signum() > 0) {
                out.add(new IngredientMerger.Item(ri.getIngredientId(), ri.getAmountG()));
            }
        }
        return out;
    }
}
