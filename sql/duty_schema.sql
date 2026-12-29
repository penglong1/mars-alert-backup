-- Mars 值班排班模块数据库初始化脚本
-- 目标数据库：mars-alert
-- 只创建 duty_ 前缀的新表，并初始化默认数据；不会删除现有业务数据。

USE `mars-alert`;

SET NAMES utf8mb4;
SET time_zone = '+08:00';

CREATE TABLE IF NOT EXISTS `duty_group` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `group_code` VARCHAR(32) NOT NULL DEFAULT '' COMMENT '分组编码，如 g1、g2',
  `group_name` VARCHAR(128) NOT NULL DEFAULT '' COMMENT '分组名称',
  `enabled` TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用',
  `sort_no` INT NOT NULL DEFAULT 0 COMMENT '排序号',
  `config_updated_at` DATETIME NOT NULL DEFAULT '1970-01-01 00:00:00' COMMENT '配置更新时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uniq_duty_group_code` (`group_code`),
  KEY `idx_duty_group_enabled_sort` (`enabled`, `sort_no`)
) COMMENT='值班排班分组';

CREATE TABLE IF NOT EXISTS `duty_person` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `group_code` VARCHAR(32) NOT NULL DEFAULT '' COMMENT '所属分组编码',
  `person_name` VARCHAR(128) NOT NULL DEFAULT '' COMMENT '人员姓名',
  `enabled` TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用',
  `sort_no` INT NOT NULL DEFAULT 0 COMMENT '轮值顺序',
  `remark` VARCHAR(512) NOT NULL DEFAULT '' COMMENT '备注',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  KEY `idx_duty_person_group` (`group_code`),
  KEY `idx_duty_person_group_enabled_sort` (`group_code`, `enabled`, `sort_no`)
) COMMENT='值班排班人员';

CREATE TABLE IF NOT EXISTS `duty_group_double_pair` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `group_code` VARCHAR(32) NOT NULL DEFAULT '' COMMENT '分组编码',
  `pair_no` INT NOT NULL DEFAULT 0 COMMENT '双人组合顺序',
  `person_a_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '第一位人员ID',
  `person_b_id` BIGINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '第二位人员ID',
  `enabled` TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uniq_duty_pair_order` (`group_code`, `pair_no`),
  KEY `idx_duty_pair_person_a` (`person_a_id`),
  KEY `idx_duty_pair_person_b` (`person_b_id`)
) COMMENT='值班双人组合';

CREATE TABLE IF NOT EXISTS `duty_rule` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `group_code` VARCHAR(32) NOT NULL DEFAULT '' COMMENT '分组编码',
  `workday_count` INT NOT NULL DEFAULT 1 COMMENT '工作日值班人数',
  `holiday_count` INT NOT NULL DEFAULT 1 COMMENT '普通节假日值班人数',
  `legal_triple_count` INT NOT NULL DEFAULT 2 COMMENT '法定三倍日值班人数',
  `continuous_limit_enabled` TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用连续值班限制',
  `avoid_next_day_after_duty` TINYINT NOT NULL DEFAULT 1 COMMENT '值班后是否避免次日继续值班',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uniq_duty_rule_group` (`group_code`)
) COMMENT='值班排班规则';

CREATE TABLE IF NOT EXISTS `duty_holiday` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `holiday_date` DATE NOT NULL DEFAULT '1970-01-01' COMMENT '日期',
  `holiday_type` VARCHAR(32) NOT NULL DEFAULT '' COMMENT 'legal、workday、non_legal',
  `is_triple` TINYINT NOT NULL DEFAULT 0 COMMENT '是否为法定三倍日',
  `year_no` INT NOT NULL DEFAULT 0 COMMENT '年份',
  `remark` VARCHAR(512) NOT NULL DEFAULT '' COMMENT '备注',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uniq_duty_holiday_date` (`holiday_date`),
  KEY `idx_duty_holiday_year_type` (`year_no`, `holiday_type`),
  KEY `idx_duty_holiday_triple_date` (`is_triple`, `holiday_date`)
) COMMENT='值班节假日和调休日';

CREATE TABLE IF NOT EXISTS `duty_rotation_state` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `group_code` VARCHAR(32) NOT NULL DEFAULT '' COMMENT '分组编码',
  `rotation_key` VARCHAR(32) NOT NULL DEFAULT '' COMMENT 'workday、holiday、legal_triple',
  `next_date` DATE NOT NULL DEFAULT '1970-01-01' COMMENT '下一次该类型排班日期',
  `next_people_json` TEXT NOT NULL COMMENT '下一次轮值人员ID列表JSON',
  `seed_at` DATETIME NOT NULL DEFAULT '1970-01-01 00:00:00' COMMENT '手动指定起始时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uniq_duty_rotation_group_key` (`group_code`, `rotation_key`),
  KEY `idx_duty_rotation_next_date` (`rotation_key`, `next_date`)
) COMMENT='值班轮值状态';

