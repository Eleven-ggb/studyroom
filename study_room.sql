-- ============================================================
-- 自习室预约选座系统  建库建表脚本（study_room_schema.sql）
-- 依据：DESIGN.md V1.1（逻辑外键版）第二章完整 DDL
-- 目标环境：MySQL 8.0.x（推荐 8.0.28+ / 8.4 LTS）
-- 统一口径：InnoDB / utf8mb4 / utf8mb4_unicode_ci / Asia/Shanghai(+08:00)
-- 全部表无 FOREIGN KEY（逻辑外键，关联由应用层维护）
-- 执行方式：mysql -u<user> -p < study_room_schema.sql  或整段粘贴执行
--
-- 版本说明（2026-11-28 签到核销）：
--   reservation 增加 check_in_time 列与 reserve_status=4「已签到」，
--   两个生成列的求值范围由 =0 扩为 IN (0,4)（已签到仍占用座位）。
--   已建库的老环境请改跑 study_room_migration_checkin.sql。
-- ============================================================

-- ---------- 0. 建库 ----------
CREATE DATABASE IF NOT EXISTS `study_room`
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;

USE `study_room`;

-- 会话时区固定东八区（结单/取消截止/趋势分组强依赖）
SET time_zone = '+08:00';

-- ---------- 1. 用户 user ----------
CREATE TABLE `user` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '用户 id',
  `username`      VARCHAR(20)  NOT NULL COMMENT '用户名，3-20 字符，全表唯一',
  `password`      VARCHAR(72)  NOT NULL COMMENT 'bcrypt 哈希，cost>=12，长度 60，预留 72',
  `name`          VARCHAR(50)  NOT NULL DEFAULT '' COMMENT '昵称',
  `phone`         VARCHAR(11)  DEFAULT NULL COMMENT '手机号，可空，11 位',
  `avatar`        VARCHAR(512) DEFAULT NULL COMMENT '头像 URL，可空',
  `account_status` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '1 正常 / 0 封禁（封禁时级联取消待使用预约）',
  `token_version` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '令牌版本号，改密/登出/refresh 续期递增',
  `create_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '注册时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户表';

-- ---------- 2. 管理员 admin ----------
CREATE TABLE `admin` (
  `id`                 BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '管理员 id',
  `username`           VARCHAR(20)  NOT NULL COMMENT '用户名，全表唯一',
  `password`           VARCHAR(72)  NOT NULL COMMENT 'bcrypt 哈希，cost>=12',
  `name`               VARCHAR(50)  NOT NULL DEFAULT '' COMMENT '姓名',
  `admin_status`       TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '1 启用 / 0 停用；停用后其 token 立即失效',
  `pwd_change_required` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '1 需强制改密（初始账号与全部新增账号）/ 0 正常',
  `token_version`      INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '令牌版本号',
  `create_time`        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='管理员表';

-- ---------- 3. 时段字典 time_slot_dictionary ----------
CREATE TABLE `time_slot_dictionary` (
  `id`         TINYINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `code`       TINYINT UNSIGNED NOT NULL COMMENT '时段编码 1 上午 / 2 下午 / 3 晚间',
  `name`       VARCHAR(20) NOT NULL COMMENT '时段名称',
  `start_time` TIME NOT NULL COMMENT '开始时刻 HH:mm，用于取消截止判定',
  `end_time`   TIME NOT NULL COMMENT '结束时刻 HH:mm，用于结单判定',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='时段字典（系统内置3条，后台不可编辑）';

-- 初始化 3 条固定时段字典
INSERT INTO `time_slot_dictionary` (`code`, `name`, `start_time`, `end_time`) VALUES
  (1, '上午', '08:00:00', '12:00:00'),
  (2, '下午', '13:00:00', '17:00:00'),
  (3, '晚间', '18:00:00', '22:00:00');

-- ---------- 4. 自习室分类 room_category ----------
CREATE TABLE `room_category` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '分类 id',
  `name`        VARCHAR(50) NOT NULL COMMENT '分类名，全表唯一，重名 4007',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='自习室分类';

-- ---------- 5. 自习室 room ----------
CREATE TABLE `room` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '自习室 id',
  `name`        VARCHAR(100) NOT NULL COMMENT '名称',
  `category_id` BIGINT UNSIGNED NOT NULL COMMENT '分类 id【逻辑外键 → room_category.id；原 ON DELETE RESTRICT，现由应用层校验（4003），DB 无外键约束】',
  `location`    VARCHAR(200) NOT NULL DEFAULT '' COMMENT '位置',
  `cover_image` VARCHAR(512) DEFAULT NULL COMMENT '封面 URL，选填',
  `open_time`   TIME NOT NULL COMMENT '开放开始时刻，如 07:00/08:30，只需 < close_time',
  `close_time`  TIME NOT NULL COMMENT '开放结束时刻',
  `description` VARCHAR(1000) NOT NULL DEFAULT '' COMMENT '介绍',
  `total_seats` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '座位数冗余值，由未删除座位派生（见 5.x 维护）',
  `room_status` TINYINT UNSIGNED NOT NULL DEFAULT 1 COMMENT '1 开放 / 0 关闭；关闭态详情可看、座位图/预约拦截 2003',
  `is_deleted`  TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '0 正常 / 1 软删除；软删时同事务级联软删其座位',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_category` (`category_id`),
  KEY `idx_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='自习室';

-- ---------- 6. 座位 seat ----------
CREATE TABLE `seat` (
  `id`         BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '座位 id（即 seatId，提交预约的唯一合法来源）',
  `room_id`    BIGINT UNSIGNED NOT NULL COMMENT '所属自习室 id【逻辑外键 → room.id；原 ON DELETE RESTRICT，现由应用层校验，DB 无外键约束】',
  `seat_no`    VARCHAR(20) NOT NULL COMMENT '座位编号，如 A01；改编号不影响历史预约关联',
  `row`        INT UNSIGNED NOT NULL COMMENT '行',
  `col`        INT UNSIGNED NOT NULL COMMENT '列',
  `landmark`   TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '1 靠讲台 / 2 靠入口 / 0 无；无数据不展示',
  `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '0 正常 / 1 软删除',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_room_seatno` (`room_id`, `seat_no`),
  KEY `idx_room` (`room_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='座位';

