package com.palatophil.module.coop.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.palatophil.common.BizException;
import com.palatophil.common.ErrorCode;
import com.palatophil.module.coop.dto.MemberVO;
import com.palatophil.module.coop.dto.SessionCreateRequest;
import com.palatophil.module.coop.dto.SessionVO;
import com.palatophil.module.coop.entity.CoopSession;
import com.palatophil.module.coop.entity.CoopSessionMember;
import com.palatophil.module.coop.mapper.CoopSessionMapper;
import com.palatophil.module.coop.mapper.CoopSessionMemberMapper;
import com.palatophil.module.recipe.entity.Recipe;
import com.palatophil.module.recipe.mapper.RecipeMapper;
import com.palatophil.module.user.entity.SysUser;
import com.palatophil.module.user.mapper.SysUserMapper;
import com.palatophil.security.LoginUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class SessionService {

    private final CoopSessionMapper sessionMapper;
    private final CoopSessionMemberMapper memberMapper;
    private final RecipeMapper recipeMapper;
    private final SysUserMapper userMapper;

    private static final DateTimeFormatter DTF = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int MAX_PEOPLE = 20;

    /** 创建会话（仅登录用户） */
    @Transactional
    public SessionVO create(SessionCreateRequest req, LoginUser u) {
        CoopSession s = new CoopSession();
        s.setOwnerId(u.getUserId());
        s.setRecipeId(req.getRecipeId());
        s.setTitle(StringUtils.hasText(req.getTitle()) ? req.getTitle().trim() : "备菜会话");
        s.setShareToken(UUID.randomUUID().toString().replace("-", ""));
        s.setStatus("ACTIVE");
        s.setMaxPeople(MAX_PEOPLE);
        int hours = req.getExpireHours() == null || req.getExpireHours() <= 0 ? 24 : req.getExpireHours();
        s.setExpiresAt(LocalDateTime.now().plusHours(hours));
        sessionMapper.insert(s);

        SysUser owner = userMapper.selectById(s.getOwnerId());
        String nickname = owner != null ? owner.getNickname() : "未知用户";
        String avatar = owner != null ? owner.getAvatar() : null;

        if (u != null) {
            // 创建者自动加入
            CoopSessionMember m = new CoopSessionMember();
            m.setSessionId(s.getId());
            m.setUserId(u.getUserId());
            m.setNickname(nickname);
            m.setAvatar(avatar);
            m.setRole("OWNER");
            m.setJoinedAt(LocalDateTime.now());
            memberMapper.insert(m);
        }

        log.info("会话创建: id={} owner={}", s.getId(), u.getUserId());
        return toVO(s);
    }

    /** 加入会话（分享 Token，支持游客昵称入会） */
    @Transactional
    public SessionVO join(String shareToken, LoginUser u, String guestNickname) {
        CoopSession s = sessionMapper.selectOne(
                new LambdaQueryWrapper<CoopSession>()
                        .eq(CoopSession::getShareToken, shareToken)
                        .eq(CoopSession::getDeleted, 0));
        if (s == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会话不存在");
        }
        if (!"ACTIVE".equals(s.getStatus())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "会话已结束");
        }
        if (s.getExpiresAt() != null && LocalDateTime.now().isAfter(s.getExpiresAt())) {
            s.setStatus("EXPIRED");
            sessionMapper.updateById(s);
            throw new BizException(ErrorCode.BAD_REQUEST, "会话已过期");
        }

        // 已登录用户：检查是否已在会话中
        if (u != null) {
            CoopSessionMember existing = memberMapper.selectOne(
                    new LambdaQueryWrapper<CoopSessionMember>()
                            .eq(CoopSessionMember::getSessionId, s.getId())
                            .eq(CoopSessionMember::getUserId, u.getUserId())
                            .isNull(CoopSessionMember::getLeftAt)
                            .eq(CoopSessionMember::getDeleted, 0));
            if (existing != null) {
                // 重入，返回现有会话
                return toVO(s);
            }
        }

        // 人数检查
        long online = memberMapper.selectCount(
                new LambdaQueryWrapper<CoopSessionMember>()
                        .eq(CoopSessionMember::getSessionId, s.getId())
                        .isNull(CoopSessionMember::getLeftAt)
                        .eq(CoopSessionMember::getDeleted, 0));
        if (online >= s.getMaxPeople()) {
            throw new BizException(ErrorCode.SESSION_FULL, "会话人数已满（" + s.getMaxPeople() + "人上限）");
        }

        // 查当前用户信息（昵称/头像）
        String joinNickname = null;
        String joinAvatar = null;
        if (u != null) {
            SysUser uInfo = userMapper.selectById(u.getUserId());
            if (uInfo != null) {
                joinNickname = uInfo.getNickname();
                joinAvatar = uInfo.getAvatar();
            }
        }

        // 游客：已有 left_at 记录则复用（重新加入）
        CoopSessionMember m;
        if (u == null) {
            m = memberMapper.selectOne(
                    new LambdaQueryWrapper<CoopSessionMember>()
                            .eq(CoopSessionMember::getSessionId, s.getId())
                            .eq(CoopSessionMember::getUserId, (Long) null)
                            .isNotNull(CoopSessionMember::getLeftAt)
                            .eq(CoopSessionMember::getDeleted, 0));
            if (m != null) {
                m.setLeftAt(null);
                m.setNickname(guestNickname != null ? guestNickname : "游客");
                memberMapper.updateById(m);
            } else {
                m = new CoopSessionMember();
                m.setSessionId(s.getId());
                m.setUserId(null);
                m.setNickname(guestNickname != null ? guestNickname : "游客");
                m.setRole("MEMBER");
                m.setJoinedAt(LocalDateTime.now());
                memberMapper.insert(m);
            }
        } else {
            m = new CoopSessionMember();
            m.setSessionId(s.getId());
            m.setUserId(u.getUserId());
            m.setNickname(joinNickname != null ? joinNickname : (guestNickname != null ? guestNickname : "用户"));
            m.setAvatar(joinAvatar);
            m.setRole("MEMBER");
            m.setJoinedAt(LocalDateTime.now());
            memberMapper.insert(m);
        }

        log.info("用户加入会话: session={} user={} nickname={}", s.getId(), u != null ? u.getUserId() : "guest", m.getNickname());
        return toVO(s);
    }

    /** 离开会话 */
    @Transactional
    public void leave(Long sessionId, Long userId) {
        CoopSessionMember m = memberMapper.selectOne(
                new LambdaQueryWrapper<CoopSessionMember>()
                        .eq(CoopSessionMember::getSessionId, sessionId)
                        .eq(CoopSessionMember::getUserId, userId)
                        .isNull(CoopSessionMember::getLeftAt)
                        .eq(CoopSessionMember::getDeleted, 0));
        if (m != null) {
            m.setLeftAt(LocalDateTime.now());
            memberMapper.updateById(m);
            log.info("用户离开会话: session={} user={}", sessionId, userId);
        }
    }

    /** 关闭会话（仅创建者） */
    @Transactional
    public SessionVO close(Long sessionId, LoginUser u) {
        CoopSession s = sessionMapper.selectById(sessionId);
        if (s == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会话不存在");
        }
        if (!u.getUserId().equals(s.getOwnerId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅创建者可关闭会话");
        }
        s.setStatus("CLOSED");
        s.setClosedAt(LocalDateTime.now());
        sessionMapper.updateById(s);
        log.info("会话关闭: id={}", sessionId);
        return toVO(s);
    }

    /** 获取会话详情（含成员列表） */
    public SessionVO get(Long sessionId) {
        CoopSession s = sessionMapper.selectById(sessionId);
        if (s == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "会话不存在");
        }
        return toVO(s);
    }

    /** 按 shareToken 获取会话 ID */
    public Long getIdByToken(String shareToken) {
        CoopSession s = sessionMapper.selectOne(
                new LambdaQueryWrapper<CoopSession>()
                        .eq(CoopSession::getShareToken, shareToken)
                        .eq(CoopSession::getDeleted, 0));
        return s != null ? s.getId() : null;
    }

    /** 获取我的会话列表（参与过的） */
    public List<SessionVO> myList(Long userId) {
        List<CoopSession> sessions = sessionMapper.selectList(
                new LambdaQueryWrapper<CoopSession>()
                        .inSql(CoopSession::getId,
                                "SELECT session_id FROM coop_session_member WHERE user_id = " + userId + " AND deleted = 0")
                        .eq(CoopSession::getDeleted, 0)
                        .orderByDesc(CoopSession::getCreatedAt)
                        .last("LIMIT 20"));
        return sessions.stream().map(this::toVO).collect(Collectors.toList());
    }

    /** 获取会话当前在线成员 */
    public List<MemberVO> getOnlineMembers(Long sessionId) {
        List<CoopSessionMember> ms = memberMapper.selectList(
                new LambdaQueryWrapper<CoopSessionMember>()
                        .eq(CoopSessionMember::getSessionId, sessionId)
                        .isNull(CoopSessionMember::getLeftAt)
                        .eq(CoopSessionMember::getDeleted, 0)
                        .orderByAsc(CoopSessionMember::getJoinedAt));
        return ms.stream().map(this::toMemberVO).collect(Collectors.toList());
    }

    /** 获取在线人数 */
    public int getOnlineCount(Long sessionId) {
        return memberMapper.selectCount(
                new LambdaQueryWrapper<CoopSessionMember>()
                        .eq(CoopSessionMember::getSessionId, sessionId)
                        .isNull(CoopSessionMember::getLeftAt)
                        .eq(CoopSessionMember::getDeleted, 0)).intValue();
    }

    /** 校验用户是否在会话中 */
    public boolean isMember(Long sessionId, Long userId) {
        return memberMapper.selectCount(
                new LambdaQueryWrapper<CoopSessionMember>()
                        .eq(CoopSessionMember::getSessionId, sessionId)
                        .eq(CoopSessionMember::getUserId, userId)
                        .isNull(CoopSessionMember::getLeftAt)
                        .eq(CoopSessionMember::getDeleted, 0)) > 0;
    }

    /** 是否为会话创建人（备注代管权限） */
    public boolean isOwner(Long sessionId, Long userId) {
        CoopSession s = sessionMapper.selectById(sessionId);
        return s != null && s.getOwnerId() != null && s.getOwnerId().equals(userId);
    }

    // -- helpers -------------------------------------------------------------

    private SessionVO toVO(CoopSession s) {
        SessionVO v = new SessionVO();
        v.setId(s.getId());
        v.setOwnerId(s.getOwnerId());
        v.setTitle(s.getTitle());
        v.setShareToken(s.getShareToken());
        v.setStatus(s.getStatus());
        v.setMaxPeople(s.getMaxPeople());
        v.setOnlineCount(getOnlineCount(s.getId()));
        v.setRecipeId(s.getRecipeId());
        v.setExpiresAt(s.getExpiresAt() != null ? s.getExpiresAt().format(DTF) : null);
        v.setClosedAt(s.getClosedAt() != null ? s.getClosedAt().format(DTF) : null);
        v.setCreatedAt(s.getCreatedAt() != null ? s.getCreatedAt().format(DTF) : null);

        if (s.getOwnerId() != null) {
            SysUser owner = userMapper.selectById(s.getOwnerId());
            if (owner != null) v.setOwnerNickname(owner.getNickname());
        }
        if (s.getRecipeId() != null) {
            Recipe r = recipeMapper.selectById(s.getRecipeId());
            if (r != null) v.setRecipeName(r.getName());
        }
        v.setMembers(getOnlineMembers(s.getId()));
        return v;
    }

    private MemberVO toMemberVO(CoopSessionMember m) {
        MemberVO v = new MemberVO();
        v.setId(m.getId());
        v.setUserId(m.getUserId());
        v.setNickname(m.getNickname());
        v.setAvatar(m.getAvatar());
        v.setRole(m.getRole());
        v.setJoinedAt(m.getJoinedAt() != null ? m.getJoinedAt().format(DTF) : null);
        return v;
    }
}
