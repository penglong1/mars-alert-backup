USE `mars-alert`;

CREATE TABLE IF NOT EXISTS `qq_group_extension` (
  `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `group_number` VARCHAR(64) NOT NULL DEFAULT '' COMMENT '销售群号',
  `uid` VARCHAR(32) NOT NULL DEFAULT '' COMMENT '客户 UID',
  `old_group_name` VARCHAR(512) NOT NULL DEFAULT '' COMMENT '申请时群名',
  `new_group_name` VARCHAR(512) NOT NULL DEFAULT '' COMMENT '延期后群名',
  `proposer` VARCHAR(64) NOT NULL DEFAULT '' COMMENT '延期申请人用户名',
  `approval_status` VARCHAR(16) NOT NULL DEFAULT 'pending' COMMENT '审批状态',
  `pending_group` VARCHAR(128) NOT NULL DEFAULT '' COMMENT '待审批群号，处理完成后改为记录唯一释放键',
  `token_hash` CHAR(64) NOT NULL DEFAULT '' COMMENT '审批令牌哈希',
  `decision_note` VARCHAR(1024) NOT NULL DEFAULT '' COMMENT '审批或执行结果说明',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '申请创建时间',
  `expires_at` DATETIME NOT NULL DEFAULT '1970-01-01 00:00:00' COMMENT '审批链接过期时间',
  `decided_at` DATETIME NOT NULL DEFAULT '1970-01-01 00:00:00' COMMENT '审批处理时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uniq_token_hash` (`token_hash`),
  UNIQUE KEY `uniq_pending_group` (`pending_group`),
  KEY `idx_group_created` (`group_number`, `created_at`),
  KEY `idx_proposer_created` (`proposer`, `created_at`)
) COMMENT='销售群延期申请及审批结果';
