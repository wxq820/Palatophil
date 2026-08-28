-- ============================================================
-- M3 协同会话草稿表
-- 单用户单会话一行：保存其食材块/食材项/克数/备注的 JSON
-- Redis 做 20s 高频暂存，本表兜底持久化
-- 需在 palatophil 库下执行（schema.sql 已建库）
-- ============================================================

-- 兼容已有库：清理历史 is_anchor 列
ALTER TABLE `recipe_ingredient` DROP COLUMN IF EXISTS `is_anchor`;

DROP TABLE IF EXISTS `coop_session_draft`;
CREATE TABLE `coop_session_draft` (
  `id`              BIGINT       NOT NULL AUTO_INCREMENT,
  `session_id`      BIGINT       NOT NULL COMMENT '所属会话',
  `user_id`         BIGINT       NOT NULL COMMENT '所属用户',
  `draft_payload`   JSON         NOT NULL COMMENT '草稿内容（食材块/项 JSON）',
  `last_save_at`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `created_at`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted`         TINYINT      NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_session_user` (`session_id`, `user_id`),
  KEY `idx_session` (`session_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='会话草稿（每用户每会话一行）';
