package com.palatophil.module.coop.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.palatophil.common.BizException;
import com.palatophil.common.ErrorCode;
import com.palatophil.module.coop.entity.CoopSession;
import com.palatophil.module.coop.entity.CoopSessionMember;
import com.palatophil.module.coop.entity.SessionDishNote;
import com.palatophil.module.coop.mapper.CoopSessionMapper;
import com.palatophil.module.coop.mapper.CoopSessionMemberMapper;
import com.palatophil.module.coop.mapper.SessionDishNoteMapper;
import com.palatophil.module.user.entity.SysUser;
import com.palatophil.module.user.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** 会话菜品级忌口备注（V1.1 7.4）：分行展示、仅作者改删、发起人可见全部 */
@Service
@RequiredArgsConstructor
public class DishNoteService {

    private final SessionDishNoteMapper noteMapper;
    private final CoopSessionMapper sessionMapper;
    private final CoopSessionMemberMapper memberMapper;
    private final SysUserMapper userMapper;

    public List<SessionDishNote> list(Long sessionId, Long recipeId) {
        return noteMapper.selectList(new LambdaQueryWrapper<SessionDishNote>()
                .eq(SessionDishNote::getSessionId, sessionId)
                .eq(recipeId != null, SessionDishNote::getRecipeId, recipeId)
                .eq(SessionDishNote::getDeleted, 0)
                .orderByAsc(SessionDishNote::getCreatedAt));
    }

    @Transactional
    public SessionDishNote add(Long sessionId, Long recipeId, String dishKey, String content, Long userId) {
        CoopSession session = activeSession(sessionId);
        requireMember(sessionId, userId);
        if (!StringUtils.hasText(content)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "备注内容不能为空");
        }
        SessionDishNote n = new SessionDishNote();
        n.setSessionId(sessionId);
        n.setRecipeId(recipeId);
        n.setDishKey(dishKey == null ? "" : dishKey);
        n.setUserId(userId);
        n.setNickname(nickname(userId));
        n.setContent(content.trim());
        noteMapper.insert(n);
        return n;
    }

    @Transactional
    public SessionDishNote update(Long noteId, String content, Long userId, boolean isOwner) {
        SessionDishNote n = noteMapper.selectById(noteId);
        if (n == null) throw new BizException(ErrorCode.NOT_FOUND, "备注不存在");
        activeSession(n.getSessionId());
        if (!isOwner && !userId.equals(n.getUserId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能修改自己发布的备注");
        }
        if (!StringUtils.hasText(content)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "备注内容不能为空");
        }
        n.setContent(content.trim());
        noteMapper.updateById(n);
        return n;
    }

    @Transactional
    public void delete(Long noteId, Long userId, boolean isOwner) {
        SessionDishNote n = noteMapper.selectById(noteId);
        if (n == null) throw new BizException(ErrorCode.NOT_FOUND, "备注不存在");
        activeSession(n.getSessionId());
        if (!isOwner && !userId.equals(n.getUserId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能删除自己发布的备注");
        }
        noteMapper.update(null, new LambdaUpdateWrapper<SessionDishNote>()
                .eq(SessionDishNote::getId, noteId)
                .set(SessionDishNote::getDeleted, 1));
    }

    /** 注销账号时调用：清理该用户发布的会话备注 */
    public void deleteByUser(Long userId) {
        noteMapper.update(null, new LambdaUpdateWrapper<SessionDishNote>()
                .eq(SessionDishNote::getUserId, userId)
                .set(SessionDishNote::getDeleted, 1));
    }

    /** 会话关闭/删除时调用：清理备注 */
    public void deleteBySession(Long sessionId) {
        noteMapper.update(null, new LambdaUpdateWrapper<SessionDishNote>()
                .eq(SessionDishNote::getSessionId, sessionId)
                .set(SessionDishNote::getDeleted, 1));
    }

    private CoopSession activeSession(Long sessionId) {
        CoopSession s = sessionMapper.selectById(sessionId);
        if (s == null || (s.getDeleted() != null && s.getDeleted() == 1)) {
            throw new BizException(ErrorCode.NOT_FOUND, "会话不存在");
        }
        if (!"ACTIVE".equals(s.getStatus())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "会话已结束，备注不可修改");
        }
        return s;
    }

    private void requireMember(Long sessionId, Long userId) {
        Long count = memberMapper.selectCount(new LambdaQueryWrapper<CoopSessionMember>()
                .eq(CoopSessionMember::getSessionId, sessionId)
                .eq(CoopSessionMember::getUserId, userId)
                .isNull(CoopSessionMember::getLeftAt)
                .eq(CoopSessionMember::getDeleted, 0));
        if (count == null || count == 0) {
            throw new BizException(ErrorCode.FORBIDDEN, "请先加入会话");
        }
    }

    private String nickname(Long userId) {
        SysUser u = userMapper.selectById(userId);
        return u != null && StringUtils.hasText(u.getNickname()) ? u.getNickname() : "用户" + userId;
    }

    public boolean isSessionOwner(Long noteId, Long userId) {
        SessionDishNote n = noteMapper.selectById(noteId);
        if (n == null) throw new BizException(ErrorCode.NOT_FOUND, "备注不存在");
        CoopSession s = sessionMapper.selectById(n.getSessionId());
        return s != null && s.getOwnerId() != null && s.getOwnerId().equals(userId);
    }

    public Map<String, Object> toVO(SessionDishNote n, Long viewerId, boolean isSessionOwner) {
        return Map.of(
                "id", n.getId(),
                "sessionId", n.getSessionId(),
                "recipeId", n.getRecipeId() == null ? "" : String.valueOf(n.getRecipeId()),
                "dishKey", n.getDishKey() == null ? "" : n.getDishKey(),
                "userId", n.getUserId(),
                "nickname", n.getNickname(),
                "content", n.getContent(),
                "createdAt", n.getCreatedAt() == null ? "" : n.getCreatedAt().toString(),
                "editable", isSessionOwner || n.getUserId().equals(viewerId));
    }
}
