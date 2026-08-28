package com.palatophil.module.coop.controller;

import com.palatophil.common.Result;
import com.palatophil.module.coop.dto.*;
import com.palatophil.module.coop.service.DraftService;
import com.palatophil.module.coop.service.SessionService;
import com.palatophil.security.JwtAuthFilter;
import com.palatophil.security.LoginUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "协同会话")
@RestController
@RequestMapping("/api/sessions")
@RequiredArgsConstructor
public class CoopSessionController {

    private final SessionService sessionService;
    private final DraftService draftService;

    @Operation(summary = "创建会话（登录用户）")
    @PostMapping
    public Result<SessionVO> create(@Valid @RequestBody SessionCreateRequest req,
                                   HttpServletRequest request) {
        LoginUser u = getLoginUser(request);
        return Result.ok(sessionService.create(req, u));
    }

    @Operation(summary = "加入会话（分享 Token）")
    @PostMapping("/join")
    public Result<SessionVO> join(@Valid @RequestBody SessionJoinRequest req,
                                 HttpServletRequest request) {
        LoginUser u = getLoginUserOrNull(request);
        return Result.ok(sessionService.join(req.getShareToken(), u, req.getNickname()));
    }

    @Operation(summary = "离开会话")
    @PostMapping("/{id}/leave")
    public Result<Void> leave(@PathVariable Long id, HttpServletRequest request) {
        LoginUser u = getLoginUserOrNull(request);
        if (u != null) {
            sessionService.leave(id, u.getUserId());
        }
        return Result.ok();
    }

    @Operation(summary = "关闭会话（仅创建者）")
    @PostMapping("/{id}/close")
    public Result<SessionVO> close(@PathVariable Long id, HttpServletRequest request) {
        LoginUser u = getLoginUser(request);
        return Result.ok(sessionService.close(id, u));
    }

    @Operation(summary = "获取会话详情")
    @GetMapping("/{id}")
    public Result<SessionVO> get(@PathVariable Long id) {
        return Result.ok(sessionService.get(id));
    }

    @Operation(summary = "我的会话列表")
    @GetMapping("/my")
    public Result<List<SessionVO>> myList(HttpServletRequest request) {
        LoginUser u = getLoginUser(request);
        return Result.ok(sessionService.myList(u.getUserId()));
    }

    @Operation(summary = "获取会话成员列表")
    @GetMapping("/{id}/members")
    public Result<List<MemberVO>> members(@PathVariable Long id) {
        return Result.ok(sessionService.getOnlineMembers(id));
    }

    @Operation(summary = "保存草稿（自动暂存，Redis+定期DB）")
    @PostMapping("/{id}/draft")
    public Result<Void> saveDraft(@PathVariable Long id,
                                  @Valid @RequestBody DraftSaveRequest req,
                                  HttpServletRequest request) {
        LoginUser u = getLoginUserOrNull(request);
        if (u != null) {
            draftService.saveDraft(id, u.getUserId(), req.getDraftPayload());
        }
        return Result.ok();
    }

    @Operation(summary = "提交草稿（强制落DB）")
    @PostMapping("/{id}/draft/commit")
    public Result<Void> commitDraft(@PathVariable Long id,
                                   @Valid @RequestBody DraftSaveRequest req,
                                   HttpServletRequest request) {
        LoginUser u = getLoginUserOrNull(request);
        if (u != null) {
            draftService.commitDraft(id, u.getUserId(), req.getDraftPayload());
        }
        return Result.ok();
    }

    @Operation(summary = "获取草稿（优先Redis，兜底DB）")
    @GetMapping("/{id}/draft")
    public Result<String> getDraft(@PathVariable Long id, HttpServletRequest request) {
        LoginUser u = getLoginUserOrNull(request);
        String payload = (u != null) ? draftService.getDraft(id, u.getUserId()) : null;
        return Result.ok(payload);
    }

    @Operation(summary = "删除草稿")
    @DeleteMapping("/{id}/draft")
    public Result<Void> deleteDraft(@PathVariable Long id, HttpServletRequest request) {
        LoginUser u = getLoginUserOrNull(request);
        if (u != null) {
            draftService.deleteDraft(id, u.getUserId());
        }
        return Result.ok();
    }

    // -- helpers -----------------------------------------------------------

    private LoginUser getLoginUser(HttpServletRequest request) {
        LoginUser u = (LoginUser) request.getAttribute(JwtAuthFilter.USER_ATTR);
        if (u == null) {
            throw new com.palatophil.common.BizException(
                    com.palatophil.common.ErrorCode.UNAUTHORIZED, "请先登录");
        }
        return u;
    }

    private LoginUser getLoginUserOrNull(HttpServletRequest request) {
        return (LoginUser) request.getAttribute(JwtAuthFilter.USER_ATTR);
    }
}
