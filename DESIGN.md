# 自习室预约选座系统 数据模型与详细设计文档（DESIGN）

> **文档版本**：V1.1（外键策略改造：物理外键 → 逻辑外键）
> **编写日期**：2026-11-21
> **文档定位**：上游《自习室预约选座系统 PRD V2.6》与《自习室预约选座系统 接口文档 API Reference V1.0》的**下游实现层**。二者为已冻结输入，只读、不得改动其结论。
> **本文职责**：把上游零散描述的并发正确性、存储约束、状态机，集中为可评审、可直接指导建表与编码的详细设计。凡与上游存在口径差异或上游未定义、需产品/接口拍板的点，一律登记在「第 10 章 待上游确认清单」，本文不擅自改变上游语义。
> **对齐原则**：业务规则、错误码、状态枚举、接口契约与上游逐字对齐；本文新增的均为实现层机制（DDL、索引、时序、SQL、调度），不改变对外行为。
> **本次改造说明**：V1.1 在 V1.0 基础上**仅**做「物理外键 → 逻辑外键」及连带调整（约束、索引、删除流程、删除校验），对外接口契约、错误码、状态枚举、看板口径、防超卖机制一律保持不变。每项改动均附「为什么这样改」；逐项清单见文首「本次外键改造变更清单」。

---

## 目录