-- ---------- 7. 预约 reservation（核心：双 STORED 生成列唯一索引防超卖） ----------
CREATE TABLE `reservation` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '预约 id',
  `user_id`         BIGINT UNSIGNED NOT NULL COMMENT '用户 id（身份来源取 JWT uid，不取请求参数）【逻辑外键 → user.id；原 ON DELETE RESTRICT，禁止物理删，DB 无外键约束】',
  `room_id`         BIGINT UNSIGNED NOT NULL COMMENT '自习室 id（提交时须与 seat.room_id 一致，否则 HTTP 400）【逻辑外键 → room.id；原 ON DELETE RESTRICT，DB 无外键约束】',
  `seat_id`         BIGINT UNSIGNED NOT NULL COMMENT '座位 id（唯一键以此为准；无 seat_no 冗余字段）【逻辑外键 → seat.id；原 ON DELETE RESTRICT，DB 无外键约束；已补 idx_seat】',
  `reserve_date`    DATE NOT NULL COMMENT '预约自然日',
  `time_slot`       TINYINT UNSIGNED NOT NULL COMMENT '时段编码 1/2/3',
  `reserve_status`  TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '0 待使用 / 1 已完成 / 2 已取消 / 3 已释放 / 4 已签到（使用中）',
  `check_in_time`   DATETIME DEFAULT NULL COMMENT '签到时刻，普通字段（非生成列）；C32 自助签到与 B52 代核销都写此列，签到一次写入后不再变更；仅 reserve_status 为 4 或 1 时非空；重复签到幂等不覆盖',
  `settle_time`     DATETIME DEFAULT NULL COMMENT '结单时刻，普通字段（非生成列）；仅 reserve_status=1 有值，定时结单写 NOW()，趋势图 type=used 按此分组',
  `create_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  -- 生成列：仅对 reserve_status IN (0,4)（待使用 / 已签到）求值，其余状态为 NULL（NULL 不互斥，天然跳出唯一键）
  `active_key`      VARCHAR(64) GENERATED ALWAYS AS (
                      CASE WHEN `reserve_status` IN (0, 4)
                           THEN CONCAT(`seat_id`, '_', `reserve_date`, '_', `time_slot`)
                           ELSE NULL END
                    ) STORED COMMENT '座位维度键：座位+日期+时段，防同一座位同时段超卖（已签到仍占用）',
  `user_active_key` VARCHAR(64) GENERATED ALWAYS AS (
                      CASE WHEN `reserve_status` IN (0, 4)
                           THEN CONCAT(`user_id`, '_', `reserve_date`, '_', `time_slot`)
                           ELSE NULL END
                    ) STORED COMMENT '用户维度键：用户+日期+时段，防同一用户占多个座位（已签到仍占用）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_active` (`active_key`),
  UNIQUE KEY `uk_user_active` (`user_active_key`),
  KEY `idx_user_date` (`user_id`, `reserve_date`),
  KEY `idx_room_date` (`room_id`, `reserve_date`),
  KEY `idx_seat` (`seat_id`),
  KEY `idx_status_settle` (`reserve_status`, `settle_time`),
  KEY `idx_create` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='预约（核心表：双 STORED 生成列唯一索引防超卖）';

