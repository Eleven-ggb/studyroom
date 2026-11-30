-- ============================================================
-- 自习室预约选座系统 —— 签到核销迁移脚本（V2.7 ~ V2.9 合并）
-- 目标环境：MySQL 8.0.x（推荐 8.0.28+ / 8.4 LTS）
-- 适用对象：已经按旧版 study_room.sql 建过库、且库里有数据的环境
-- 全新环境无需执行本脚本，直接跑最新 study_room.sql 即可
--
-- 本次迁移做三件事：
--   1) 新增 check_in_time 列（签到时刻，普通 DATETIME，可空）
--   2) 两个生成列的唯一键范围由 reserve_status = 0 扩为 IN (0, 4)
--      —— 已签到的预约必须继续占用座位，否则座位图会把「正在使用」显示为可选
--   3) 更新 reserve_status 列注释，登记新增的 4 = 已签到
--
-- ⚠️ MySQL 不允许原地修改生成列表达式（ERROR 3106），
--    必须「删索引 → 删列 → 重建列 → 重建索引」。
--    整个过程请在停写窗口内执行（先停后端服务或关闭预约入口）。
-- ============================================================

USE `study_room`;
SET time_zone = '+08:00';

-- ------------------------------------------------------------
-- 步骤 0：预检 —— 先确认没有「同座位同日期同时段存在多条 0/4 记录」
--         这类脏数据会让第 5 步重建唯一索引直接失败。
--         正常情况下应返回 0 行；若有输出，先人工处理（保留最早一条、其余改 2）
-- ------------------------------------------------------------
SELECT seat_id, reserve_date, time_slot, COUNT(*) AS dup_cnt
FROM reservation
WHERE reserve_status IN (0, 4)
GROUP BY seat_id, reserve_date, time_slot
HAVING COUNT(*) > 1;

SELECT user_id, reserve_date, time_slot, COUNT(*) AS dup_cnt
FROM reservation
WHERE reserve_status IN (0, 4)
GROUP BY user_id, reserve_date, time_slot
HAVING COUNT(*) > 1;

-- ------------------------------------------------------------
-- 步骤 1：新增签到时刻列
--         放在 reserve_status 之后、settle_time 之前，与实体字段顺序一致
-- ------------------------------------------------------------
ALTER TABLE `reservation`
  ADD COLUMN `check_in_time` DATETIME DEFAULT NULL
    COMMENT '签到时刻，普通字段（非生成列）；C32 自助签到与 B52 代核销都写此列，签到一次写入后不再变更；仅 reserve_status 为 4 或 1 时非空；重复签到幂等不覆盖'
    AFTER `reserve_status`;

-- ------------------------------------------------------------
-- 步骤 2：删除依赖生成列的两个唯一索引
--         必须先删索引，否则下一步 DROP COLUMN 会报「列被索引引用」
-- ------------------------------------------------------------
ALTER TABLE `reservation`
  DROP INDEX `uk_active`,
  DROP INDEX `uk_user_active`;

-- ------------------------------------------------------------
-- 步骤 3：删除旧的生成列
-- ------------------------------------------------------------
ALTER TABLE `reservation`
  DROP COLUMN `active_key`,
  DROP COLUMN `user_active_key`;

-- ------------------------------------------------------------
-- 步骤 4：按新表达式（IN (0,4)）重建生成列
--         注意：生成列只读，应用层任何 INSERT/UPDATE 都不得写它们（MySQL ERROR 3105）
-- ------------------------------------------------------------
ALTER TABLE `reservation`
  ADD COLUMN `active_key` VARCHAR(64) GENERATED ALWAYS AS (
      CASE WHEN `reserve_status` IN (0, 4)
           THEN CONCAT(`seat_id`, '_', `reserve_date`, '_', `time_slot`)
           ELSE NULL END
    ) STORED COMMENT '座位维度键：座位+日期+时段，防同一座位同时段超卖（已签到仍占用）',
  ADD COLUMN `user_active_key` VARCHAR(64) GENERATED ALWAYS AS (
      CASE WHEN `reserve_status` IN (0, 4)
           THEN CONCAT(`user_id`, '_', `reserve_date`, '_', `time_slot`)
           ELSE NULL END
    ) STORED COMMENT '用户维度键：用户+日期+时段，防同一用户占多个座位（已签到仍占用）';

-- ------------------------------------------------------------
-- 步骤 5：重建唯一索引
--         若这一步报 1062，说明步骤 0 的脏数据没清干净，回滚后重新处理
-- ------------------------------------------------------------
ALTER TABLE `reservation`
  ADD UNIQUE KEY `uk_active` (`active_key`),
  ADD UNIQUE KEY `uk_user_active` (`user_active_key`);

-- ------------------------------------------------------------
-- 步骤 6：更新状态列注释（登记 4 = 已签到）
--         MODIFY 只改注释，类型与默认值保持原样，不重建表数据
-- ------------------------------------------------------------
ALTER TABLE `reservation`
  MODIFY COLUMN `reserve_status` TINYINT UNSIGNED NOT NULL DEFAULT 0
    COMMENT '0 待使用 / 1 已完成 / 2 已取消 / 3 已释放 / 4 已签到（使用中）';

-- ------------------------------------------------------------
-- 步骤 7：验收
-- ------------------------------------------------------------
-- 7.1 列与生成列应存在，且生成列表达式含 IN (0,4)
SHOW CREATE TABLE `reservation`;

-- 7.2 两条唯一索引应仅剩各一条，且都基于重建后的生成列
SHOW INDEX FROM `reservation` WHERE Key_name IN ('uk_active', 'uk_user_active');

-- 7.3 已签到记录应占用座位：结果应 > 0（若已有 4 状态数据）
SELECT COUNT(*) AS checked_in_occupying
FROM reservation
WHERE reserve_status = 4 AND active_key IS NOT NULL;

-- 7.4 终态记录不得占用：结果应为 0
SELECT COUNT(*) AS terminal_but_occupying
FROM reservation
WHERE reserve_status IN (1, 2, 3)
  AND (active_key IS NOT NULL OR user_active_key IS NOT NULL);

-- ============================================================
-- 回滚（仅在迁移失败且未写入新数据时需要）
-- ============================================================
-- ALTER TABLE `reservation` DROP INDEX `uk_active`, DROP INDEX `uk_user_active`;
-- ALTER TABLE `reservation` DROP COLUMN `active_key`, DROP COLUMN `user_active_key`;
-- ALTER TABLE `reservation`
--   ADD COLUMN `active_key` VARCHAR(64) GENERATED ALWAYS AS (
--       CASE WHEN `reserve_status` = 0
--            THEN CONCAT(`seat_id`, '_', `reserve_date`, '_', `time_slot`)
--            ELSE NULL END) STORED,
--   ADD COLUMN `user_active_key` VARCHAR(64) GENERATED ALWAYS AS (
--       CASE WHEN `reserve_status` = 0
--            THEN CONCAT(`user_id`, '_', `reserve_date`, '_', `time_slot`)
--            ELSE NULL END) STORED;
-- ALTER TABLE `reservation`
--   ADD UNIQUE KEY `uk_active` (`active_key`),
--   ADD UNIQUE KEY `uk_user_active` (`user_active_key`);
-- ALTER TABLE `reservation` DROP COLUMN `check_in_time`;
-- ============================================================