- [本次外键改造变更清单](#本次外键改造变更清单)
- [一、环境与版本前置约束](#一环境与版本前置约束)
- [二、完整 DDL（建表语句）](#二完整-ddl建表语句)
- [三、关键流程时序设计](#三关键流程时序设计)
- [四、状态机与可见性](#四状态机与可见性)
- [五、看板统计口径（含计算 SQL）](#五看板统计口径含计算-sql)
- [六、时段与服务器时间](#六时段与服务器时间)
- [七、鉴权与令牌体系设计](#七鉴权与令牌体系设计)
- [八、非功能与基础设施](#八非功能与基础设施)
- [九、字段与接口契约对照](#九字段与接口契约对照)
- [十、待上游确认清单](#十待上游确认清单)
- [十一、自检结果](#十一自检结果)

---

## 一、环境与版本前置约束

### 1.1 MySQL 版本要求

| 项 | 口径 | 为什么这样定 |
| ---- | ---- | ------------ |
| MySQL 最低版本 | **8.0.x**（推荐 8.0.28+ 或 8.4 LTS） | 本设计依赖 `GENERATED ALWAYS AS (...) STORED` 生成列并在其上建唯一索引、依赖 `INSERT IGNORE` 的 affectedRows 语义、依赖 JSON 存储审计 `target` 与 `images`。8.0 对这些特性支持完整且行为稳定 |
| 生成列索引 | 防超卖唯一索引的两个生成列 `active_key` / `user_active_key` **必须显式声明 `STORED`** | STORED 列值物理落盘并参与 B+Tree 唯一索引，索引内容确定、可与其他列一起作为覆盖条件；本设计统一 STORED 以避免不同版本/方言对 VIRTUAL 列索引支持的差异 |

> **STORED 与 VIRTUAL 的技术结论**：MySQL 中唯一索引可建在生成列上；STORED 生成列物理存储，索引键稳定；VIRTUAL 生成列在读取时计算（其二级索引在部分版本/引擎上才被支持）。为消除版本与引擎差异、保证唯一约束在所有受支持环境一致生效，本文强制所有参与唯一索引的生成列使用 `STORED`，禁止依赖默认 VIRTUAL。
>
> **约束落地**：`active_key`、`user_active_key` 在 DDL 中一律写全 `GENERATED ALWAYS AS (...) STORED`；禁止在 `UPDATE`/`INSERT` 的字段列表中显式赋值这两个列（否则 MySQL 报 ERROR 3105），它们随 `reserve_status` 的变化由数据库自动重算。

### 1.2 全局统一口径

| 配置项 | 统一值 | 为什么这样定 |
| ---- | ---- | ------------ |
| 存储引擎 | InnoDB（全部表） | 需要事务、行级锁（`SELECT ... FOR UPDATE`）、MVCC 与崩溃恢复；**不依赖外键约束**（本系统采用逻辑外键，见 1.5） |
| 字符集 | `utf8mb4` | 完整支持 UTF-8（含 4 字节字符），避免用户昵称/内容中的生僻字与 emoji 被截断 |
| 排序规则 | `utf8mb4_unicode_ci` | Unicode 排序规则比 `utf8mb4_general_ci` 在多语言比较上更准确 |
| 时区 | 数据库与应用统一 `Asia/Shanghai`（UTC+8）；`time_zone='+08:00'`，不使用 SYSTEM 跟随宿主机 | 结单任务的 `NOW()`、取消截止判定、趋势图按日分组都强依赖时区；固定东八区避免服务器位于 UTC 时把 08:00–12:00 时段误判跨日 |
| 时间列类型 | `DATETIME`（不用 `TIMESTAMP`） | `TIMESTAMP` 会随时区会话转换，同一行在不同连接时区下显示不一致；`DATETIME` 存字面时间，配合固定东八区口径稳定 |
| 事务隔离级别 | `READ-COMMITTED`（RC） | 防超卖由唯一索引兜底、不依赖隔离级别；RC 下 `SELECT ... FOR UPDATE` 只锁命中行、间隙锁更少，降低删除行锁检查与预约写入的死锁概率 |
| 主键类型 | `BIGINT UNSIGNED AUTO_INCREMENT` | 用户 id 与管理员 id 空间独立，统一 BIGINT 避免溢出；JWT 用 `uid`/`aid` 区分身份（见第 7 章） |
| 布尔语义 | `TINYINT UNSIGNED`（0/1） | MySQL 无原生布尔，统一 TINYINT 便于索引与 ORM 映射 |

### 1.3 命名与字段映射约定

- 数据库列名采用 `snake_case`（如 `reserve_status`），API 响应字段采用 `camelCase`（如 `reserveStatus`）。ORM 层负责映射；本文所有生成列表达式、SQL 使用 `snake_case` 列名。
- 生成列与索引名固定：`active_key` / `uk_active`（座位维度）、`user_active_key` / `uk_user_active`（用户维度）。索引名固定是第 3.1 节定码回查的依赖之一，但**不把索引名作为唯一权威依据**（见 3.1 与第 10 章 C-01）。
- **保留字规避**：`seat.row`、`seat.col` 中的 `row` 是 MySQL 8.0 保留字（`ROW`），DDL 与所有应用 SQL 必须用反引号包裹为 `` `row` ``（`col` 非保留字，为统一风格也建议包裹）。ORM（如 MyBatis-Plus/JPA）需为该字段开启列转义，否则手写 SQL 会报 ERROR 1064。本文 DDL 已加反引号。
- 每张表统一带 `create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP`；需要更新的表带 `update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP`（本文涉及时效的表才声明，以 DDL 为准）。

### 1.4 删除策略总口径（与 PRD 对齐）

| 删除策略 | 适用实体 | 实现 | 数据来源 |
| ---- | ---- | ---- | -------- |
| 软删除（`is_deleted=1`） | 自习室 room、座位 seat | 逻辑删除，历史预约保留；展示型 JOIN 不过滤软删 | PRD 5.2 / BR-030 |
| 级联物理删除 | 帖子 post → comment / post_like / view_record | **应用层同一事务内显式按序删**（`post_like` → `comment` → `view_record` → `post`，见 3.7），DB 无 CASCADE | PRD 5.5 / BR-031 |
| 物理删除（无子记录） | 资讯 news、公告 announcement、轮播图 banner、评论 comment | `DELETE`，不留 `is_deleted` | PRD 5.5 |
| RESTRICT（禁止删除） | 分类（下有自习室/帖子）、管理员（改为停用） | **仅应用层先检查**返回 4003/4006/1007；DB 不再有外键兜底（见 3.8） | PRD 5.3/5.5/5.6 |
| 禁止物理删除 | 用户 user（封禁替代）、管理员 admin（停用替代） | 无删除路径，保留审计与历史关联 | PRD 5.6 |

> **为什么这样改**：删除策略表原来写「`ON DELETE CASCADE` 或同事务显式按序删」「DB 外键 `ON DELETE RESTRICT` 兜底」，改造后 DB 侧已无外键，必须把实现列改为单一明确口径，避免文档与 DDL 矛盾。

### 1.5 外键策略（逻辑外键）

**本系统统一采用逻辑外键：所有表均不创建 `FOREIGN KEY` 约束，表间关联由应用层在事务内显式维护（存在性校验、按序删除、状态流转）。** 原物理外键的列改为普通列 + 显式索引，并在 DDL 列注释中标明「逻辑外键 → 目标表.列」与原删除策略，供后来人理解约束语义。

**为什么采用逻辑外键（改造背景与理由）**：

| 理由 | 说明 |
| ---- | ---- |
| 利于分库分表 | 物理外键不能跨库/跨分片生效，分库分表后必然失效；逻辑外键不受分片边界限制，为水平扩展留出空间 |
| 减少隐式加锁与死锁 | InnoDB 写入子表时会隐式对父行加共享锁，高并发下易与父表更新互斥形成死锁；逻辑外键去掉这类隐式锁，死锁面显著缩小 |
| 避免线上 DDL 被外键卡住 | 有外键时改父表/子表结构、加索引、删列会触发外键校验与锁等待，导致在线 DDL 被阻塞；逻辑外键让迁移脚本可自由执行 |
| 级联行为显式可控 | 原 `ON DELETE CASCADE` / `RESTRICT` 是隐式行为，难以审查与补偿；改为应用层在事务内按序编排，可记日志、可回滚、可跨存储扩展（文件清理等） |

**为什么这样改**：这是本次改造的总纲——把「DB 隐式保证」换成「应用显式保证」，收益是可扩展性与可控性，代价是应用层必须补齐原先由 DB 承担的校验与级联责任（3.7 / 3.8 已逐条落实）。

**隔离级别与并发说明**：

- 1.2 已选 `READ-COMMITTED`（RC），本次**保持不变**，无需从 RR 改 RC。逻辑外键去掉外键锁后，死锁概率在 RC 基础上进一步下降；RC 下 `SELECT ... FOR UPDATE` 只锁命中行、间隙锁更少，与软删校验（3.6）、删帖事务（3.7）配合更稳。
- **核心并发机制不受本次改造影响，仍按原设计执行**：① 防超卖的 `active_key` / `user_active_key` 两个 `STORED` 生成列 + 唯一索引；② 结单/取消的 CAS（`WHERE reserve_status=0` + `affectedRows` 判幂等）；③ 用户取消 CAS 带 `userId` 防越权；④ 软删目标行 `SELECT ... FOR UPDATE` 行锁检查；⑤ 计数 `SET col=col±1` 原子更新。上述机制均不依赖外键。
- **为什么这样声明**：本次是纯实现层调整，若把并发口径一并改动会失去可追溯性，故明确冻结并发语义、仅移除外键维度。

## 二、完整 DDL（建表语句）

> 以下 DDL 可直接执行（MySQL 8.0）。建表顺序沿用 V1.0（原按外键依赖排列；逻辑外键后顺序不再有约束意义，保留原顺序以稳定迁移脚本）。每张表在 DDL 后附「主键 / 逻辑关联 / 唯一索引 / 普通索引 / 删除策略」五要素说明。
>
> **为什么这样改**：原说明「建表顺序已按外键依赖排列」在删除全部外键后不再成立；保留顺序但改写措辞，既避免后来人误以为仍有依赖，也不制造无谓的建表顺序变更。

### 2.1 账户域

```sql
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
```

- 主键 `id`；无外键；唯一索引 `uk_username`（支撑错误码 1001「用户名已存在」，PRD BR-032）；普通索引无（列表按 name 模糊、account_status 筛选，数据量小，走全表或后续按需加 `idx_status`）；删除策略：**禁止物理删除**，以 `account_status=0` 封禁替代，保留预约与审计关联；计数字段无。
- 为什么这样定：`password` 用 VARCHAR(72) 而非 60，为 bcrypt 未来调整 cost 或算法前缀留余量，且不改变索引行为。

```sql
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
```

- 主键 `id`；无外键；唯一索引 `uk_username`（支撑 1008「管理员用户名已存在」）；删除策略：**无删除接口**，以 `admin_status=0` 停用替代，保留审计关联（PRD 5.6）。
- 为什么这样定：`pwd_change_required` 默认 1，确保初始账号与全部新增账号首登强制改密，符合 PRD 3.8。

### 2.2 字典与资源域

```sql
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
```

- 主键 `id`；唯一索引 `uk_code`；删除策略：**不可删除**（系统字典固定 3 条，后台不开放编辑）；无计数字段。
- 为什么这样定：`start_time`/`end_time` 用 `TIME` 类型，与 `reserve_date`（DATE）相加得到时点，供取消截止与结单比较；前后端不得硬编码时段起止（PRD BR-028）。

```sql
-- 初始化 3 条固定时段字典
INSERT INTO `time_slot_dictionary` (`code`, `name`, `start_time`, `end_time`) VALUES
  (1, '上午', '08:00:00', '12:00:00'),
  (2, '下午', '13:00:00', '17:00:00'),
  (3, '晚间', '18:00:00', '22:00:00');
```

```sql
-- ---------- 4. 自习室分类 room_category ----------
CREATE TABLE `room_category` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '分类 id',
  `name`        VARCHAR(50) NOT NULL COMMENT '分类名，全表唯一，重名 4007',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='自习室分类';
```

- 主键 `id`；唯一索引 `uk_name`（支撑 4007）；删除策略：**RESTRICT**（其下仍有自习室禁止删除，返回 4003，PRD BR-014）；FK 由 room.category_id 反向约束。

```sql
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
```

- 主键 `id`；**逻辑外键** `category_id → room_category.id`（列注释标明；原 `ON DELETE RESTRICT`，删除分类前由应用层先查返回 4003，**DB 无外键兜底**，见 3.8）；无唯一索引；普通索引 `idx_category`（分类筛选，同时兜底原外键列查询）、`idx_name`（模糊搜索前缀）；删除策略：**软删除**（`is_deleted=1`），存在 `reserve_status=0` 预约时禁止（4002），软删同事务级联软删座位（BR-024/030）。
- 为什么这样改：删掉 `fk_room_category` 后，原由外键隐式保证的「分类存在性」改由应用层校验；保留 `idx_category` 以确保按分类筛选自习室与分类删除前存在性校验不因失去隐式索引而退化。
- 为什么这样定：`total_seats` 作为冗余值落盘是为了列表性能，但必须保证与 `seat WHERE is_deleted=0` 的条数一致——由「生成座位/编辑/软删座位」三个写路径在同一事务内维护（见 8.5 一致性任务，重算前须对 room 行 `FOR UPDATE`）。

```sql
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
```

- 主键 `id`；**逻辑外键** `room_id → room.id`（列注释标明；room 为软删，原 `ON DELETE RESTRICT` 防误物理删后座位悬空，现由应用层校验，**DB 无外键兜底**，见 3.8）；唯一索引 `uk_room_seatno`（同一自习室内编号唯一，避免批量生成/导入产生重复座位号）；普通索引 `idx_room`（同时兜底原外键列查询）；删除策略：**软删除**，存在 `reserve_status=0` 预约时禁止（4004），软删自习室时同事务级联软删（BR-024/030）。
- 为什么这样改：删掉 `fk_seat_room` 后，room 与 seat 的归属一致性由应用层在软删/生成座位时保证；`idx_room` 已存在，无需补索引。
- 为什么这样定：座位**无类型字段**（PRD 数据字典明确「原型图仅可选/已选/已预约三态，不设 type 字段」）；`seat_visual_status` 为派生返回字段，不落库（PRD 3.9）。

### 2.3 预约域（核心）

```sql
-- ---------- 7. 预约 reservation ----------
CREATE TABLE `reservation` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '预约 id',
  `user_id`         BIGINT UNSIGNED NOT NULL COMMENT '用户 id（身份来源取 JWT uid，不取请求参数）【逻辑外键 → user.id；原 ON DELETE RESTRICT，禁止物理删，DB 无外键约束】',
  `room_id`         BIGINT UNSIGNED NOT NULL COMMENT '自习室 id（提交时须与 seat.room_id 一致，否则 HTTP 400）【逻辑外键 → room.id；原 ON DELETE RESTRICT，DB 无外键约束】',
  `seat_id`         BIGINT UNSIGNED NOT NULL COMMENT '座位 id（唯一键以此为准；无 seat_no 冗余字段）【逻辑外键 → seat.id；原 ON DELETE RESTRICT，DB 无外键约束；已补 idx_seat】',
  `reserve_date`    DATE NOT NULL COMMENT '预约自然日',
  `time_slot`       TINYINT UNSIGNED NOT NULL COMMENT '时段编码 1/2/3',
  `reserve_status`  TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '0 待使用 / 1 已完成 / 2 已取消 / 3 已释放',
  `settle_time`     DATETIME DEFAULT NULL COMMENT '结单时刻，普通字段（非生成列）；仅 reserve_status=1 有值，定时结单写 NOW()，趋势图 type=used 按此分组',
  `create_time`     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  -- 生成列：仅对 reserve_status=0 的有效预约求值，其余状态为 NULL（NULL 不互斥，天然跳出唯一键）
  `active_key`      VARCHAR(64) GENERATED ALWAYS AS (
                      CASE WHEN `reserve_status` = 0
                           THEN CONCAT(`seat_id`, '_', `reserve_date`, '_', `time_slot`)
                           ELSE NULL END
                    ) STORED COMMENT '座位维度键：座位+日期+时段，防同一座位同时段超卖',
  `user_active_key` VARCHAR(64) GENERATED ALWAYS AS (
                      CASE WHEN `reserve_status` = 0
                           THEN CONCAT(`user_id`, '_', `reserve_date`, '_', `time_slot`)
                           ELSE NULL END
                    ) STORED COMMENT '用户维度键：用户+日期+时段，防同一用户占多个座位',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_active` (`active_key`),
  UNIQUE KEY `uk_user_active` (`user_active_key`),
  KEY `idx_user_date` (`user_id`, `reserve_date`),
  KEY `idx_room_date` (`room_id`, `reserve_date`),
  KEY `idx_seat` (`seat_id`),
  KEY `idx_status_settle` (`reserve_status`, `settle_time`),
  KEY `idx_create` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='预约（核心表：双 STORED 生成列唯一索引防超卖）';
```

- 主键 `id`；**逻辑外键** `user_id → user.id`、`room_id → room.id`、`seat_id → seat.id`（列注释标明；原均为 `ON DELETE RESTRICT`，历史预约必须保留、禁止物理删关联主体，现由应用层保证，**DB 无外键兜底**）；唯一索引 `uk_active`(active_key)、`uk_user_active`(user_active_key)；普通索引 `idx_user_date`（我的预约按用户+日期，同时兜底 user_id 查询）、`idx_room_date`（座位图按自习室+日期，同时兜底 room_id 查询）、`idx_seat`（**本次新增**，兜底按座位反查预约，补回原 fk_res_seat 的隐式索引）、`idx_status_settle`（结单扫描与趋势按状态+结单时刻）、`idx_create`（趋势 create 分组）；删除策略：**禁止物理删除**（预约是历史事实，取消/完成只改状态）。
- 为什么这样改：删除 3 条外键后其隐式索引消失，`user_id` / `room_id` 已分别由 `idx_user_date` / `idx_room_date` 以前导列覆盖，唯 `seat_id` 原先无任何显式索引，故新增 `idx_seat`，避免座位维度反查全表扫描。
- 为什么这样定：`reserve_date` 用 `DATE` 参与 `CONCAT`，MySQL 会按 `YYYY-MM-DD` 定长拼接，键格式稳定；`user_id`/`seat_id` 为数字，定长拼接不会因数字位数变化产生碰撞（分隔符 `_` 隔离）。
- 为什么这样定：`room_id` 与 `seat_id` 同时落库但以 `seat_id` 为关联权威（PRD BR-017）；提交时校验二者一致（PRD 3.10.2），避免跨自习室预约。
- **预约上限**：本文**不设**单用户"多日累计可预约总数"上限，仅保留上游既有约束（同日同时段仅 1 座，由 `user_active_key` 强制）；若需防恶意囤位须新增规则与错误码，见第 10 章 C-12。

> **防超卖与软占用双重约束机理（本设计的核心）**
>
> | 要素 | 取值 | 作用 |
> | ---- | ---- | ---- |
> | 唯一键列组合（座位维度） | `(active_key)` = `(seat_id, reserve_date, time_slot)` | 一个座位在同一天同一时段，最多 1 个有效预约 |
> | 唯一键列组合（用户维度） | `(user_active_key)` = `(user_id, reserve_date, time_slot)` | 一个用户在同一天同一时段，最多占 1 个座位 |
> | 生成列表达式 | `CASE WHEN reserve_status=0 THEN CONCAT(...) ELSE NULL END` | 只有「待使用(0)」才生成非空键 |
> | 状态标志位（即逻辑占用位） | `reserve_status`：0=占用；1/2/3=不占用 | 预约表**不设 `is_deleted`**；其"是否占用唯一键"由 `reserve_status` 决定 |
> | 已"删除"（取消/结单/释放）为何跳出唯一键 | 状态由 0 变为 1/2/3 时，生成列自动重算为 `NULL`；MySQL 唯一索引中 **NULL 互不冲突**（多个 NULL 允许共存），因此历史行不再占用键，同座位同时段可立即被再次预约 | 无需物理删除历史记录，取消率 `cancelRate` 统计得以保留 |
>
> 结论：`reserve_status=0` 是"未删除/有效"状态，`reserve_status IN (1,2,3)` 是"已失效/已删除"状态——正是这个取值切换让历史行天然跳出唯一键，同时完整保留历史用于统计（与 PRD 3.7、BR-001/002 一致）。

### 2.4 社区域

```sql
-- ---------- 8. 帖子分类 post_category ----------
CREATE TABLE `post_category` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '分类 id',
  `name`        VARCHAR(50) NOT NULL COMMENT '分类名，全表唯一，重名 4007',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间（支撑默认 createTime 排序）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_name` (`name`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='帖子分类';
```

- 主键 `id`；唯一索引 `uk_name`（4007）；删除策略：**RESTRICT**（仍有帖子引用禁止删，返回 4006，写审计 `deleteCategory`）；**逻辑关联**：被 `post.category_id` 引用，删除前由应用层先查，DB 无外键兜底（见 3.8）。
- 为什么这样改：原依赖 `fk_post_category` 的 DB 兜底已不存在，明确写明应用层责任，与 1.4、3.8 口径一致。

```sql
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
```

- 主键 `id`；**逻辑外键** `category_id → post_category.id`（列注释标明；原 `ON DELETE RESTRICT`，删除分类前应用先查返回 4006，**DB 无外键兜底**，见 3.8）；普通索引 `idx_category`（同时兜底原外键列查询）、`idx_author`（我的帖子）、`idx_hot`（热度排序 `like_count+comment_count`）、`idx_create`；删除策略：**级联物理删除**（删帖时由应用层同事务按序清理 comment/post_like/view_record，见 3.7，DB 无 CASCADE）；计数字段 `view_count`/`like_count`/`comment_count` **一律原子更新 `col=col±1`，禁止读改写**（PRD BR-034）。
- 为什么这样改：删掉 `fk_post_category` 后分类存在性校验转移到应用层；删帖级联从 DB 隐式 CASCADE 改为 3.7 的显式事务，故删除策略说明同步改写。
- 为什么这样定：`images` 用 JSON 列存 `string[]`，与 API 的 `images: string[]` 一一对应，避免分隔符解析歧义。

```sql
-- ---------- 10. 帖子点赞 post_like ----------
CREATE TABLE `post_like` (
  `id`          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `post_id`     BIGINT UNSIGNED NOT NULL COMMENT '帖子 id【逻辑外键 → post.id；原 ON DELETE CASCADE，现由删帖事务显式删除（3.7），DB 无外键约束】',
  `user_id`     BIGINT UNSIGNED NOT NULL COMMENT '用户 id',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '点赞时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_post_user` (`post_id`, `user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='帖子点赞（幂等唯一键）';
```

- 主键 `id`；**逻辑外键** `post_id → post.id`（列注释标明；原 `ON DELETE CASCADE`，删帖时由 3.7 事务显式清理，**DB 无外键/CASCADE**）；唯一索引 `uk_post_user(post_id,user_id)`（点赞幂等，且 `post_id` 为前导列，已兜底原外键列查询，无需另加 `idx_post`）；删除策略：随删帖事务物理删除。
- 为什么这样改：取消 CASCADE 后，点赞行必须由删帖事务按 `post_id` 显式删，否则残留孤儿；`uk_post_user` 的前导列已覆盖按 post_id 定位，索引无需新增。
- 为什么这样定：`INSERT IGNORE` 依赖唯一键判重，`affectedRows=1` 才计数 +1（见 3.4）。

```sql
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
```

- 主键 `id`；**逻辑外键** `post_id → post.id`（列注释标明；原 `ON DELETE CASCADE`，删帖时由 3.7 事务显式清理，**DB 无外键/CASCADE**）；普通索引 `idx_post`（同时兜底原外键列查询与删帖事务按 post_id 定位）、`idx_author`（我的评论）；删除策略：随删帖事务物理删除；管理员单条删评论时同事务 `comment_count=comment_count-1`（PRD BR-031）。
- 为什么这样改：CASCADE 取消后评论必须由删帖事务显式清理；`idx_post` 已存在，删帖的 `WHERE post_id=?` 可命中索引，无需新增索引。

```sql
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
```

- 主键 `id`；**无外键**（`target_type` 为多态，无法用单一外键约束；帖子删除时按 `(target_type=post, target_id)` 同事务显式清理，PRD BR-031）；唯一索引 `uk_view(visitor_id,target_type,target_id,view_date)`（当日去重）；普通索引 `idx_target`（删帖清理的定位索引）；删除策略：物理删除（随目标内容清理）。
- 为什么这样改：**本表 DDL 在本次改造中保持不变**——它本就没有物理外键（多态关联），原也不随任何 DB CASCADE 清理；改造后由删帖事务显式按 `(target_type='post', target_id)` 删除（3.7），消除浏览记录孤儿。
- 为什么这样定：`visitor_id` 用 VARCHAR(64) 兼容"登录 uid 数字"与"未登录 IP+UA 摘要/cookie 指纹字符串"两种形态。

```sql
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
```

- 主键 `id`；**逻辑外键** `user_id → user.id`（列注释标明；原 `ON DELETE RESTRICT`，用户禁止物理删、封禁替代，**DB 无外键兜底**）；普通索引 `idx_user`（我的反馈，同时兜底原外键列查询）、`idx_status`（后台筛选）；删除策略：无删除路径（保留处理记录）；处理时写审计 `handleFeedback`。
- 为什么这样改：用户本就无物理删除路径，原外键无实际触发场景；`idx_user` 已存在，删除外键不影响我的反馈查询与索引覆盖。

### 2.5 内容域

```sql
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
```

- 主键 `id`；无外键；普通索引 `idx_publish(publish_status,publish_time)`（C 端已发布列表按发布时间排序）；删除策略：物理删除（写审计 `deleteContent`）。
- 为什么这样定：`publish_status=0` 草稿对 C 端不可见，按 ID 访问返回 4001（PRD BR-022）。

```sql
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
```

- 主键 `id`；普通索引 `idx_publish`、`idx_view`（首页热门 `sort=viewCount`）；删除策略：物理删除（写审计）；计数字段 `view_count` 原子更新。

```sql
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
```

- 主键 `id`；普通索引 `idx_sort`（默认按 sort 升序）；删除策略：物理删除（写审计 `deleteContent`）。
- 为什么这样定：新增 `create_time` 字段是为了满足 API 2.6「其余列表默认 createTime 排序」与 PRD 3.6「排序字段必须在实体中存在」，避免排序字段无支撑（第 10 章 C-11 记录该字段为本文补齐）。

### 2.6 审计域

```sql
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
```

- 主键 `id`；**逻辑外键** `admin_id → admin.id`（列注释标明；原 `ON DELETE RESTRICT`，管理员无删除接口、以停用替代，**DB 无外键兜底**）；普通索引 `idx_admin`（同时兜底原外键列查询）、`idx_action_time`、`idx_create`（审计分页按 createTime 倒序、归档按时间清理）；删除策略：**只增不删**（在线表保留 N 个月后归档，见 8.6）；`action_name` 为后端按 action 派生的中文名，不落库（API 附录 C）。
- 为什么这样改：管理员无物理删除路径，原外键无实际触发场景；`idx_admin` 已存在，删除外键不影响按管理员筛选审计。
- 为什么这样定：`admin_name` 冗余存储名称快照，避免管理员改名后历史审计显示错乱；`target` 用 JSON 直接对应 API 的 `target` JSON 字符串。

### 2.7 表-策略速查

| # | 表 | 主键 | 逻辑关联（DB 无 FK） | 唯一索引 | 关键普通索引 | 删除策略 |
| -- | -- | ---- | -------------------- | -------- | ------------ | -------- |
| 1 | `user` | id | — | uk_username | — | 禁物理删（封禁） |
| 2 | `admin` | id | — | uk_username | — | 禁删（停用） |
| 3 | `time_slot_dictionary` | id | — | uk_code | — | 不可删（字典） |
| 4 | `room_category` | id | — | uk_name | — | RESTRICT（4003，应用层） |
| 5 | `room` | id | →room_category | — | idx_category/idx_name | 软删（4002，应用层级联座位） |
| 6 | `seat` | id | →room | uk_room_seatno | idx_room | 软删（4004） |
| 7 | `reservation` | id | →user/room/seat | uk_active/uk_user_active | idx_seat/idx_user_date/idx_room_date/idx_status_settle/idx_create | 禁物理删（状态流转） |
| 8 | `post_category` | id | — | uk_name | — | RESTRICT（4006，应用层） |
| 9 | `post` | id | →post_category | — | idx_category/idx_author/idx_hot/idx_create | 级联物理删（3.7 显式事务） |
| 10 | `post_like` | id | →post | uk_post_user | —（uk_post_user 前导列覆盖） | 随删帖事务物理删 |
| 11 | `comment` | id | →post | — | idx_post/idx_author | 随删帖事务物理删 |
| 12 | `view_record` | id | —（多态） | uk_view | idx_target | 随删帖事务显式物理删 |
| 13 | `feedback` | id | →user | — | idx_user/idx_status | 无删除 |
| 14 | `announcement` | id | — | — | idx_publish | 物理删（审计） |
| 15 | `news` | id | — | — | idx_publish/idx_view | 物理删（审计） |
| 16 | `banner` | id | — | — | idx_sort | 物理删（审计） |
| 17 | `audit_log` | id | →admin | — | idx_admin/idx_action_time/idx_create | 只增不删（归档） |

> **为什么这样改**：速查表原「外键」列画的是物理外键箭头，改造后 DB 已无外键，改列名为「逻辑关联（DB 无 FK）」并保留箭头表示应用层维护的关联语义；同时给 `reservation` 的关键索引补上本次新增的 `idx_seat`，给级联删除相关行标注「显式事务」，与 DDL 及 3.7 保持一致。

> 计数字段（`post.view_count`/`post.like_count`/`post.comment_count`/`news.view_count`）在 DDL 中均已标注：**一律 `SET col=col±1` 原子更新，禁止读改写**（并发读改写会丢更新）。各计数的触发条件见 3.4 与 PRD 3.7。

## 三、关键流程时序设计

### 3.1 下单防超卖：直接 INSERT + 唯一键兜底 + 回查定码

**核心原则**：不采用"先查后写"（存在 TOCTOU 竞态：查到空位后、写入前被他人抢占）；直接 `INSERT`，由 DB 唯一索引做最终裁决；捕获 1062 后**回查定码**。

**为什么回查而非仅按索引名定码**：MySQL 的 1062 异常文本包含 `Duplicate entry '...' for key 'uk_xxx'`，但（1）索引名在不同 MySQL 版本、不同驱动/ORM 封装下的可获取性与格式不一致（如 MyBatis/各语言驱动是否把 key 名暴露到标准异常字段不统一）；（2）两索引同时冲突时 DB 只报其一，按名映射无法还原"两者都冲突"的真实场景；（3）依赖错误文本解析脆弱、易随版本升级失效。因此以**回查两个维度的现存有效预约**为权威定码依据，索引名仅作辅助日志，不作为判定分支的唯一来源。此项与上游 PRD 3.7 / API 2.8 的"按索引名映射"口径存在差异，已登记第 10 章 C-01，需上游确认后定稿。

**前置校验（写之前，非防超卖，仅参数与规则校验）**：

1. 解析 token 取 `uid`（不信任请求参数）；
2. 校验 `seat_id` 所属自习室 == 入参 `room_id`，不一致 → HTTP 400 + `code=0`；
3. 校验 `room` 存在且 `is_deleted=0` 且 `room_status=1`，否则 `2003`；
4. 校验 `reserve_date` ∈ [今日, 今日+6]（东八区自然日），否则 `2005`；
5. 校验 `time_slot` ∈ {1,2,3} 且 `reserve_date+start/end` 未开始/未结束且完全落在 `[open_time, close_time]`，否则 `2006`；
6. 上述均通过后，执行 INSERT。

**伪 SQL / 伪代码**：

```
START TRANSACTION;
TRY:
    INSERT INTO reservation(user_id, room_id, seat_id, reserve_date, time_slot, reserve_status)
    VALUES (uid, roomId, seatId, reserveDate, timeSlot, 0);
    -- active_key / user_active_key 由 DB 自动计算并写入，禁止在 INSERT 列表出现
    newId = LAST_INSERT_ID();
    COMMIT;
    RETURN success(data = buildReservationVO(newId));   -- 结构见 PRD 3.10.2

CATCH DuplicateKeyException(1062):
    ROLLBACK;
    -- 回查为权威定码：两个维度各查一次 reserve_status=0 的现存记录
    userHit = SELECT 1 FROM reservation
              WHERE user_id=uid AND reserve_date=reserveDate
                AND time_slot=timeSlot AND reserve_status=0 LIMIT 1;
    seatHit = SELECT 1 FROM reservation
              WHERE seat_id=seatId AND reserve_date=reserveDate
                AND time_slot=timeSlot AND reserve_status=0 LIMIT 1;
    IF userHit EXISTS:   RETURN 2004;        -- 用户维度优先（与 PRD 2004 优先于 2001 一致）
    ELSE IF seatHit EXISTS: RETURN 2001;
    ELSE:
        -- 理论罕见：1062 但两维均查不到（如对方在回查前已取消、生成列已置 NULL）
        -- 按用户维度优先兜底，并返回可诊断日志（含 1062 原始 key 名）
        log.warn("1062 but recheck empty", keyNameFromException);
        RETURN 2004;
```

**为什么回查仍不算"先查后写"**：回查发生在 **INSERT 失败之后**，仅用于把 1062 翻译成正确的业务码，不用于决定是否写入；写入的原子性与互斥性完全由 DB 唯一索引保证。回查时对方可能已取消（此时该维查不到），故需兜底分支（见上）。

**为什么用户维度优先**：PRD 3.3 / BR-002 明确"2004 判定优先于 2001"，回查顺序与之一致，避免用户同日占多座时被误提示为"座位被抢"。

**成功响应**：`data` 结构严格取 PRD 3.10.2（含新建 `id`、`roomName`/`seatNo` JOIN 派生、`slotName`/`reserveStatusName` 字典派生、`createTime`）。

### 3.2 时段末结单 CAS：即时结单 + 每日兜底

**时段时点表达式（全文统一）**：某预约的"时段开始时刻" = `TIMESTAMP(reserve_date, 时段字典.start_time)`，"时段结束时刻" = `TIMESTAMP(reserve_date, 时段字典.end_time)`。`end_time`/`start_time` 取自 `time_slot_dictionary`（前后端不硬编码）。**禁止写成 `reserve_date + end_time`**——MySQL 中 `DATE + TIME` 会退化为数值相加，结果错误。
>
> **触发条件**：当前时间 > 时段结束时刻，即 `NOW() > TIMESTAMP(reserve_date, 时段字典.end_time)`。

**两条路径**：

| 路径 | 调度时机 | 处理范围 | 为什么这样定 |
| ---- | ---- | ---- | ------------ |
| 主路径：每时段即时结单 | 每个时段 `end_time` 之后约 1–2 分钟（**12/17/22 后**，对应上午/下午/晚间三个时段的结束点）触发 | 该时段 `reserve_date` 对应、已结束的 `reserve_status=0` 记录 | 及时释放"有效预约数"口径并生成 `settle_time`，趋势数据接近实时 |
| 兜底路径：每日补偿 | 每日 03:00（东八区） | 截止运行中仍为 `reserve_status=0` 且 `reserve_date < 今日` 的所有遗留记录 | 覆盖主路径因宕机/漏跑/新增记录造成的遗漏，保证状态最终一致 |

> **为什么这样改（D-1）**：原表写「08/12/17/22 后」，但 08:00 是上午段的**开始**时刻、不是结束点；系统只有 12:00 / 17:00 / 22:00 三个结束点，保留 08 会让运维多排一个永远扫不到待结单记录空任务。已删去 08，与时段字典初始化（1.2/2.2）、8.1 任务清单口径一致。

**先筛集合再 CAS（防误伤与可审查）**：上游 PRD 6.3 要求"先 `SELECT id` 得到实际待结单集合 → 按集合 CAS 更新 → 仅对实际更新的 id 记日志"。伪 SQL：

```
START TRANSACTION;   -- 行锁须在事务内持有到 COMMIT，否则 SKIP LOCKED 形同虚设
-- 1) 筛出实际待结单集合（当前读，排除已被取消/强退的）
SELECT id FROM reservation
WHERE reserve_status = 0
  AND reserve_date < CURDATE()                         -- 兜底路径；即时路径改为按具体 reserve_date+time_slot 过滤
  AND TIMESTAMP(reserve_date, (SELECT end_time FROM time_slot_dictionary WHERE code=time_slot)) < NOW()
  FOR UPDATE SKIP LOCKED;                              -- 多实例调度时避免重复锁同一批
ids = ...;

-- 2) 批量 CAS：只有仍为 0 的行才更新；settle_time 写真实结单时刻
UPDATE reservation
SET reserve_status = 1, settle_time = NOW()
WHERE id IN (ids...) AND reserve_status = 0;
-- active_key / user_active_key 随状态自动变 NULL，禁止在 SET 显式赋值
affected = ROW_COUNT();

-- 3) 幂等与日志：仅对真正更新的 id 写结单日志；affected=0 的行跳过、不回写
COMMIT;
log.info("settle affected=", affected);
```

- **幂等判据**：`affectedRows`（`ROW_COUNT()`）——重复执行时行已是 `reserve_status=1`，`WHERE reserve_status=0` 不匹配，`affected=0`，不重复记日志、不重复写 `settle_time`。
- **防跨天口径错乱**：`settle_time` 写 `NOW()`（真实结单时刻，与 PRD 5.1 一致）。即时路径在时段末触发，`settle_time` 与 `reserve_date` 同日；兜底路径在次日 03:00 触发，遗留记录的 `settle_time` 会落在次日——这是**真实结单时刻**，趋势图 `type=used` 按其分组即为"当日真实结单量"（PRD 5.1 口径）。若上游要求"结单日必须等于预约日"则需改口径，已登记第 10 章 C-05。
- **为什么 `FOR UPDATE SKIP LOCKED`**：多实例部署时多个调度器可能同时跑，跳过已被锁的行可避免重复结单与死锁；结合 CAS，即使都取到同批也只有一行更新成功。
- **状态写入一律 CAS**：与取消/强退共用"禁止无条件按主键覆盖状态"的约束（PRD BR-026）。

### 3.3 取消预约 CAS：带 userId 防越权 + 状态条件防并发

**用户取消**（PRD 3.7 / BR-029）：

```
-- 1) 先按 (id, userId) 查归属，查不到一律 2007（不区分"不存在"与"他人"，防枚举）
r = SELECT id, reserve_status, reserve_date, time_slot FROM reservation
    WHERE id=? AND user_id=uid;
IF r NOT FOUND: RETURN 2007;

-- 2) 状态与时点校验（时段开始时刻取自时段字典）
IF r.reserve_status != 0: RETURN 2002;
IF NOW() >= TIMESTAMP(r.reserve_date, (SELECT start_time FROM time_slot_dictionary WHERE code=r.time_slot)):
    RETURN 2002;

-- 3) CAS 更新：带 userId + 状态条件，防越权与并发重复取消
UPDATE reservation SET reserve_status = 2
WHERE id=? AND user_id=uid AND reserve_status=0;
affected = ROW_COUNT();
IF affected = 0: RETURN 2002;   -- 已被封禁级联/强退/其他请求处理
RETURN success(data=null);      -- active_key/user_active_key 自动置 NULL，座位立即可再约
```

- 为什么 CAS 必须带 `userId`：预约 `id` 为自增整数、可枚举；若只按 `id` + 状态更新，用户 A 可用自己 token 取消用户 B 的预约（水平越权）。带 `userId=?`（取自 token）从 DB 层封死该路径（PRD BR-029）。
- 为什么先查后 CAS 不矛盾：此处"查"用于归属与业务码判定（2007/2002），最终写入仍由 CAS 的 `affectedRows` 兜底并发，不依赖查询结果做写入决策。

**管理员强制取消**（PRD 5.4 / BR-006）：`UPDATE reservation SET reserve_status=2 WHERE id=? AND reserve_status=0;` **不加 userId**（管理员已由 B 端 token 鉴权），`affected=0` 返回 2002，写审计 `forceCancelReservation`。

**封禁级联取消**（PRD 5.6 / BR-035）：与封禁操作同事务，批量 `UPDATE reservation SET reserve_status=2 WHERE user_id=? AND reserve_status=0;`（不加单条 id，批量 CAS），生成列自动释放，解封不恢复。

### 3.4 点赞：目标态幂等（非 toggle）

**契约**：`PUT /posts/{id}/like`，Body `{ "liked": true|false }`（目标态，非切换）。

```
START TRANSACTION;
IF liked == true:
    INSERT IGNORE INTO post_like(post_id, user_id) VALUES (pid, uid);
    IF ROW_COUNT() == 1:                       -- 新增成功，此前未点赞
        UPDATE post SET like_count = like_count + 1 WHERE id=pid;
    -- ROW_COUNT()==0：已点赞，目标态已达，不重复计数（幂等）
ELSE:
    DELETE FROM post_like WHERE post_id=pid AND user_id=uid;
    IF ROW_COUNT() == 1:                       -- 删除成功，此前已点赞
        UPDATE post SET like_count = like_count - 1 WHERE id=pid;
    -- ROW_COUNT()==0：本就未点赞，不重复计数
COMMIT;
RETURN success(data = { liked: liked, like_count: (SELECT like_count FROM post WHERE id=pid) });
```

- 为什么用 `INSERT IGNORE` + 唯一键：把"是否已点赞"的判定交给 `uk_post_user` 唯一索引，避免并发下两个请求都判定"未点赞"而重复 +1；`affectedRows` 是唯一权威。
- 为什么计数与记录同事务：保证 `like_count` 与 `post_like` 行数始终一致；任一步失败整笔回滚。
- 未登录：帖子列表/详情 `liked` 固定 `false`（PRD 4.6），点赞接口需登录，未登录不发送如请求（前端跳登录）。

### 3.5 浏览计数 viewCount：去重表 + 原子 +1

```
-- 帖子/资讯详情，登录 uid 或访客摘要 visitorId
START TRANSACTION;
INSERT IGNORE INTO view_record(visitor_id, target_type, target_id, view_date)
VALUES (visitorId, 'post', pid, CURDATE());
IF ROW_COUNT() == 1:                            -- 当日首次访问
    UPDATE post SET view_count = view_count + 1 WHERE id=pid;   -- 原子
COMMIT;
```

- 为什么 `view_date=CURDATE()`（东八区）：按自然日去重，与 PRD BR-020 的 `(visitorId,targetType,targetId,viewDate)` 唯一键一致。
- 为什么 IP+UA 摘要在高校场景失真：校园网多为 NAT 共享出口 IP，同一出口下大量学生 UA 相似（同型号手机/同浏览器版本），`IP+UA` 摘要会把不同学生合并成一个访客，导致 viewCount 严重偏低；该改进已登记第 10 章 C-09。

### 3.6 软删除的行锁检查（4002/4004）

```
START TRANSACTION;
SELECT ... FROM room WHERE id=? FOR UPDATE;        -- 目标行加排他行锁
exists = SELECT 1 FROM reservation WHERE room_id=? AND reserve_status=0 LIMIT 1;
IF exists: ROLLBACK; RETURN 4002;                  -- 有未完成预约，禁止删
UPDATE room SET is_deleted=1 WHERE id=?;           -- 软删
UPDATE seat SET is_deleted=1 WHERE room_id=? AND is_deleted=0;   -- 同事务级联软删座位
COMMIT;
```

- 为什么必须 `FOR UPDATE`：4002/4004 的"存在未完成预约"是应用层判断、无唯一索引可依赖；若不锁目标行，可能出现"检查后、删除前"恰好有新预约落入，造成"已软删自习室仍存在待使用预约"的脏数据（PRD BR-024）。
- 为什么级联软删座位同事务：避免残留"属于已删自习室的有效座位"（PRD BR-030）。
- **为什么这样改（外键改造关联）**：room/seat 原同时有 `fk_res_room` / `fk_res_seat` 的 `ON DELETE RESTRICT` 作 DB 兜底，改造后**只剩本节的 `FOR UPDATE` + 应用层校验**，DB 不再有任何兜底；本节原有检查照旧执行，责任边界见 3.8。

### 3.7 删帖事务：级联删除改为应用层显式按序删

**背景**：改造前 `post_like` / `comment` 依赖 `fk_like_post` / `fk_comment_post` 的 `ON DELETE CASCADE` 随 `post` 删除；`view_record` 因多态关联本就不受 CASCADE 约束。改造后 DB 无任何外键与级联，删帖必须由**应用层在同一事务内显式按序删除四张表**，否则残留点赞/评论/浏览记录孤儿。

**删除顺序**：`post_like` → `comment` → `view_record` → `post`。前三张按 `postId` 归属（`view_record` 按多态键），最后删 `post`；全部在同一事务内，任一步失败整笔回滚。

**完整伪 SQL / 伪代码**：

```
START TRANSACTION;

-- 0) 锁父行：串行化同一帖子的并发删除与写入（点赞/评论写入路径须先校验 post 存在）
SELECT id FROM post WHERE id=? FOR UPDATE;
IF NOT FOUND: ROLLBACK; RETURN 3001;              -- 帖子不存在，错误码沿用上游

-- 1) 先删子表（按 post_id 归属，均可命中显式索引）
DELETE FROM post_like
 WHERE post_id=?;                                  -- 命中 uk_post_user 前导列（原 CASCADE 改显式）

DELETE FROM comment
 WHERE post_id=?;                                  -- 命中 idx_post（原 CASCADE 改显式）

-- 2) view_record 多态、无外键、原本不随 CASCADE 清理：必须显式删，否则残留孤儿
DELETE FROM view_record
 WHERE target_type='post' AND target_id=?;         -- 命中 idx_target

-- 3) 最后删父表
DELETE FROM post WHERE id=?;
affected = ROW_COUNT();

-- 4) 计数口径：comment_count / like_count / view_count 是 post 行的冗余列，
--    随 post 行一起物理消失，无需、也不得在此对各计数做 -1 更新；
--    只有「管理员单条删评论」接口才需 comment_count=comment_count-1（3.4 / PRD BR-031）。
COMMIT;

-- 5) 事务外：将 post.images 中的 URL 交异步清理队列（8.2，引用校验后删物理文件）
```

- **为什么这样改**：`ON DELETE CASCADE` 是 DB 隐式行为，无法记日志、无法跨存储扩展；改为应用显式编排后，删除顺序可审查、任一步失败可整体回滚，且能把原本无人清理的 `view_record` 一并纳入。
- **为什么要先删子表再删父表**：事务内先清依赖行再删主体，可保证任一时刻中断（回滚）都不产生"父已删、子还在"的孤儿；顺序固定便于审计与压测复现。
- **为什么锁 `post` 行**：评论/点赞写入路径需先校验帖子存在（上游语义），对 post 行加锁可串行化"删除中又写入子行"的并发，避免事务刚删完子表又被插入新子行；该竞态仍需写入路径配合校验，属应用层责任（与 3.8 同类，DB 不再兜底）。
- **为什么不对计数做 -1**：帖子已物理删除，`comment_count` / `like_count` / `view_count` 作为其列随行消失，重复扣减既无意义又可能影响其他逻辑；仅在"帖子仍存在、只删单条子记录"的路径维护计数（8.5）。

### 3.8 RESTRICT 改为应用层校验（DB 无兜底）

**改造前**：分类删除（下有自习室/帖子 → 4003/4006）、自习室/座位删除（有未完成预约 → 4002/4004）是「应用先查 + DB 外键 `ON DELETE RESTRICT` 兜底」双保险。**改造后全部物理外键已删除，DB 不再有任何 RESTRICT 兜底，删除前的应用层存在性校验成为唯一防线。**

**必须落实的校验**（均在删除前、同一事务内执行，查到子记录即回滚并返回对应错误码，不得直接 DELETE）：

| 删除对象 | 应用层存在性校验 | 命中返回 | 原 DB 兜底 | 现在 |
| ---- | ---- | ---- | ---- | ---- |
| 自习室分类 `room_category` | `SELECT 1 FROM room WHERE category_id=? LIMIT 1`（含软删行，与原 FK 对全部引用行生效的语义一致） | 4003 | `fk_room_category` RESTRICT | 仅应用层 |
| 帖子分类 `post_category` | `SELECT 1 FROM post WHERE category_id=? LIMIT 1` | 4006 | `fk_post_category` RESTRICT | 仅应用层 |
| 自习室 `room` | `SELECT 1 FROM reservation WHERE room_id=? AND reserve_status=0 LIMIT 1`（3.6 已带 `FOR UPDATE`） | 4002 | `fk_res_room` RESTRICT | 仅应用层 |
| 座位 `seat` | `SELECT 1 FROM reservation WHERE seat_id=? AND reserve_status=0 LIMIT 1`（命中本次新增 `idx_seat`） | 4004 | `fk_res_seat` RESTRICT | 仅应用层 |

```
START TRANSACTION;
SELECT ... FROM room_category WHERE id=? FOR UPDATE;   -- 锁目标行，缩小竞态窗口
IF NOT FOUND: ROLLBACK; RETURN 4001;                    -- 分类不存在（错误码沿用上游）
IF EXISTS(SELECT 1 FROM room WHERE category_id=? LIMIT 1):   -- 不过滤 is_deleted，与原 FK 语义一致
    ROLLBACK; RETURN 4003;                              -- 应用层校验，DB 无外键兜底
DELETE FROM room_category WHERE id=?;
COMMIT;
```

- **为什么必须"先查后删"**：DB 已无外键，若直接 DELETE 父行，其子记录会成为逻辑孤儿（分类消失但自习室/帖子仍引用该 category_id），且不会有任何数据库错误阻止。
- **残留竞态窗口（如实标注）**："校验通过"与"DELETE 执行"之间仍存在极短窗口，期间可能有子记录被并发插入（例如刚查完分类下无自习室，随即有人新建了该分类的自习室），导致逻辑孤儿。该窗口在本系统**极小、可接受**：room / seat 采用**软删除**（`is_deleted=1`），并非物理删除父行，历史关联完整保留；仅分类为物理删除，而分类删除是低频后台操作、新增子记录须引用有效分类，窗口进一步收窄。若后续要求强一致，需在写入子记录的路径对父行加 `FOR UPDATE` 或引入一致性巡检任务，属演进项，本文不改上游语义。
- **为什么这样改**：把原先"应用 + DB 双保险"明确收敛为"仅应用层"，并在文档中写明校验点、错误码与竞态边界，避免后来人误以为仍有 DB 兜底而省略校验。

## 四、状态机与可见性

### 4.1 预约状态机全图

状态字段 `reserve_status`（0/1/2/3），双字段返回 `reserveStatus` + `reserveStatusName`（PRD 3.9）。

| 当前状态 | 目标状态 | 触发方 | 触发条件 / 动作 | 写入方式 | 生成列变化 | 错误码 |
| ---- | ---- | ---- | ---- | ---- | ---- | ---- |
| （无） | 待使用(0) | 用户 | 提交预约，INSERT 成功 | INSERT，唯一键兜底 | 生成 active_key/user_active_key 占位 | 2001/2004/2005/2006 |
| 待使用(0) | 已取消(2) | 用户本人 | 本人预约、未到开始时刻 | CAS `WHERE id=? AND user_id=? AND status=0` | 两键自动置 NULL | 2002/2007 |
| 待使用(0) | 已取消(2) | 管理员 | 强制取消，写审计 forceCancelReservation | CAS `WHERE id=? AND status=0`（不加 uid） | 自动 NULL | 2002 |
| 待使用(0) | 已取消(2) | 系统 | 封禁用户级联取消，同事务批量 | CAS `WHERE user_id=? AND status=0` | 自动 NULL | — |
| 待使用(0) | 已完成(1) | 定时任务 | 当前时间 > reserve_date+end_time，写 settle_time=NOW() | CAS `WHERE id IN(...) AND status=0` | 自动 NULL | — |
| 待使用(0) | 已释放(3) | 定时任务 | V3 签到上线后超时未签到；**v1 不产生该状态** | CAS `WHERE status=0` | 自动 NULL | — |

**关键结论**：
- "已完成(1)"**只由定时结单任务产生**（时段结束自动结单），代表履约完成，**不依赖 v1 签到**（v1 无签到校验，PRD 1.3 / 3.7）。任何"用户签到"路径在 v1 不存在。
- 所有 →2 的成因（用户取消/管理员强退/封禁级联）**统一计入看板 `cancelCount`**（PRD 3.7）。
- 状态只能单向从 0 流出；1/2/3 为终态，不再流转（无"恢复预约"路径，解封不恢复）。
- 三个"占用失效"状态（1/2/3）的共同点：生成列为 NULL、不再占用座位时段、可被再次预约。

### 4.2 状态互斥与并集证明（对齐 cancelRate）

定义集合（全部预约记录按 `reserve_status` 分区）：

| 分区 | 状态 | 看板字段 | 是否占用唯一键 |
| ---- | ---- | -------- | ---- |
| A | 0 待使用 | `pendingCount` | 是（生成列非 NULL） |
| B | 1 已完成 | `completedCount` | 否 |
| C | 2 已取消 | `cancelCount` | 否 |
| D | 3 已释放 | `releasedCount` | 否 |

- **互斥性**：`reserve_status` 为单值枚举，任一记录必属且仅属 A/B/C/D 之一，四集合两两不交。
- **完备性**：`A ∪ B ∪ C ∪ D = 全部预约记录`（枚举无第五值）。
- **有效预约**：`effectiveCount = A + B = reserve_status IN (0,1)`（PRD 3.7）。
- **取消率**：`cancelRate = cancelCount / (effectiveCount + cancelCount + releasedCount) = C / (A+B+C+D)`，分母即全部记录数；**分母为 0（无任何预约）时固定返回 0**（PRD 3.7 / BR-036）。
- **类型约定**：`cancelRate` 为 double、取值 0–1、保留 4 位小数（如 12/(240+12+0)=0.0476，与 API B48 示例一致），前端再格式化百分比。
- **v1 特例**：D=3 恒为 0（`releasedCount=0`），但公式仍包含 D，保证 V3 签到上线后口径不变。

### 4.3 软删除可见性矩阵

**判定总则**（PRD 5.2 / BR-030）：`is_deleted=0` 过滤**只用于"可选资源查询"**（列表、座位图、新增预约校验）；**展示型 JOIN 不过滤软删**（我的预约、预约管理列表派生 `seat_no`/`room_name` 时用 LEFT JOIN 且不加 `is_deleted` 条件，避免历史记录字段变 NULL）。

| 场景 \ 对象状态 | 已软删（is_deleted=1） | 已关闭（room_status=0 / publish_status=0） | 已驳回 | 说明 |
| ---- | ---- | ---- | ---- | ---- |
| 自习室列表 `GET /rooms` | 不可见（过滤 is_deleted=0） | 可见，卡片"去预约"禁用 | 上游无此态 | 已关闭详情可看（PRD 4.3） |
| 自习室详情 `GET /rooms/{id}` | 不可见，返回 2003 | **可见**（正常展示） | 上游无此态 | 关闭态详情不拦截 |
| 座位图 `GET /rooms/{id}/seats` | 不可见，返回 2003 | 不可约，返回 2003（与预约同口径，PRD 3.3 / API 2.4 的 2003 定义含"已关闭"，明确"座位图与预约均适用"） | 上游无此态 | 已预约座位仍返回标 reserved |
| 我的预约列表（展示型 JOIN） | **可见**（JOIN 不过滤软删，显示原 seat_no/room_name） | 不适用（历史记录） | 上游无此态 | 防历史字段变 NULL |
| 预约管理列表（B 端 JOIN） | **可见**（同上） | 不适用 | 上游无此态 | 同上 |
| 看板统计 | 含已删自习室的历史数据（roomCount 用 is_deleted=0 另外算） | 含历史 | 上游无此态 | PRD 5.2 |
| 资讯/公告 C 端列表详情 | 物理删除不可见 | 草稿不可见，按 ID 访问 4001 | 上游无此态 | PRD BR-022 |
| 帖子列表/详情 | 物理删除不可见（3001） | 不适用 | 上游无此态 | PRD 4.6 |

> **"已驳回"说明**：上游 PRD / API 中**不存在"驳回"状态**（帖子、资讯、公告、反馈均无 reject 态；反馈只有 handleStatus 0/1）。本设计不臆造该状态，矩阵中标注"上游无此态"。若产品后续引入审核驳回，需新增状态枚举、错误码与接口字段，已登记第 10 章 C-04。

**软删关联查询实现要点**：
- 可选资源查询：`WHERE is_deleted=0`（room、seat）。
- 展示型 JOIN：`LEFT JOIN seat s ON r.seat_id=s.id`（**不写 `AND s.is_deleted=0`**），`LEFT JOIN room rm ON r.room_id=rm.id`（同上）。
- B 端座位列表须同时校验 `room.is_deleted=0`（PRD 5.2），避免展示已删自习室的座位。

### 4.4 审计 action 枚举（全量，对齐 API 附录 C）

枚举值（camelCase，落 `audit_log.action`；`action_name` 中文由后端按表派生返回，不落库）：

`login`、`changePassword`、`forceCancelReservation`、`banUser`、`unbanUser`、`createAdmin`、`updateAdmin`、`createRoom`、`updateRoom`、`deleteRoom`、`generateSeats`、`updateSeat`、`deleteSeat`、`createCategory`、`updateCategory`、`deleteCategory`、`publishContent`、`deleteContent`、`handleFeedback`。

- 5.5 删除/处理接口映射：帖子/评论/轮播图/资讯/公告删除 → `deleteContent`；两类分类删除 → `deleteCategory`；反馈处理 → `handleFeedback`；资讯/公告发布 → `publishContent`（PRD 5.5 / BR-035）。
- 增长量级与归档策略见 8.6。

## 五、看板统计口径（含计算 SQL）

> 全部口径对齐 PRD 5.1 / 3.7 与 API B48–B51。核心原则：**卡片为截至查询时刻的存量快照、无时间窗；只有趋势接口有近 7 天时间窗**。

### 5.1 统计卡片 `GET /admin/dashboard/stats`

**单条 SQL 一次算出全部指标**（避免多次往返；全部为存量快照，无 WHERE 时间条件）：

```sql
SELECT
  (SELECT COUNT(*) FROM room    WHERE is_deleted=0)                       AS room_count,
  (SELECT COUNT(*) FROM news)                                              AS news_count,
  (SELECT COUNT(*) FROM post)                                              AS post_count,
  COUNT(*)                                                                 AS total_reservation,
  SUM(CASE WHEN reserve_status IN (0,1) THEN 1 ELSE 0 END)                 AS effective_count,
  SUM(CASE WHEN reserve_status = 0 THEN 1 ELSE 0 END)                      AS pending_count,
  SUM(CASE WHEN reserve_status = 1 THEN 1 ELSE 0 END)                      AS completed_count,
  SUM(CASE WHEN reserve_status = 2 THEN 1 ELSE 0 END)                      AS cancel_count,
  SUM(CASE WHEN reserve_status = 3 THEN 1 ELSE 0 END)                      AS released_count,
  ROUND(
    CASE WHEN COUNT(*) = 0 THEN 0
         ELSE SUM(CASE WHEN reserve_status = 2 THEN 1 ELSE 0 END) / COUNT(*)
    END, 4)                                                                AS cancel_rate
FROM reservation;
```

| 字段 | 分子/分母 | 是否含历史 | 时间字段 | 对齐 |
| ---- | ---- | ---- | ---- | ---- |
| room_count | `is_deleted=0` 计数 | 仅未删 | 无（快照） | PRD 5.1 |
| news_count / post_count | 现存行数（物理删除不计） | 含全部历史 | 无 | PRD 5.1 |
| effective_count | status IN (0,1) | 含历史 | 无 | 3.7 |
| pending_count | status=0 当前存量 | 当前 | 无 | 3.7 |
| completed_count | status=1（结单量） | 含历史 | 无 | 5.1 |
| cancel_count | status=2（含用户取消/强退/封禁级联） | 含历史 | 无 | 3.7 |
| released_count | status=3（v1 恒 0） | 含历史 | 无 | 3.7 |
| cancel_rate | `cancel_count / total`；分母 0 → 0 | 含历史 | 无 | 3.7 / BR-036 |

- 为什么 `COUNT(*)` 作分母：`effective+cancel+released = 全部记录`（4.2 完备性），等价于 API 的 `(effectiveCount+cancelCount+releasedCount)`；分母为 0 时 `(COUNT(*)=0)` 分支返回 0，避免除零。
- 为什么 `ROUND(...,4)`：API 约定 4 位小数 double，前端格式化百分比。

### 5.2 近 7 天趋势 `GET /admin/dashboard/trends?type=create|used`

**创建量（type=create）**——按 `create_time` 分组：

```sql
SELECT DATE(create_time) AS date, COUNT(*) AS count
FROM reservation
WHERE create_time >= DATE_SUB(CURDATE(), INTERVAL 6 DAY)   -- 含今日共 7 天
  AND create_time <  DATE_ADD(CURDATE(), INTERVAL 1 DAY)
GROUP BY DATE(create_time)
ORDER BY date;
```

**使用量/结单量（type=used，运营默认）**——按 `settle_time` 分组：

```sql
SELECT DATE(settle_time) AS date, COUNT(*) AS count
FROM reservation
WHERE reserve_status = 1
  AND settle_time IS NOT NULL
  AND settle_time >= DATE_SUB(CURDATE(), INTERVAL 6 DAY)
  AND settle_time <  DATE_ADD(CURDATE(), INTERVAL 1 DAY)
GROUP BY DATE(settle_time)
ORDER BY date;
```

- 为什么 `type=used` 用 `settle_time` 而非 `reserve_date`：后者会让"今日结单量"随当天时段陆续结束而递增、不同查询时刻结果不同；`settle_time` 是真实结单时刻，按日分组稳定（PRD 5.1 / BR-036）。
- 为什么窗口用 `>= CURDATE()-6 AND < CURDATE()+1`：覆盖含今日的近 7 个自然日，排除未来边界；`CURDATE()` 在东八区会话下取当日。
- 返回结构 `{ "points": [ { "date", "count" } ] }`（API B49）；某日无数据应补 `count=0` 的点由应用层生成（SQL 只返回有数据的分组）。

### 5.3 分类分布 `GET /admin/dashboard/room-category` / `post-category`

**自习室分类分布**（与 `room_count` 同口径，含 0 数量分类）：

```sql
SELECT c.id AS category_id, c.name AS category_name,
       COUNT(r.id) AS count
FROM room_category c
LEFT JOIN room r ON r.category_id = c.id AND r.is_deleted=0   -- 过滤放 ON，保留 0 数量分类
GROUP BY c.id, c.name
ORDER BY c.id;
```

**帖子分类分布**（与 `post_count` 同口径）：

```sql
SELECT c.id AS category_id, c.name AS category_name,
       COUNT(p.id) AS count
FROM post_category c
LEFT JOIN post p ON p.category_id = c.id                       -- 现存帖子（物理删除不计）
GROUP BY c.id, c.name
ORDER BY c.id;
```

- 为什么过滤条件放 `ON` 而非 `WHERE`：`LEFT JOIN` 后若在 WHERE 过滤 `r.id` 会把 0 数量分类也过滤掉，违反"含 0 数量分类以与字典对齐"（PRD 5.1）。

## 六、时段与服务器时间

> 本章给出设计层结论。其中 `server_time` 响应字段与"房间详情下发可用时段列表"属于**上游接口响应结构未定义的新增字段**，已登记第 10 章 C-02 / C-03，需上游确认后写入 API 契约；在确认前，本文仅给出后端生成逻辑，前端不得据此改造。

### 6.1 服务器时间统一下发

**机制**：后端在以下**只读**接口的响应中携带 `serverTime`（`YYYY-MM-DDTHH:mm:ss`，东八区），前端一律以它判断"时段已开始/已结束/取消截止"，禁止依赖客户端本地时钟（客户端时间可被用户篡改或与服务器时区不一致）。

| 接口 | 是否带 serverTime | 用途 |
| ---- | ---- | ---- |
| `GET /api/time-slots` | 建议带（字典响应外层 data 增加字段或独立字段） | 时段控件初始化即拿到服务器基准时间 |
| `GET /rooms/{roomId}/seats` | 建议带 | 座位图按服务器时间置灰已开始时段 |
| `GET /reservations/my` | 建议带 | 判断每条预约是否仍可取消 |
| `GET /rooms/{roomId}` | 建议带 | 详情展示可用时段时判定 |

> **设计结论**：`serverTime` 建议置于统一响应外层（与 `code`/`msg`/`data` 平级）或作为公共头 `X-Server-Time` 下发，避免污染各接口 `data` 结构。具体落地形态需上游拍板（第 10 章 C-02）。

**为什么这样定**：取消截止与结单判定使用服务器 `NOW()`（PRD 3.7），前端若用本地时钟会与后端判定不一致——例如客户端时间慢 5 分钟，用户看到"可取消"但后端返回 2002。统一下发 `serverTime` 消除该偏差。

### 6.2 时段可用性后端化

**房间详情 `GET /rooms/{roomId}` 建议下发 `availableTimeSlots`**（该室当日可用时段列表），由后端用 `room.open_time`/`close_time` 与时段字典做"是否完全落在开放区间"判定后返回，避免前端复刻判定逻辑导致与 2006 不一致。

**判定规则**（PRD 1.3 / BR-018）：时段 `[start_time, end_time]` **完全落在** `[open_time, close_time]` 内才可用，即 `open_time <= start_time AND end_time <= close_time`。开放时间只需 `open_time < close_time`（如 07:00、08:30 均合法），不要求对齐时段边界。

**伪代码**：

```
available = []
FOR slot IN time_slot_dictionary ORDER BY code:
    IF slot.start_time >= room.open_time AND slot.end_time <= room.close_time:
        # 再按服务器时间剔除已开始/已结束的时段（与 3.1 前置校验、2006 判定同口径）
        IF TIMESTAMP(reserveDate, slot.start_time) <= serverNow:   # 已开始（含进行中）
            CONTINUE
        IF TIMESTAMP(reserveDate, slot.end_time)   <= serverNow:   # 已结束
            CONTINUE
        available.append({ code, name, startTime, endTime })
RETURN available
```

**固定三段粒度的固有局限与兜底**（PRD 1.3 / BR-018）：时段固定为 08–12/13–17/18–22 三段。若自习室开放区间不被三段整除（如 09:00–17:00），可能没有任何时段"完全落在"区间内：
- 上午段 08:00 起 < 09:00 → 不可用；
- 下午段 13–17 完全落在 09–17 → 可用；
- 若区间为 09:30–11:30，则三段均不满足 → **该室无可用时段**，前端置灰全部时段并提示"当前自习室无满足开放时间的预约时段"，**不返回错误码**（不对齐边界只是不可选，PRD 5.2）。
- 这一局限源于固定粒度；彻底解决需引入自定义时段（超出 v1 范围，第 10 章 C-06 记录为待上游确认的演进项）。

## 七、鉴权与令牌体系设计

> 全部对齐 PRD 2 章 / 3.8、API 2.5。JWT 载荷：**`aud`（c/b）、`uid`/`aid`、`tokenVersion`、`exp`**，禁止用通用 `id` 承载身份（BR-033）。

### 7.1 tokenVersion 吊销机制：实现位置与判定时序

**存储**：`user.token_version`、`admin.token_version`（INT UNSIGNED，初始 0，见 2.1 DDL）。签发 JWT 时把当前版本写入载荷 `tokenVersion` 声明。

**鉴权中间件判定时序（顺序不可颠倒，决定错误码归属）**：

```
1. 验签 + exp 校验                     失败 → HTTP 401
2. 校验 aud 与接口所属端一致            不符 → HTTP 403 + code=0（files/upload 为双端例外）
3. 实时查账号状态（DB 查，不用载荷缓存）：
     user.account_status=0            → HTTP 403 + code=1003
     admin.admin_status=0             → HTTP 403 + code=1005
     admin.pwd_change_required=1 且访问非改密接口 → HTTP 403 + code=1006
4. 比对 JWT.tokenVersion == DB.token_version   不符 → HTTP 401
5. 通过 → 注入身份：C 端身份 = 载荷 uid，B 端 = 载荷 aid（忽略请求参数）
```

- **为什么状态校验优先于版本校验**：确保封禁/停用/强改密返回专属错误码（1003/1005/1006）而非笼统 401，前端才能按 PRD 3.2 判定优先级做正确跳转（API 2.5）。
- **为什么管理员停用不递增版本**：状态校验（步骤 3）已拦截，无需再动版本；避免与版本校验抢先后导致错码（PRD 3.8）。

**触发递增 token_version 的场景**（每次 `token_version = token_version + 1`，使此前所有令牌含未过期 accessToken 立即失效）：

| 场景 | 端 | 行为 | 对齐 |
| ---- | ---- | ---- | ---- |
| 退出登录 `POST /users/logout` | C | 递增本人版本，全端下线 | PRD 3.8 |
| 修改密码（C/B change-password） | C/B | 校验旧密码→改密→递增版本→全端下线 | PRD 3.8 |
| refresh 续期 | C | 校验旧 refresh 载荷版本==DB版本→递增至 N+1→签发新双 token（载荷版本均 N+1） | API 2.5 |
| 旧 refreshToken 重用 | C | 版本不匹配→直接 401（不额外递增，避免误伤重试） | BR-010/023 |
| 管理员首登改密成功 | B | 置 `pwd_change_required=0` 且递增版本→需重新登录 | PRD 3.8 |

- 为什么 refresh 后要求客户端"原子替换、禁止并发刷新"：续期递增版本会使旧 accessToken 立即失效，两个并发 refresh 中先完成者使后者载荷版本落后而失败；客户端须以单飞（single-flight）方式刷新并一次性替换两个 token。

### 7.2 统一登录态语义：登录 vs 持旧 token 的返回码区分

| 场景 | HTTP | code | 说明 | 对齐 |
| ---- | ---- | ---- | ---- | ---- |
| C 端登录，账号被封禁 | 200 | 1003 | 登录接口是公开接口，用业务码表达封禁，**不签发 token** | PRD 3.3 / C02 |
| C 端登录，用户名/密码错 | 200 | 1002 | 同上 | PRD C02 |
| 封禁用户持旧 token 调需登录接口 | 403 | 1003 | 已登录态，用 HTTP 403 + 业务码，前端清 token | PRD 2 章 |
| B 端登录，管理员停用 | 200 | 1005 | 登录接口用业务码表达停用（**待上游确认语义**，见下） | 本文设计 |
| 停用管理员持旧 token 调 B 端接口 | 403 | 1005 | 已登录态 | PRD 3.3 |
| 首登管理员（pwd_change_required=1）登录成功 | 200 | 1 | 签发 token，响应带 `pwd_change_required=1`；访问非改密接口才 403+1006 | PRD 3.8 |

**"公开登录接口挂 1005/1003"的语义消除**：登录是公开接口，账号状态（封禁/停用/需改密）属于**可预见的业务结果**，应以 HTTP 200 + 业务码表达（与 PRD 对 C 端封禁的既定处理一致）；HTTP 403 专用于**已持有 token 的访问**被状态拦截。**需上游确认**：B 端登录遇停用管理员时，上游未明确是"200+1005 拒绝登录"还是"先允许登录再由中间件 403+1005 拦截"；本文建议前者（登录即拒绝，语义清晰），已登记第 10 章 C-07。

### 7.3 跨端隔离与身份来源

- **跨端**：后端校验 `aud` 与接口所属端一致，普通用户 token 调 B 端接口、管理员 token 调 C 端需登录接口，均返回 `403 + code=0`（PRD 2 章 / BR-033）。唯一例外 `POST /files/upload` 同时接受 `aud=c` 与 `aud=b`。
- **身份来源**：所有 `/my` 结尾、`/users/profile` 接口及发帖/评论/点赞/反馈等写操作的身份，一律取 JWT 载荷 `uid`/`aid`，**忽略并覆盖**请求中的 `userId`/`authorId`（不一致以 token 为准、不报错，避免身份探测）。公开帖子列表的 `authorId` 过滤为例外（PRD 2 章）。
- 为什么这样定：若从请求参数取身份，`GET /feedbacks/my?userId=他人` 可越权读取他人手机号与回复内容；强制 token 派生从根上封死。

### 7.4 单活跃会话 vs 多端并存（架构结论 + 待确认）

**上游现状**：PRD 3.8 / API 2.5 明确"本系统按**单活跃会话**设计"——改密/登出/refresh 均递增 `token_version` 使全部设备下线，C/B 端一致。

**本文架构结论（建议，待上游拍板，第 10 章 C-08）**：

| 端 | 建议策略 | 理由 |
| ---- | ---- | ---- |
| C 端（学生） | **放开多端并存**（手机 + PC 同时在线） | 学生典型场景是多设备；单活跃会话导致"手机登录后 PC 被踢"，体验差；refresh 全端轮换会造成其他设备无故掉线 |
| B 端（管理员） | **保持单会话** | 后台操作敏感，单会话便于审计与即时吊销（停用/改密即全端失效） |

**若采纳 C 端多端**：需改造 `tokenVersion`——不再用单一全局版本号，改为"每会话令牌指纹 + 会话表"或在 JWT 载荷加 `sessionId` 并维护会话白名单；refresh 仅轮换当前会话、不影响其他设备。此项改动较大，涉及 DDL 新增会话表与鉴权中间件重写，**本文不擅自实施**，维持上游单活跃会话作为默认实现，仅在此给出演进建议与影响面（第 10 章 C-08）。

- **refresh 全端轮换的影响面（当前默认实现）**：C 端任一设备续期会使该用户全部设备 token 失效，客户端必须原子替换；多标签页场景需以 `localStorage` 事件或单飞锁协调，否则并发请求会拿到旧 token 触发 401。

## 八、非功能与基础设施

### 8.1 定时任务调度

| 项 | 设计 | 为什么这样定 |
| ---- | ---- | ------------ |
| 调度器选型 | 单体部署用 **Spring `@Scheduled` + ShedLock**（DB 分布式锁）；多实例/规模化用 **XXL-JOB** 或 MQ 延时消息 + 定时兜底 | ShedLock/XXL-JOB 保证多实例下同一任务只跑一次，避免重复结单；延时消息可做时段末精准触发 |
| 任务清单 | ① 每时段末结单（**12/17/22 三个结束点之后**，与 3.2 一致）；② 每日 03:00 兜底结单；③ 每日清理过期 view_record（可选）；④ 审计归档任务（8.6） | 主+兜底双保险（3.2） |
| 为什么这样改（D-1） | 删去原文「及 08 之后的时段末」——08:00 是上午段开始时刻，不存在"08 结束时段"，多排会空跑 | 与时段字典结束点 12:00/17:00/22:00 对齐 |
| 幂等 | 所有结单走 CAS（`WHERE reserve_status=0`），`affectedRows=0` 跳过、不重复记日志；配合 `FOR UPDATE SKIP LOCKED` 多实例不重复取数 | 任务重跑/重启不产生重复结果 |
| 失败重试 | 单批次失败记录日志并告警，下一轮兜底任务自动覆盖（因状态仍为 0）；连续 3 轮失败触发 P1 告警 | 依赖状态未变这一自然幂等，比事务内重试更简单可靠 |
| 时钟/时区 | JVM 与 DB 统一 `Asia/Shanghai`；所有时间比较用 DB `NOW()`/`CURDATE()`（会话 `time_zone='+08:00'`），不在应用用系统默认时区 | 结单与取消截止强依赖东八区口径（1.2） |
| 监控告警指标 | ① 超卖冲突率 = 1062 次数 / 预约尝试次数；② 结单积压 = 扫描到的超时未结单条数；③ 兜底结单量（正常应≈0，突增说明主任务漏跑）；④ 任务执行耗时与失败次数 | 超卖冲突率突增说明并发热点或攻击；兜底结单量突增说明主任务异常 |

### 8.2 文件存储

| 项 | 设计 | 为什么这样定 |
| ---- | ---- | ------------ |
| 存储后端 | 本地磁盘 `/uploads/{yyyy}/{MM}/{uuid}.{ext}` 起，规模上升后切对象存储（OSS/COS），对上层返回 URL 不变 | PRD 3.8 指定本地落盘路径；抽象存储接口便于平滑迁移 |
| 类型校验 | 扩展名 + magic number 二次校验，仅 jpg/png；单文件 ≤5MB；单帖配图 ≤9 张 | PRD 3.8 / BR-019 |
| 缩略图 | **同步**生成，上传接口返回时 `thumbnail_url` 必须已可访问 | PRD 3.8 明确同步；避免前端拿到尚未生成的 URL |
| 鉴权访问 | 公开资源（封面/配图/轮播图）URL 公开；隐私上传走带签名私有访问 | PRD 3.8 |
| 删除清理 | 删除帖子/资讯/公告/轮播图或替换封面时，将旧 URL 放入**异步清理队列**，由消费者延迟删除物理文件；删除前校验无其他记录引用该 URL | 防存储孤儿；异步避免阻塞删除请求；引用校验防误删共享文件（第 10 章 C-10 记录上游未定义清理策略） |

- 为什么需要引用校验：同一 URL 可能被多张表引用（如封面替换后旧 URL 或仍被历史记录引用），直接删会造成图片失效；清理消费者应先 `SELECT` 各 URL 列确认无引用再删。

### 8.3 viewCount 去重方案（IP+UA 失真的修正建议）

**问题**：高校 NAT 共享出口 IP 下，`IP+UA 摘要` 会把大量不同学生合并为同一访客，viewCount 严重偏低（3.5）。

**建议的去重键设计（优先级从高到低，第 10 章 C-09 待上游确认）**：

```
visitorId =
  if 登录(uid存在):       "u_" + uid                         -- 最准确
  else if cookie指纹存在: "c_" + cookieFingerprint           -- 未登录主力：首次访问服务端下发长期 cookie（如 __vid=uuid），后续携带
  else:                   "i_" + md5(IP + UA + salt)          -- 兜底：无 cookie 的爬虫/隐私模式
```

- 为什么用 `u_`/`c_`/`i_` 前缀：隔离三类标识空间，避免"用户 uid=5"与"cookie 含 5"碰撞。
- 为什么 cookie 指纹优于 IP+UA： cookie 由服务端下发、每设备独立，不受 NAT 出口 IP 影响；配合 1 年有效期可稳定标识回访访客。
- 为什么保留 IP+UA 兜底：禁用 cookie 的客户端（隐私模式/爬虫）仍需去重；但已知其失真，仅作兜底。
- **上游现状**：PRD BR-020 / API 2.8 规定 `visitorId = 登录 uid / 未登录 IP+UA 摘要`，本文建议增加 cookie 指纹层；该改动涉及前端配合下发 cookie 与上游 BR-020 更新，登记第 10 章 C-09，确认前维持上游口径。

### 8.4 审计日志增长量级与归档

| 项 | 评估/策略 | 为什么这样定 |
| ---- | ---- | ------------ |
| 触发操作 | 登录、改密、强制取消、封禁/解封、管理员变动、自习室/座位/分类增删改、发布、删除内容、处理反馈（action 枚举见 4.4） | 覆盖全部敏感操作（BR-016） |
| 增长量级 | 估算：管理员日常操作量级约数十~数百条/日；登录按管理员数计，量级小。按 100 条/日 ≈ 3.6 万条/年，单表压力极低 | 数据量小，无需分库分表 |
| 在线保留 | 在线表保留最近 **12 个月** | 满足常见运营追溯周期 |
| 归档/清理 | 每月任务将 `create_time < 今日-12月` 的记录导出归档表 `audit_log_archive`（同结构）或冷存储，再从在线表删除；归档表不对外提供查询（后台仅查在线表） | 控制在线表体积；归档保留可追溯性 |
| 审计不可篡改 | 审计表仅 INSERT，无 UPDATE/DELETE 接口；归档任务除外 | 保证留痕可信 |

- 为什么 `admin_name` 冗余快照：管理员改名后历史审计仍显示当时姓名（2.6 DDL）。

### 8.5 数据一致性维护任务

| 冗余字段 | 一致性要求 | 维护点 |
| ---- | ---- | ---- |
| `room.total_seats` | = `COUNT(seat WHERE room_id=? AND is_deleted=0)` | 生成座位、CSV 导入、编辑座位（不改变条数）、软删座位时**同事务先锁 room 行再重算**（见下方伪 SQL） |
| `post.comment_count` | = `COUNT(comment WHERE post_id=?)` | 发评论 +1、管理员删评论 −1，同事务（3.4/PRD BR-031）；帖子删除随帖移除无需减 |
| `post.like_count` | = `COUNT(post_like WHERE post_id=?)` | 点赞目标态幂等同事务 ±1（3.4） |
| `post.view_count` / `news.view_count` | 累计有效访问 | `INSERT IGNORE view_record` 成功才 +1（3.5） |

**`room.total_seats` 重算必须带行锁（D-2）**——生成座位、CSV 导入、软删座位等所有改变座位条数的写路径，统一按下面序列在同一事务内执行：

```
START TRANSACTION;
SELECT id FROM room WHERE id=? FOR UPDATE;              -- 先锁 room 行，串行化同一自习室的座位变更
-- 1) 写座位（INSERT 生成 / UPDATE is_deleted=1 软删 / CSV 批量导入）
-- 2) 基于已锁定的 room 行重算冗余值
UPDATE room SET total_seats = (
    SELECT COUNT(*) FROM seat WHERE room_id=? AND is_deleted=0
) WHERE id=?;
COMMIT;
```

- **为什么必须 `SELECT ... FOR UPDATE`（D-2）**：两个并发写路径（例如"批量生成座位"与"软删座位"）若各自 `COUNT` 后写回 `total_seats`，会互相覆盖对方的结果，导致冗余值与真实未删座位数不一致；先对 room 行加排他锁把同一自习室的座位变更串行化，重算结果才可靠。该行锁同样使 3.6 的软删校验（4002/4004）与座位变更互斥。
- 为什么用冗余计数而非实时 COUNT：热门排序（`hot=like_count+comment_count`）与列表展示高频读取，实时 COUNT 在大数据量下慢；冗余计数以写入时维护换取读取性能，代价是必须严格同事务维护（上表）。

### 8.6 部署一致性校验（上线前自检）

- DDL 版本号随本文升版；用 Flyway/Liquibase 管理迁移脚本，禁止手工改库。
- 上线前用 `SHOW CREATE TABLE reservation` 确认 `active_key`/`user_active_key` 为 `STORED` 且唯一索引存在。
- 用 EXPLAIN 验证座位图（`idx_room_date`）、我的预约（`idx_user_date`）、结单扫描（`idx_status_settle`）、热门排序（`idx_hot`）命中索引。

## 九、字段与接口契约对照

> 说明本文 DDL 字段与上游 API Reference V1.0 第三章数据模型（VO）的映射；`〔派生〕` 表示由 JOIN/字典/计算得出、不落库。所有状态枚举、错误码与上游逐字一致。

| 实体（DDL 表） | API VO | 落库字段（snake_case → camelCase） | 派生/不落库字段 |
| ---- | ---- | ---- | ---- |
| user | UserVO | id, username, name, phone, avatar, account_status→accountStatus, create_time→createTime | password（不返回）、token_version（不返回） |
| admin | AdminVO | id, username, name, admin_status→adminStatus, pwd_change_required→pwdChangeRequired, create_time→createTime | password、token_version 不返回 |
| time_slot_dictionary | TimeSlotVO | code, name, start_time→startTime, end_time→endTime | — |
| room_category / post_category | CategoryVO | id, name, create_time→createTime | — |
| room | RoomVO | id, name, category_id→categoryId, location, cover_image→coverImage, open_time→openTime, close_time→closeTime, description, total_seats→totalSeats, room_status→roomStatus, create_time→createTime | category_name〔派生 JOIN〕、is_new〔派生 createTime≤7天〕；is_deleted 不返回 |
| seat | SeatVO | id, room_id→roomId, seat_no→seatNo, row, col, landmark | seat_visual_status〔派生，available/reserved；selected 纯前端态不落库不返回〕 |
| reservation | ReservationVO | id, user_id→userId, room_id→roomId, seat_id→seatId, reserve_date→reserveDate, time_slot→timeSlot, reserve_status→reserveStatus, settle_time→settleTime, create_time→createTime | username/room_name/seat_no/slot_name/reserve_status_name/time_slot_text〔派生 JOIN/字典〕；active_key/user_active_key 内部字段不返回 |
| post | PostVO | id, title, content, category_id→categoryId, author_id→authorId, images(JSON), view_count→viewCount, like_count→likeCount, comment_count→commentCount, create_time→createTime | liked〔派生，未登录固定 false〕 |
| comment | CommentVO | id, post_id→postId, content, author_id→authorId, create_time→createTime | — |
| news | NewsVO | id, title, content, cover_image→coverImage, publish_status→publishStatus, publish_time→publishTime, view_count→viewCount, create_time→createTime | — |
| announcement | AnnouncementVO | id, title, content, publish_status→publishStatus, publish_time→publishTime, create_time→createTime | — |
| banner | BannerVO | id, image_url→imageUrl, link_url→linkUrl, sort, create_time→createTime | — |
| feedback | FeedbackVO | id, user_id→userId, content, type, contact, handle_status→handleStatus, reply, create_time→createTime | — |
| audit_log | AuditLogVO | id, admin_id→adminId, admin_name→adminName, action, target(JSON→字符串), ip, create_time→createTime | action_name〔派生中文，API 附录 C〕 |

**状态枚举对照（逐字对齐 API 附录 B / PRD 3.9）**：

| 实体 | 字段 | 取值 |
| ---- | ---- | ---- |
| user | account_status | 1 正常 / 0 封禁 |
| admin | admin_status | 1 启用 / 0 停用 |
| room | room_status | 1 开放 / 0 关闭 |
| reservation | reserve_status | 0 待使用 / 1 已完成 / 2 已取消 / 3 已释放 |
| feedback | handle_status | 0 未处理 / 1 已处理 |
| news / announcement | publish_status | 0 草稿 / 1 已发布 |
| time_slot | code | 1 上午 / 2 下午 / 3 晚间 |
| seat（派生不落库） | seat_visual_status | available / reserved（selected 纯前端态） |

**错误码**：本文不新增、不改写任何业务码；全部沿用 PRD 3.3 / API 2.4（1xxx 账户 / 2xxx 预约 / 3xxx 帖子 / 4xxx 内容资源；参数校验用 HTTP 400 + `code=0`）。

## 十、待上游确认清单

> 以下为详细设计需要产品/接口文档拍板才能定死的点。本文**不擅自改上游语义**，均按上游现状实现并在此登记，待确认后升版。
>
> **V1.1 外键改造的上游影响说明**：本次「物理外键 → 逻辑外键」为纯内部实现层调整，不改变任何对外接口契约、错误码、状态枚举与看板口径；删帖级联（3.7）、删除前校验（3.8）、`idx_seat`（2.3）、结单点修正（3.2/8.1）、`total_seats` 行锁（8.5）均属实现层机制，其中删帖清理 `view_record` 本就是 PRD BR-031 既有口径，并非新增上游语义。**故本次改造未新增待上游确认项，C-01~C-12 清单保持不变。**

| 编号 | 事项 | 上游现状 | 本文设计/建议 | 影响面 | 需谁拍板 |
| ---- | ---- | ---- | ---- | ---- | ---- |
| C-01 | 预约冲突定码方式 | PRD 3.7 / API 2.8：按索引名映射（uk_user_active→2004、uk_active→2001） | 改为 1062 后回查两维度定码，索引名仅辅助日志（3.1） | 影响 2001/2004 判定实现；需同步 PRD/API 文案 | 产品 + 后端负责人 |
| C-02 | serverTime 下发 | PRD/API 未定义 server_time 响应字段 | 建议统一响应外层或公共头下发 server_time（6.1） | 需 API 增字段契约；前端据此改造时间判定 | 产品 + 前端负责人 |
| C-03 | 房间详情下发可用时段列表 | API RoomVO 无 available_time_slots 字段 | 建议房间详情下发该室当日可用时段（6.2） | 需 API 增字段；避免前端复刻判定 | 产品 + 前端负责人 |
| C-04 | "已驳回"状态 | 上游无任何实体的驳回/reject 态 | 本文不臆造；可见性矩阵标注"上游无此态" | 若需审核驳回，须新增状态枚举/错误码/接口字段 | 产品 |
| C-05 | 兜底结单的 settle_time 归属 | PRD 5.1：settle_time=真实结单时刻 NOW() | 维持 NOW()；次日兜底会使 settle_time 落次日（3.2） | 若要求"结单日=预约日"需改口径与趋势 SQL | 产品 |
| C-06 | 固定三段时段粒度局限 | PRD 1.3：固定三段、后台不可编辑 | 维持固定三段，区间不整除时该时段不可选（6.2） | 若需自定义时段，超出 v1 范围 | 产品 |
| C-07 | B 端登录遇停用管理员的返回 | PRD 未明确登录时停用态的码 | 建议登录即返回 200+1005 拒绝签发 token（7.2） | 影响登录接口语义与前端处理 | 产品 + 前端负责人 |
| C-08 | 单活跃会话 vs 多端并存 | PRD 3.8：C/B 端均单活跃会话 | 建议 C 端放开多端、B 端保持单会话（7.4） | 改动大（会话表/鉴权中间件）；确认前维持上游现状 | 产品 + 架构 |
| C-09 | viewCount 去重键 | PRD BR-020：uid / IP+UA 摘要 | 建议增加 cookie 指纹层（8.3） | 需前端配合下发 cookie + 更新 BR-020 | 产品 + 前端负责人 |
| C-10 | 文件物理清理策略 | PRD 3.8 仅定义上传，未定义删除清理 | 建议异步清理队列 + 引用校验（8.2） | 影响存储成本与删除体验 | 后端负责人 |
| C-11 | banner.create_time 字段 | PRD 数据字典 banner 无 create_time；API 2.6 要求"其余列表默认 createTime 排序" | DDL 补 create_time（2.5） | 补齐排序字段支撑，不改变对外行为；确认后回写 PRD 数据字典 | 后端负责人 |
| C-12 | 囤位上限（单用户可预约总数） | PRD 仅约束"同日同时段 1 座"，未限制多日累计预约数 | 本文不设上限，维持上游 | 若需防恶意囤位，须新增每日/累计上限规则与错误码 | 产品 |

## 十一、自检结果

> 按交付约束逐项自检，结果如下。

### 11.1 DDL 可执行性

| 检查项 | 结果 |
| ---- | ---- |
| 建表数量 | 17 张，覆盖 PRD 第八章全部核心实体（user/admin/时段字典/两类分类/room/seat/reservation/post/post_like/comment/view_record/feedback/news/announcement/banner/audit_log） |
| 生成列 | `active_key`、`user_active_key` 均写全 `GENERATED ALWAYS AS (...) STORED`，表达式仅引用同表列，语法合法 |
| 唯一索引 | `uk_active(active_key)`、`uk_user_active(user_active_key)` 建在 STORED 生成列上；其余唯一索引（uk_username×2、uk_code、uk_name×2、uk_room_seatno、uk_post_user、uk_view）齐全 |
| 外键策略 | **全部 17 张表均无 `FOREIGN KEY` 约束**（原 10 条已全部删除）；原外键列改为普通列 + DDL 列注释标明「逻辑外键 → 目标表.列」与原删除策略；`view_record` 因多态本就无 FK（保持不变） |
| 字段支撑 | API 所有列表默认排序字段在实体中存在（banner 补 create_time，见 C-11）；所有派生字段已标注来源 |
| 时段字典初始化 | 3 条 INSERT 与 PRD 1.3 一致（08–12/13–17/18–22） |
| **真实执行验证** | 已在 **MySQL 8.0.21 实例**上实测：改造后全部 DDL 零错误执行；`information_schema.table_constraints` 确认 **无 FOREIGN KEY**；`information_schema.columns.extra` 确认两生成列为 `STORED GENERATED`；`information_schema.statistics` 确认 `uk_active`/`uk_user_active` 为唯一索引（`non_unique=0`）且 `reservation.idx_seat` 存在；并发防超卖、NULL 不互斥、生成列禁赋值（ERROR 3105）、结单 CAS、删帖显式删除、看板 SQL、TIMESTAMP 时段表达式均验证通过 |

### 11.2 防超卖 / CAS / 软删三处并发漏洞自检

| 处 | 潜在漏洞 | 本设计防护 | 结论 |
| ---- | ---- | ---- | ---- |
| 防超卖 | 先查后写 TOCTOU；两索引同时冲突误判；1062 文本解析脆弱 | 直接 INSERT + DB 唯一索引兜底；1062 后回查两维度定码（用户维度优先）；禁止先查后写；兜底分支处理回查空 | 无漏洞（C-01 待上游确认定码口径） |
| 取消/结单 CAS | 越权取消他人预约；并发重复取消；结单与取消撞车；生成列被显式赋值报错 | 用户取消 CAS 带 userId；管理员/定时不带；状态条件 `reserve_status=0` + affectedRows 判幂等；生成列禁出现在 SET，随状态自动变 NULL；结单先筛集合再 CAS + SKIP LOCKED；封禁级联同事务批量 CAS | 无漏洞 |
| 软删除 | 检查后删除前落入新预约；历史预约 JOIN 后座位号变 NULL；软删自习室残留有效座位 | 目标行 `SELECT...FOR UPDATE` 行锁后检查 reserve_status=0；展示型 JOIN 不过滤 is_deleted；软删自习室同事务级联软删座位；可选资源查询才过滤 | 无漏洞 |

### 11.3 与上游一致性

| 维度 | 结果 |
| ---- | ---- |
| 错误码 | 未新增/改写业务码；2001/2002/2003/2004/2005/2006/2007、1001–1008、3001、4001–4007 与 PRD 3.3 / API 2.4 逐字一致 |
| 状态枚举 | account_status/admin_status/room_status/reserve_status/handle_status/publish_status/code 与 PRD 3.9 / API 附录 B 一致 |
| 看板口径 | 卡片存量快照、cancelRate 分母 0 返回 0、type=used 按 settle_time 分组、分类分布同口径，SQL 与 PRD 5.1 / API B48–B51 一致 |
| 鉴权 | JWT 载荷、鉴权顺序（状态优先于版本）、tokenVersion 机制、跨端隔离、身份来源与 PRD 3.8 / API 2.5 一致 |
| 计数 | view/like/comment 计数原子更新与条件与 PRD 3.7 / API 2.8 一致 |
| 差异登记 | 12 处需上游确认项已全部登记第 10 章，本文未擅自改变上游对外语义 |

### 11.4 外键改造专项自检（交付约束逐项）

| 检查项 | 结果 | 依据 |
| ---- | ---- | ---- |
| 改造后 DDL 无任何 FOREIGN KEY | 通过 | `information_schema.table_constraints` 查询 `constraint_type='FOREIGN KEY'` 返回 0 行；10 条原约束（`fk_room_category`/`fk_seat_room`/`fk_res_user`/`fk_res_room`/`fk_res_seat`/`fk_post_category`/`fk_like_post`/`fk_comment_post`/`fk_feedback_user`/`fk_audit_admin`）全部移除 |
| 改造后 DDL 无语法错误 | 通过 | 17 张表在 MySQL 8.0.21 全部零错误建成；生成列、唯一索引、普通索引、JSON、TIME、STORED 均正常 |
| 10 条外键对应查询有显式索引兜底 | 通过 | `reservation.seat_id` 新增 `idx_seat`（本次补）；其余 9 列分别由 `idx_category`、`idx_room`、`idx_user_date`、`idx_room_date`、`idx_category`、`uk_post_user`(前导)、`idx_post`、`idx_user`、`idx_admin` 覆盖（清单 B） |
| 两处 CASCADE 有删帖事务伪代码覆盖 | 通过 | 3.7 完整伪 SQL：`post_like` → `comment` → `view_record` → `post` 同事务按序删；`view_record` 按 `(target_type='post', target_id)` 显式清理，消除原本不随 CASCADE 清理造成的孤儿；并说明计数随帖消失、无需单独 -1 |
| RESTRICT 校验转移到应用层并写明 | 通过 | 3.8 列出四类删除的应用层存在性校验、错误码（4003/4006/4002/4004）、"DB 无兜底"及残留竞态窗口；1.4、2.x 各表说明同步标注 |
| 防超卖 / CAS / 软删 / 看板口径未被误改 | 通过 | 双 STORED 生成列唯一索引、CAS（用户取消带 userId）、`FOR UPDATE` 软删检查、`cancelRate` 分母 0 返回 0、`type=used` 按 settle_time 分组均与改造前逐字一致（11.2、11.3） |
| 全文无 emoji、每条改动附「为什么这样改」 | 通过 | 变更清单 A/B/C/D 每条均列；各 DDL 说明、1.4、1.5、2.7、3.7、3.8、8.1、8.5 均附原因说明 |

### 11.5 结论

本文 DDL 可直接执行、三处并发关键路径无漏洞、与上游 PRD V2.6 / API V1.0 口径一致；V1.1 完成「物理外键 → 逻辑外键」改造，DB 不再有任何 `FOREIGN KEY`，关联完整性由应用层显式维护，且未改变任何对外契约。**在「第 10 章」12 项待确认点拍板前，实现按"上游现状"执行**；确认后可升版同步更新本文、PRD 与 API 三处。

> **文档结束**。本文为 PRD V2.6 与 API V1.0 的下游实现层，不替代二者；上游变更时本文须同步升版。













