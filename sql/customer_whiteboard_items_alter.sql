ALTER TABLE `customer_whiteboard_items`
  ADD COLUMN `demand_side` VARCHAR(16) DEFAULT NULL COMMENT 'customer=客户侧, qiniu=七牛侧, supplier=供应商侧；仅开发需求使用' AFTER `created_by`,
  ADD COLUMN `scheduled_date` DATE DEFAULT NULL COMMENT '开发需求排期；NULL 表示暂无排期' AFTER `demand_side`;
