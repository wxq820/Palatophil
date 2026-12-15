-- 旧库迁移：新增会话菜品忌口备注表（V1.1 7.4）
-- 全新建库由 db/schema.sql 自动包含本表，无需执行此文件。
-- 存量库执行：mysql -uroot -p palatophil < backend/src/main/resources/db/migration/2026-12-15-session-dish-note.sql

CREATE TABLE IF NOT EXISTS `session_dish_note` (
  `id`          BIGINT       NOT NULL AUTO_INCREMENT,
  `session_id`  BIGINT       NOT NULL COMMENT '所属会话',
  `recipe_id`   BIGINT       NOT NULL COMMENT '菜品食谱ID',
  `dish_key`    VARCHAR(128) NOT NULL DEFAULT '' COMMENT '同一菜品内细分（块ID/食材行ID，空串=整道菜）',
  `user_id`     BIGINT       NOT NULL COMMENT '发布成员',
  `nickname`    VARCHAR(64)  NOT NULL COMMENT '发布时昵称',
  `content`     VARCHAR(255) NOT NULL COMMENT '备注内容',
  `created_at`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted`     TINYINT      NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `idx_session_recipe` (`session_id`, `recipe_id`),
  KEY `idx_user` (`user_id`, `session_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='会话菜品忌口备注';
