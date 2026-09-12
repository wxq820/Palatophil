package com.palatophil.module.order.controller;

import com.palatophil.common.PageResult;
import com.palatophil.common.Result;
import com.palatophil.module.order.dto.OrderVO;
import com.palatophil.module.order.service.OrderService;
import com.palatophil.security.JwtAuthFilter;
import com.palatophil.security.LoginUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;

@Tag(name = "采购单")
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService service;

    @Operation(summary = "从会话生成合并采购单(仅会话创建者,会话需已关闭)")
    @PostMapping("/generate")
    public Result<OrderVO> generate(@RequestBody Map<String, Long> body, HttpServletRequest request) {
        LoginUser u = (LoginUser) request.getAttribute(JwtAuthFilter.USER_ATTR);
        if (u == null) {
            return Result.fail(com.palatophil.common.ErrorCode.UNAUTHORIZED, "请先登录");
        }
        Long sessionId = body.get("sessionId");
        if (sessionId == null) {
            return Result.fail(com.palatophil.common.ErrorCode.BAD_REQUEST, "缺少 sessionId");
        }
        return Result.ok(service.generate(sessionId, u.getUserId()));
    }

    @Operation(summary = "我的采购单列表")
    @GetMapping("/my")
    public Result<PageResult<OrderVO>> my(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") long size,
            HttpServletRequest request) {
        LoginUser u = (LoginUser) request.getAttribute(JwtAuthFilter.USER_ATTR);
        if (u == null) {
            return Result.fail(com.palatophil.common.ErrorCode.UNAUTHORIZED, "请先登录");
        }
        return Result.ok(service.my(page, size, u.getUserId()));
    }

    @Operation(summary = "全部采购单(仅管理员)")
    @GetMapping("/all")
    public Result<PageResult<OrderVO>> all(
            @RequestParam(defaultValue = "1") long page,
            @RequestParam(defaultValue = "20") long size,
            HttpServletRequest request) {
        LoginUser u = (LoginUser) request.getAttribute(JwtAuthFilter.USER_ATTR);
        if (u == null) {
            return Result.fail(com.palatophil.common.ErrorCode.UNAUTHORIZED, "请先登录");
        }
        if (!"ADMIN".equalsIgnoreCase(u.getRole())) {
            return Result.fail(com.palatophil.common.ErrorCode.FORBIDDEN, "仅管理员可查看全部采购单");
        }
        return Result.ok(service.all(page, size));
    }

    @Operation(summary = "采购单详情(含条目)")
    @GetMapping("/{id}")
    public Result<OrderVO> detail(@PathVariable Long id, HttpServletRequest request) {
        LoginUser u = (LoginUser) request.getAttribute(JwtAuthFilter.USER_ATTR);
        if (u == null) {
            return Result.fail(com.palatophil.common.ErrorCode.UNAUTHORIZED, "请先登录");
        }
        return Result.ok(service.detail(id, u.getUserId()));
    }

    @Operation(summary = "更新条目:单价(元/500g)和/或已购勾选")
    @PutMapping("/{id}/items/{itemId}")
    public Result<OrderVO> updateItem(
            @PathVariable Long id,
            @PathVariable Long itemId,
            @RequestBody Map<String, Object> body,
            HttpServletRequest request) {
        LoginUser u = (LoginUser) request.getAttribute(JwtAuthFilter.USER_ATTR);
        if (u == null) {
            return Result.fail(com.palatophil.common.ErrorCode.UNAUTHORIZED, "请先登录");
        }
        BigDecimal unitPrice = body.get("unitPrice") == null ? null
                : new BigDecimal(String.valueOf(body.get("unitPrice")));
        Integer purchased = body.get("purchased") == null ? null
                : Integer.valueOf(String.valueOf(body.get("purchased")));
        return Result.ok(service.updateItem(id, itemId, unitPrice, purchased, u.getUserId()));
    }

    @Operation(summary = "新建空采购单(不经会话)")
    @PostMapping
    public Result<OrderVO> create(@RequestBody(required = false) java.util.Map<String, String> body,
                                  HttpServletRequest request) {
        LoginUser u = (LoginUser) request.getAttribute(JwtAuthFilter.USER_ATTR);
        if (u == null) {
            return Result.fail(com.palatophil.common.ErrorCode.UNAUTHORIZED, "请先登录");
        }
        String title = body == null ? null : body.get("title");
        return Result.ok(service.createEmpty(u.getUserId(), title));
    }

    @Operation(summary = "并入食材条目(同食材累加,仅 OPEN 可并入)")
    @PostMapping("/{id}/merge-items")
    public Result<OrderVO> mergeItems(@PathVariable Long id,
                                      @RequestBody java.util.Map<String, Object> body,
                                      HttpServletRequest request) {
        LoginUser u = (LoginUser) request.getAttribute(JwtAuthFilter.USER_ATTR);
        if (u == null) {
            return Result.fail(com.palatophil.common.ErrorCode.UNAUTHORIZED, "请先登录");
        }
        @SuppressWarnings("unchecked")
        java.util.List<java.util.Map<String, Object>> raw = (java.util.List<java.util.Map<String, Object>>) body.get("items");
        java.util.List<com.palatophil.module.algorithm.core.IngredientMerger.Item> items = new java.util.ArrayList<>();
        if (raw != null) {
            for (java.util.Map<String, Object> m : raw) {
                items.add(new com.palatophil.module.algorithm.core.IngredientMerger.Item(
                        Long.valueOf(String.valueOf(m.get("ingredientId"))),
                        new BigDecimal(String.valueOf(m.get("amountG")))));
            }
        }
        return Result.ok(service.mergeItems(id, items, u.getUserId()));
    }

    @Operation(summary = "状态流转:OPEN→CONFIRMED→ARCHIVED")
    @PutMapping("/{id}/status")
    public Result<OrderVO> updateStatus(
            @PathVariable Long id,
            @RequestBody Map<String, String> body,
            HttpServletRequest request) {
        LoginUser u = (LoginUser) request.getAttribute(JwtAuthFilter.USER_ATTR);
        if (u == null) {
            return Result.fail(com.palatophil.common.ErrorCode.UNAUTHORIZED, "请先登录");
        }
        return Result.ok(service.updateStatus(id, body.get("status"), u.getUserId()));
    }
}
