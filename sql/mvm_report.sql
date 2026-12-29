-- 仅处理 mvm_report_config：首次创建及已有表结构升级均执行本文件。
USE `mars-alert`;

CREATE TABLE IF NOT EXISTS `mvm_report_config` (
  `id` INT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '报告配置ID',
  `uid` VARCHAR(32) NOT NULL DEFAULT '' COMMENT '客户UID',
  `webhooks_json` TEXT NULL COMMENT '通知地址JSON数组',
  `tags_json` TEXT NULL COMMENT '报告指标JSON数组',
  `extend_enabled` TINYINT NOT NULL DEFAULT 0 COMMENT '是否生成三日大模型分析',
  `report_time` CHAR(5) NOT NULL DEFAULT '09:00' COMMENT '北京时间HH:mm',
  `topn` INT NOT NULL DEFAULT 5 COMMENT '按输入和输出Token总消耗量保留的模型数量',
  `enabled` TINYINT NOT NULL DEFAULT 0 COMMENT '是否启用定时发送',
  `last_sent_date` DATE NOT NULL DEFAULT '1970-01-01' COMMENT '最近一次成功领取的发送日期',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (`id`)
) COMMENT='MVM定时报告配置';

-- 保留已有配置，将旧版空日期转换为未领取标记。
UPDATE `mvm_report_config`
  SET `last_sent_date` = '1970-01-01'
  WHERE `last_sent_date` IS NULL;

ALTER TABLE `mvm_report_config`
  MODIFY COLUMN `id` INT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '报告配置ID',
  MODIFY COLUMN `webhooks_json` TEXT NULL COMMENT '通知地址JSON数组',
  MODIFY COLUMN `tags_json` TEXT NULL COMMENT '报告指标JSON数组',
  MODIFY COLUMN `last_sent_date` DATE NOT NULL DEFAULT '1970-01-01' COMMENT '最近一次成功领取的发送日期',
  MODIFY COLUMN `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  MODIFY COLUMN `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间';

ALTER TABLE `mvm_report_config`
  ADD COLUMN IF NOT EXISTS `topn` INT NOT NULL DEFAULT 5 COMMENT '按输入和输出Token总消耗量保留的模型数量';

ALTER TABLE `mvm_report_config`
  MODIFY COLUMN `topn` INT NOT NULL DEFAULT 5 COMMENT '按输入和输出Token总消耗量保留的模型数量';