-- ---------- 8. 帖子分类 post_category ----------
CREATE TABLE `post_category` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '分类 id',
  `name`        VARCHAR(50) NOT NULL COMMENT '分类名，全表唯一，重名 4007',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（支撑默认 createTime 排序）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='帖子分类';

-- ---------- 9. 帖子 post ----------
CREATE TABLE `post` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '帖子 id',
  `title`         VARCHAR(100) NOT NULL COMMENT '标题，≤100 字符',
  `content`       TEXT NOT NULL COMMENT '正文',
  `category_id`   BIGINT UNSIGNED NOT NULL COMMENT '帖子分类 id【逻辑外键 → post_category.id；原 ON DELETE RESTRICT，现由应用层校验（4006），DB 无外键约束】',
  `author_id`     BIGINT UNSIGNED NOT NULL COMMENT '作者用户 id（身份来源取 JWT uid）',
  `images`        JSON DEFAULT NULL COMMENT '配图 URL 字符串数组，≤9 项；NULL 表示无配图',
  `view_count`    INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '阅读量，原子更新 view_count=view_count+1',
  `like_count`    INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '点赞数，原子更新 like_count=like_count±1',
  `comment_count` INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '评论数，原子更新；恒等于现存评论数',
  `create_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_category` (`category_id`),
  KEY `idx_author` (`author_id`),
  KEY `idx_hot` (`like_count`, `comment_count`),
  KEY `idx_create` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='帖子';

-- ---------- 10. 帖子点赞 post_like ----------
CREATE TABLE `post_like` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `post_id`     BIGINT UNSIGNED NOT NULL COMMENT '帖子 id【逻辑外键 → post.id；原 ON DELETE CASCADE，现由删帖事务显式删除（3.7），DB 无外键约束】',
  `user_id`     BIGINT UNSIGNED NOT NULL COMMENT '用户 id',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '点赞时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_post_user` (`post_id`, `user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='帖子点赞（幂等唯一键）';

