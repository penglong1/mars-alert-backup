-- 仅处理 mvm_report_send_record：首次创建及已有表结构升级均执行本文件。
USE `mars-alert`;

CREATE TABLE IF NOT EXISTS `mvm_report_send_record` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '发送记录ID',
  `report_id` INT UNSIGNED NOT NULL COMMENT '报告配置ID，配置删除后记录仍保留',
  `uid` VARCHAR(32) NOT NULL COMMENT '发送时客户UID',
  `report_date` DATE NOT NULL COMMENT '统计日期，北京时间前一天',
  `scheduled_time` CHAR(5) NOT NULL COMMENT '计划发送时间HH:mm',
  `status` VARCHAR(16) NOT NULL DEFAULT 'running' COMMENT 'running、success、failed',
  `failure_stage` VARCHAR(32) NOT NULL DEFAULT '' COMMENT '失败阶段代码',
  `failure_reason` TEXT NULL COMMENT '明确失败原因',
  `fetch_attempts` INT NOT NULL DEFAULT 0 COMMENT '数据查询轮数，包含前一天及三日查询',
  `fetch_errors_json` MEDIUMTEXT NULL COMMENT '失败查询的阶段及原因JSON',
  `model_count` INT NOT NULL DEFAULT 0 COMMENT '报告模型数',
  `webhook_results_json` MEDIUMTEXT NULL COMMENT '各Webhook发送结果JSON，不保存密钥',
  `log_path` VARCHAR(1024) NOT NULL DEFAULT '' COMMENT '本地报告JSON路径',
  `started_at` DATETIME NOT NULL COMMENT '开始时间，北京时间',
  `finished_at` DATETIME NOT NULL DEFAULT '1970-01-01 00:00:00' COMMENT '结束时间，北京时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uniq_report_date` (`report_id`, `report_date`),
  KEY `idx_uid_started` (`uid`, `started_at`),
  KEY `idx_status_started` (`status`, `started_at`)
) COMMENT='maas定时报告发送记录';

-- 保留已有发送记录，将旧版空结束时间转换为未结束标记。
UPDATE `mvm_report_send_record`
  SET `finished_at` = '1970-01-01 00:00:00'
  WHERE `finished_at` IS NULL;

ALTER TABLE `mvm_report_send_record`
  MODIFY COLUMN `failure_reason` TEXT NULL COMMENT '明确失败原因',
  MODIFY COLUMN `fetch_errors_json` MEDIUMTEXT NULL COMMENT '失败查询的阶段及原因JSON',
  MODIFY COLUMN `webhook_results_json` MEDIUMTEXT NULL COMMENT '各Webhook发送结果JSON，不保存密钥',
  MODIFY COLUMN `finished_at` DATETIME NOT NULL DEFAULT '1970-01-01 00:00:00' COMMENT '结束时间，北京时间';