CREATE TABLE IF NOT EXISTS `duty_schedule` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `duty_date` DATE NOT NULL DEFAULT '1970-01-01' COMMENT '排班日期',
  `group_code` VARCHAR(32) NOT NULL DEFAULT '' COMMENT 'g1、g2 或 leave',
  `day_type` VARCHAR(32) NOT NULL DEFAULT '' COMMENT 'workday、non_legal、legal_single、legal_triple、leave',
  `planned_people_json` TEXT NOT NULL COMMENT '系统计划人员JSON',
  `actual_people_json` TEXT NOT NULL COMMENT '最终实际人员JSON',
  `swap_flag` TINYINT NOT NULL DEFAULT 0 COMMENT '是否发生人工调整',
  `is_changed` TINYINT NOT NULL DEFAULT 0 COMMENT '是否被人工修改',
  `change_id` VARCHAR(64) NOT NULL DEFAULT '' COMMENT '最近一次修改记录ID',
  `remark` VARCHAR(512) NOT NULL DEFAULT '' COMMENT '备注',
  `generated_at` DATETIME NOT NULL DEFAULT '1970-01-01 00:00:00' COMMENT '生成时间',
  `updated_at` DATETIME NOT NULL DEFAULT '1970-01-01 00:00:00' COMMENT '更新时间',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uniq_duty_schedule_date_group` (`duty_date`, `group_code`),
  KEY `idx_duty_schedule_group_date` (`group_code`, `duty_date`),
  KEY `idx_duty_schedule_day_type_date` (`day_type`, `duty_date`),
  KEY `idx_duty_schedule_changed_date` (`is_changed`, `duty_date`)
) COMMENT='最终值班排班结果';

CREATE TABLE IF NOT EXISTS `duty_change_log` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `change_id` VARCHAR(64) NOT NULL DEFAULT '' COMMENT '业务修改记录ID',
  `duty_date` DATE NOT NULL DEFAULT '1970-01-01' COMMENT '排班日期',
  `group_code` VARCHAR(32) NOT NULL DEFAULT '' COMMENT '分组编码或leave',
  `day_type` VARCHAR(32) NOT NULL DEFAULT '' COMMENT '日期类型',
  `change_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '修改时间',
  `original_people_json` TEXT NOT NULL COMMENT '修改前人员JSON',
  `changed_people_json` TEXT NOT NULL COMMENT '修改后人员JSON',
  `change_source` VARCHAR(32) NOT NULL DEFAULT 'manual' COMMENT 'manual、system',
  `operator` VARCHAR(128) NOT NULL DEFAULT '' COMMENT '操作人',
  `remark` VARCHAR(512) NOT NULL DEFAULT '' COMMENT '备注',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uniq_duty_change_id` (`change_id`),
  KEY `idx_duty_change_date_group` (`duty_date`, `group_code`),
  KEY `idx_duty_change_group_date` (`group_code`, `duty_date`),
  KEY `idx_duty_change_time` (`change_time`)
) COMMENT='值班排班修改记录';

CREATE TABLE IF NOT EXISTS `duty_notification_config` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `config_key` VARCHAR(32) NOT NULL DEFAULT 'default' COMMENT '配置键',
  `enabled` TINYINT NOT NULL DEFAULT 0 COMMENT '是否启用通知',
  `webhook_url` VARCHAR(1024) NOT NULL DEFAULT '' COMMENT '企业微信Webhook地址',
  `last_sent_date` DATE NOT NULL DEFAULT '1970-01-01' COMMENT '最后发送日期',
  `last_sent_at` DATETIME NOT NULL DEFAULT '1970-01-01 00:00:00' COMMENT '最后发送时间',
  `last_error` VARCHAR(1024) NOT NULL DEFAULT '' COMMENT '最后一次错误',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uniq_duty_notification_config_key` (`config_key`)
) COMMENT='值班通知配置';

INSERT INTO `duty_group` (`group_code`, `group_name`, `enabled`, `sort_no`)
VALUES ('g1', '工单组', 1, 1), ('g2', '大客户组', 1, 2)
ON DUPLICATE KEY UPDATE
  `group_name` = VALUES(`group_name`),
  `enabled` = VALUES(`enabled`),
  `sort_no` = VALUES(`sort_no`);

INSERT INTO `duty_rule`
  (`group_code`, `workday_count`, `holiday_count`, `legal_triple_count`, `continuous_limit_enabled`, `avoid_next_day_after_duty`)
VALUES ('g1', 1, 1, 1, 1, 1), ('g2', 2, 1, 2, 1, 1)
ON DUPLICATE KEY UPDATE
  `workday_count` = VALUES(`workday_count`),
  `holiday_count` = VALUES(`holiday_count`),
  `legal_triple_count` = VALUES(`legal_triple_count`),
  `continuous_limit_enabled` = VALUES(`continuous_limit_enabled`),
  `avoid_next_day_after_duty` = VALUES(`avoid_next_day_after_duty`);

INSERT INTO `duty_rotation_state` (`group_code`, `rotation_key`, `next_people_json`)
VALUES
  ('g1', 'workday', '[]'), ('g1', 'holiday', '[]'), ('g1', 'legal_triple', '[]'),
  ('g2', 'workday', '[]'), ('g2', 'holiday', '[]'), ('g2', 'legal_triple', '[]')
ON DUPLICATE KEY UPDATE `group_code` = VALUES(`group_code`);

INSERT INTO `duty_notification_config` (`config_key`, `enabled`, `webhook_url`)
VALUES ('default', 0, '')
ON DUPLICATE KEY UPDATE `config_key` = VALUES(`config_key`);



