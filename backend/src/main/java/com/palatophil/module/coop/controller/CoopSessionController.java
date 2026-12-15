package com.palatophil.module.coop.controller;

import com.palatophil.common.Result;
import com.palatophil.module.coop.dto.*;
import com.palatophil.module.coop.entity.SessionDishNote;
import com.palatophil.module.coop.service.DishNoteService;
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
import java.util.Map;

@Tag(name = "协同会话")
@RestController
@RequestMapping("/api/sessions")
@RequiredArgsConstructor
public class CoopSessionController {

    private final SessionService sessionService;
    private final DraftService draftService;
    private final DishNoteService dishNoteService;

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

    @Operation(summary = "菜品忌口备注列表（会话内全部成员可见）")
    @GetMapping("/{id}/dish-notes")
    public Result<List<Map<String, Object>>> dishNotes(@PathVariable Long id,
                                                       @RequestParam(required = false) Long recipeId,
                                                       HttpServletRequest request) {
        LoginUser u = getLoginUser(request);
        boolean isOwner = sessionService.isOwner(id, u.getUserId());
        return Result.ok(dishNoteService.list(id, recipeId).stream()
                .map(n -> dishNoteService.toVO(n, u.getUserId(), isOwner)).toList());
    }

    @Operation(summary = "新建菜品忌口备注（仅会话成员，需登录）")
    @PostMapping("/{id}/dish-notes")
    public Result<Map<String, Object>> addDishNote(@PathVariable Long id,
                                                   @RequestBody Map<String, Object> body,
                                                   HttpServletRequest request) {
        LoginUser u = getLoginUser(request);
        Long recipeId = body.get("recipeId") == null ? null : Long.valueOf(String.valueOf(body.get("recipeId")));
        String dishKey = body.get("dishKey") == null ? "" : String.valueOf(body.get("dishKey"));
        String content = body.get("content") == null ? null : String.valueOf(body.get("content"));
        SessionDishNote n = dishNoteService.add(id, recipeId, dishKey, content, u.getUserId());
        return Result.ok(dishNoteService.toVO(n, u.getUserId(), sessionService.isOwner(id, u.getUserId())));
    }

    @Operation(summary = "修改忌口备注（仅本人，发起人可代管）")
    @PutMapping("/dish-notes/{noteId}")
    public Result<Map<String, Object>> updateDishNote(@PathVariable Long noteId,
                                                     @RequestBody Map<String, String> body,
                                                     HttpServletRequest request) {
        LoginUser u = getLoginUser(request);
        boolean owner = dishNoteService.isSessionOwner(noteId, u.getUserId());
        SessionDishNote n = dishNoteService.update(noteId, body.get("content"), u.getUserId(), owner);
        return Result.ok(dishNoteService.toVO(n, u.getUserId(), owner));
    }

    @Operation(summary = "删除忌口备注（仅本人，发起人可代管）")
    @DeleteMapping("/dish-notes/{noteId}")
    public Result<Void> deleteDishNote(@PathVariable Long noteId, HttpServletRequest request) {
        LoginUser u = getLoginUser(request);
        dishNoteService.delete(noteId, u.getUserId(),
                dishNoteService.isSessionOwner(noteId, u.getUserId()));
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
