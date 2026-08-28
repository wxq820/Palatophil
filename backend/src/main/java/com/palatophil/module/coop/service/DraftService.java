package com.palatophil.module.coop.service;

import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.palatophil.module.coop.entity.CoopSessionDraft;
import com.palatophil.module.coop.mapper.CoopSessionDraftMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * 草稿双层暂存：
 * - Redis：高频 20s 自动暂存，TTL=120s（覆盖即刷新，离线即失效）
 * - DB：每 60s 降级持久化 or 手动提交时落库
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DraftService {

    private final StringRedisTemplate redisTemplate;
    private final CoopSessionDraftMapper draftMapper;

    private static final String REDIS_KEY_PREFIX = "coop:draft:";
    private static final Duration REDIS_TTL = Duration.ofSeconds(120);
    private static final Duration DB_SYNC_INTERVAL = Duration.ofSeconds(60);

    /**
     * 保存草稿（先写 Redis；每 60s 同步一次 DB）
     */
    public void saveDraft(Long sessionId, Long userId, String payload) {
        String key = redisKey(sessionId, userId);

        // 写 Redis
        redisTemplate.opsForValue().set(key, payload, REDIS_TTL);

        // 检查是否需要同步 DB（根据 lastSaveAt 判断，超过 60s 才写 DB）
        CoopSessionDraft db = getFromDB(sessionId, userId);
        boolean needsDbSync = db == null
                || db.getLastSaveAt() == null
                || Duration.between(db.getLastSaveAt(), LocalDateTime.now()).compareTo(DB_SYNC_INTERVAL) >= 0;

        if (needsDbSync) {
            persistToDb(sessionId, userId, payload);
        }
    }

    /**
     * 手动提交草稿（强制落 DB，删除 Redis 缓存）
     */
    @Transactional
    public void commitDraft(Long sessionId, Long userId, String payload) {
        persistToDb(sessionId, userId, payload);
        redisTemplate.delete(redisKey(sessionId, userId));
        log.info("草稿提交落库: session={} user={}", sessionId, userId);
    }

    /**
     * 读取草稿（优先 Redis，兜底 DB）
     */
    public String getDraft(Long sessionId, Long userId) {
        String key = redisKey(sessionId, userId);
        String redisVal = redisTemplate.opsForValue().get(key);
        if (redisVal != null) {
            return redisVal;
        }
        CoopSessionDraft db = getFromDB(sessionId, userId);
        return db != null ? db.getDraftPayload() : null;
    }

    /**
     * 删除草稿
     */
    public void deleteDraft(Long sessionId, Long userId) {
        redisTemplate.delete(redisKey(sessionId, userId));
        CoopSessionDraft db = getFromDB(sessionId, userId);
        if (db != null) {
            draftMapper.deleteById(db.getId());
        }
    }

    // -- private -----------------------------------------------------------

    private String redisKey(Long sessionId, Long userId) {
        return REDIS_KEY_PREFIX + sessionId + ":" + userId;
    }

    private CoopSessionDraft getFromDB(Long sessionId, Long userId) {
        return draftMapper.selectOne(
                new LambdaQueryWrapper<CoopSessionDraft>()
                        .eq(CoopSessionDraft::getSessionId, sessionId)
                        .eq(CoopSessionDraft::getUserId, userId)
                        .eq(CoopSessionDraft::getDeleted, 0));
    }

    private void persistToDb(Long sessionId, Long userId, String payload) {
        CoopSessionDraft existing = getFromDB(sessionId, userId);
        if (existing != null) {
            existing.setDraftPayload(payload);
            existing.setLastSaveAt(LocalDateTime.now());
            draftMapper.updateById(existing);
        } else {
            CoopSessionDraft d = new CoopSessionDraft();
            d.setSessionId(sessionId);
            d.setUserId(userId);
            d.setDraftPayload(payload);
            d.setLastSaveAt(LocalDateTime.now());
            draftMapper.insert(d);
        }
    }
}