-- ---------- 11. 评论 comment ----------
CREATE TABLE `comment` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '评论 id',
  `post_id`     BIGINT UNSIGNED NOT NULL COMMENT '帖子 id【逻辑外键 → post.id；原 ON DELETE CASCADE，现由删帖事务显式删除（3.7），DB 无外键约束】',
  `content`     VARCHAR(1000) NOT NULL COMMENT '评论内容',
  `author_id`   BIGINT UNSIGNED NOT NULL COMMENT '评论人用户 id',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '评论时间',
  PRIMARY KEY (`id`),
  KEY `idx_post` (`post_id`),
  KEY `idx_author` (`author_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='评论';

-- ---------- 12. 浏览记录 view_record ----------
CREATE TABLE `view_record` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `visitor_id`  VARCHAR(64) NOT NULL COMMENT '访客标识：登录取 uid 字符串，未登录取 IP+UA 摘要（或待确认的 cookie 指纹，见第 10 章 C-09）',
  `target_type` VARCHAR(10) NOT NULL COMMENT 'post / news',
  `target_id`   BIGINT UNSIGNED NOT NULL COMMENT '目标 id（多态，不设外键）',
  `view_date`   DATE NOT NULL COMMENT '访问自然日，用于每日去重',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '首次访问时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_view` (`visitor_id`, `target_type`, `target_id`, `view_date`),
  KEY `idx_target` (`target_type`, `target_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='浏览记录（viewCount 去重）';

-- ---------- 13. 反馈 feedback ----------
CREATE TABLE `feedback` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '反馈 id',
  `user_id`       BIGINT UNSIGNED NOT NULL COMMENT '提交人 id（身份取 JWT uid）【逻辑外键 → user.id；原 ON DELETE RESTRICT，禁止物理删，DB 无外键约束】',
  `content`       VARCHAR(2000) NOT NULL COMMENT '反馈内容',
  `type`          TINYINT UNSIGNED NOT NULL COMMENT '1 系统问题 / 2 环境建议',
  `contact`       VARCHAR(100) DEFAULT NULL COMMENT '联系方式，可空',
  `handle_status` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '0 未处理 / 1 已处理',
  `reply`         VARCHAR(2000) DEFAULT NULL COMMENT '处理回复，可空',
  `create_time`   DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '提交时间',
  PRIMARY KEY (`id`),
  KEY `idx_user` (`user_id`),
  KEY `idx_status` (`handle_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='意见反馈';

-- ---------- 14. 公告 announcement ----------
CREATE TABLE `announcement` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '公告 id',
  `title`          VARCHAR(200) NOT NULL COMMENT '标题',
  `content`        TEXT NOT NULL COMMENT '正文',
  `publish_status` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '0 草稿 / 1 已发布；C 端仅见 1',
  `publish_time`   DATETIME DEFAULT NULL COMMENT '发布时间，发布时写入',
  `create_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_publish` (`publish_status`, `publish_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='公告';

-- ---------- 15. 资讯 news ----------
CREATE TABLE `news` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '资讯 id',
  `title`          VARCHAR(200) NOT NULL COMMENT '标题',
  `content`        TEXT NOT NULL COMMENT '正文',
  `cover_image`    VARCHAR(512) DEFAULT NULL COMMENT '封面 URL',
  `publish_status` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '0 草稿 / 1 已发布；C 端仅见 1',
  `publish_time`   DATETIME DEFAULT NULL COMMENT '发布时间，发布时写入',
  `view_count`     INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '阅读量，原子更新 view_count=view_count+1',
  `create_time`    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  KEY `idx_publish` (`publish_status`, `publish_time`),
  KEY `idx_view` (`view_count`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='资讯';

-- ---------- 16. 轮播图 banner ----------
CREATE TABLE `banner` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '轮播图 id',
  `image_url`   VARCHAR(512) NOT NULL COMMENT '图片 URL',
  `link_url`    VARCHAR(512) DEFAULT NULL COMMENT '跳转链接，可空',
  `sort`        INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '轮播顺序，默认升序',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（默认 createTime 排序兜底）',
  PRIMARY KEY (`id`),
  KEY `idx_sort` (`sort`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='轮播图';

-- ---------- 17. 审计日志 audit_log ----------
CREATE TABLE `audit_log` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '日志 id',
  `admin_id`    BIGINT UNSIGNED NOT NULL COMMENT '操作管理员 id【逻辑外键 → admin.id；原 ON DELETE RESTRICT，管理员无删除接口（停用替代），DB 无外键约束】',
  `admin_name`  VARCHAR(50) NOT NULL COMMENT '操作管理员名称（冗余快照，管理员改名不影响历史）',
  `action`      VARCHAR(40) NOT NULL COMMENT '动作枚举 camelCase，见 4.4/8.4 与 API 附录 C',
  `target`      JSON DEFAULT NULL COMMENT '目标 JSON：{"type":"reservation","id":501,"name":"..."}',
  `ip`          VARCHAR(64) DEFAULT NULL COMMENT '操作 IP',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作时间',
  PRIMARY KEY (`id`),
  KEY `idx_admin` (`admin_id`),
  KEY `idx_action_time` (`action`, `create_time`),
  KEY `idx_create` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='审计日志';

-- ============================================================
-- 建库建表结束：共 17 张表 + 时段字典 3 条初始化数据
-- ============================================================
