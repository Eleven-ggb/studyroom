# 自习室预约选座系统 ARCH.md —— 技术选型与分层

> 本文档为《架构与技术设计（ARCH.md）》的第一章「技术选型与分层」，是 PRD V2.6、API Reference V1.0、DESIGN.md（逻辑外键版）的下游系统级文档。本章只界定"系统用什么搭、代码怎么分层"（本版按最新要求：后端分页统一采用 PageHelper，前端不使用 TypeScript），部署拓扑、定时任务调度、鉴权令牌落地、存储与监控等非功能主题留待后续章节展开。选型结论凡涉及上游已冻结约束（STORED 生成列、逻辑外键、防超卖唯一键、CAS 结单）者，以"能否兑现这些约束"为第一判据。

## 1. 选型总则

1. **约束驱动优先于流行度**：本系统存在若干硬约束（MySQL 生成列唯一索引防超卖、逻辑外键、时段末 CAS 结单、tokenVersion 吊销），任何候选技术必须首先满足这些约束，其次才比较生态与团队熟悉度。
2. **单体优先、模块化预留**：面向单校区/单机构规模，MVP 采用单体应用（Single Deployable Unit），但代码内部严格按分层与模块边界组织，为后续按"预约域/内容域/管理域"拆分预留切口，不在架构层做过早的微服务化。
3. **前后端彻底分离**：后端只产出 JSON 契约（与 API Reference V1.0 逐字对齐），前端独立构建为静态资源，二者通过 Nginx 反向代理在同一域名下整合，规避跨域并支持独立发布。
4. **可演进、低运维负担**：优先选择单一进程内可解决、无需引入重型中间件的方案；Redis、消息队列等作为可选增强而非启动必需，降低上线与运维门槛。
5. **一致性与正确性高于性能优化**：在并发正确性（防超卖、CAS、软删可见性）未被工程化保障之前，不引入任何以性能为名削弱一致性的手段（如缓存下单结果、异步化下单核心校验）。

## 2. 后端技术选型

### 2.1 核心框架：Spring Boot

| 项 | 选型 | 选型理由 |
|----|------|----------|
| 语言/运行时 | Java 17（LTS） | Spring Boot 3.x 最低要求 Java 17；LTS 版本长期支持、虚拟线程等新特性可用，适合长期运行的校内系统。 |
| 应用框架 | Spring Boot 3.2.x | 自动装配、内嵌 Tomcat、Actuator 健康检查开箱即用；3.x 对 Jakarta 命名空间、可观测性的支持优于 2.x，避免上线即过时。 |
| Web 层 | spring-boot-starter-web | 提供 REST 控制器、Jackson 序列化、参数绑定与校验入口，承载 API Reference 全部 HTTP 契约。 |
| 参数校验 | Jakarta Bean Validation（Hibernate Validator） | 接口入参的必填/范围/格式在进入 Service 前拦截，错误映射到统一错误码，减少手写校验分支。 |
| 安全 | Spring Security 6 + 自研 JWT 过滤器链 | 提供过滤器链骨架；鉴权细节（tokenVersion 吊销、状态校验优先于版本校验、C/B 端分离鉴权）以自定义 `OncePerRequestFilter` 实现，与上游鉴权语义对齐。 |
| API 文档 | springdoc-openapi（Swagger） | 由代码注解生成 OpenAPI，与已冻结的 API Reference V1.0 交叉校验，防止契约漂移。 |
| 配置/环境 | Spring Profiles（dev/test/prod）+ 外部化配置 | 数据库连接、时区（强制 `Asia/Shanghai`）、文件存储路径、JWT 密钥按环境隔离，密钥走环境变量不入库不入仓。 |

> 说明：不选用 Spring Cloud / 服务注册发现 / 配置中心，规模不匹配、运维成本过高；后续如需水平扩展，单体 + 无状态 + 共享数据库即可多实例部署（详见后续部署章节）。

### 2.2 持久层

| 项 | 选型 | 选型理由 |
|----|------|----------|
| ORM/数据访问 | MyBatis + MyBatis-Spring-Boot-Starter | 本系统核心正确性依赖精确 SQL（双 STORED 生成列唯一键 INSERT、捕获 1062 后存在性回查定码、CAS 的 `UPDATE ... WHERE status=? AND ...`、看板统计 SQL），MyBatis 暴露原生 SQL 控制权，比 JPA/Hibernate 的隐式行为更可控、更可审计；逻辑外键下"应用层按序显式删除子表"也需显式 SQL。 |
| 连接池 | HikariCP（Spring Boot 默认） | 高性能、默认集成，配合合理 `maximumPoolSize`（结合结单定时任务并发评估）即可。 |
| 数据库 | MySQL 8.0.x（最低 5.7，推荐 8.0） | 见第 5 节——防超卖的 STORED 生成列唯一索引、`TIMESTAMP(date,time)` 组合、窗口函数（看板趋势）均依赖 8.0 更稳妥，版本为硬门槛。 |
| 分页 | PageHelper（pagehelper-spring-boot-starter 2.x） | 列表 / 看板明细 / 社区帖子·评论·资讯·公告流等分页查询统一交给 PageHelper 做物理分页，免去手写 LIMIT/OFFSET 与独立 count 查询，分页参数由 Controller 统一收口（pageNum/pageSize）。选 2.x 是为兼容 Spring Boot 3 / MyBatis 3.x 的 Jakarta 命名空间。边界：PageHelper 仅服务普通列表查询，防超卖 INSERT、1062 回查、CAS 结单/取消、看板统计 SQL 等正确性路径一律不经分页插件，仍走显式 Mapper SQL，避免插件拦截改写影响并发语义。 |
| 迁移工具 | Flyway（或 Liquibase） | DDL 版本化管理，保证多环境与上线脚本一致；DDL 以 DESIGN.md 为准导入。 |
| 事务 | Spring `@Transactional` | 下单、结单、取消、软删级联、total_seats 重算等以 Service 方法为事务边界，传播行为默认 REQUIRED，逻辑外键的"同事务显式删子表"依赖此保证原子性。 |

> 取舍说明：JPA 在软删 JOIN 可见性矩阵、生成列映射、CAS 精确控制上会产生难以排查的隐式行为，故选 MyBatis。代价是样板 SQL 增多，用 MyBatis 的 mapper 与代码生成缓解；普通列表分页由 PageHelper 接管，进一步减少手写分页 SQL。

### 2.3 关键能力选型

| 能力 | 选型 | 选型理由 |
|------|------|----------|
| 定时任务（结单/兜底/审计归档/文件清理） | 单机用 Spring `@Scheduled`；多实例或需可靠重试时引入 Quartz 或轻量分布式锁（`SELECT ... FOR UPDATE` / ShedLock） | 结单 CAS 本身幂等（affectedRows 判定），但多实例下需避免同一时段重复触发；ShedLock 以数据库表加锁、零额外中间件，契合"低运维负担"总则。 |
| 令牌 | 自研 JWT（Access + Refresh 双令牌）+ 库内 tokenVersion | tokenVersion 吊销依赖用户表字段比对，纯 JWT 无状态不足以支撑"改密/封禁即全端失效"，故 Access 校验时比对 DB 版本。 |
| JSON/序列化 | Jackson（Boot 默认） | 统一日期序列化（约定 `serverTime` 下发口径时一并定义格式与时区）。 |
| 工具库 | Lombok、MapStruct | 减少 DTO/VO/Entity 样板转换代码，VO 裁剪（C 端不返回 publishStatus）在 MapStruct 层显式控制。 |
| 文件上传与缩略图 | 本地磁盘或对象存储（OSS/MinIO）+ Thumbnailator | 上传做 magic number 校验、生成缩略图；删除记录时异步清理物理文件防孤儿（详见存储章节）。 |
| 日志 | SLF4J + Logback（Boot 默认）+ 结构化输出 | 审计日志独立落 audit_log 表，运行日志走 Logback，便于后续接入监控。 |

## 3. 前端技术选型

| 项 | 选型 | 理由 |
|----|------|------|
| 框架 | Vue 3（Composition API） | 用户指定；组合式 API 便于时段可用性、选座交互等逻辑复用。 |
| 构建工具 | Vite | 与 Vue 3 官方推荐组合，开发热更新快、构建产物可直接由 Nginx 托管。 |
| UI 组件库 | Element Plus | 用户指定；提供 C 端表单/列表、B 端后台（表格、树、弹窗、日期选择）所需组件，B 端管理台可快速搭建。 |
| 路由 | Vue Router 4 | C 端 / B 端路由分离，配合路由守卫做登录态与角色（C 用户 / B 管理员）分流。 |
| 状态管理 | Pinia | 管理登录态、serverTime 基准、时段字典、选座页座位图等跨组件状态；轻量、JavaScript 友好。 |
| HTTP | Axios（封装拦截器） | 统一注入 token、统一错误码处理（与 API Reference 拦截器判定顺序对齐：状态校验优先、403+1003 封禁跳登录等），统一解包 `code/data/msg`。 |
| 日期/时间 | dayjs（+ 以 serverTime 为准） | 前端判断"已开始/已结束/取消截止"必须以后端下发的 serverTime 为基准，禁止信任客户端本机时钟。 |
| 图表（B 端看板） | ECharts | 看板趋势图（创建量 vs 使用量）、指标卡渲染，与统计口径 SQL 输出对齐。 |
| 语言 | JavaScript（ES2022 / ESM，不使用 TypeScript） | 按用户要求前端不引入 TypeScript，统一用原生 JavaScript（ESM）开发，降低构建与类型体操成本；接口契约一致性改由 JSDoc 类型注释 + ESLint 校验来保证，VO/DTO 结构以注释形式固化，兼顾轻量与可维护。 |

> 说明：C 端与 B 端可共用一套工程（按路由/角色分离视图）或拆分两个构建入口；MVP 建议单工程双入口（`/c` 与 `/admin`），共享 Axios/Pinia/工具层，避免重复实现鉴权与请求封装。

## 4. 系统分层架构

### 4.1 后端分层

采用经典四层 + 横切关注点，模块内再按业务域（预约 / 内容 / 管理 / 用户鉴权）包结构隔离：

| 层 | 职责 | 关键约定 |
|----|------|----------|
| Controller（接口层） | 接收 HTTP 请求、入参校验、调用 Service、组装统一响应 `code/data/msg`；下发 `serverTime` | 不含业务逻辑；权限注解与错误码映射在此收口。 |
| Service（业务层） | 业务规则（BR-001~016）、事务边界、并发正确性（防超卖 INSERT+回查定码、CAS 结单/取消、软删级联、total_seats 重算行锁） | 事务在此声明；跨表编排在此完成，禁止把 SQL 细节下沉到 Controller。 |
| Mapper/DAO（持久层） | MyBatis 映射，原生 SQL（生成列 INSERT、CAS UPDATE、统计 SQL、逻辑外键显式删除） | 索引命中、锁语句（`FOR UPDATE`）在此保证；与 DESIGN.md SQL 一致。 |
| Domain/Entity/DTO/VO | 实体、传输对象、视图对象 | VO 按 C/B 端裁剪字段；Entity 不直接透出到接口层。 |
| 横切（Common/Cross-cutting） | JWT 过滤器、全局异常→错误码、审计日志切面、统一响应封装、定时任务、文件服务 | 审计、鉴权、异常以切面/过滤器统一实现，避免散落到业务代码。 |

依赖方向单向向下：Controller → Service → Mapper → DB；横切通过 AOP/过滤器注入，不被业务反向依赖。

**依赖注入方式**：Controller / Service 层统一使用字段注入（`@Autowired`），与团队现有规范保持一致；跨切面组件（Security 过滤器、全局异常处理器、JWT 工具）仍保留构造器注入，因为它们存在**必须**通过构造器传入的不可变配置（如 `@Value` 注入的密钥与有效期），且不参与业务单测的 mock 替换。

### 4.1.1 SQL 归属：Wrapper 还是 Mapper

判断标准只有一条：**这条 SQL 里出现了几张表**。

| 场景 | 写法 | 落在哪 |
|------|------|--------|
| 单表条件查询、模糊/范围、排序、分页 | `LambdaQueryWrapper` + `selectPage` | Service（现状即如此） |
| 单表但涉及 SQL 专有能力：`CAS UPDATE`、`FOR UPDATE`、生成列 INSERT、聚合函数 | `@Select` / `@Update` 或 XML | 对应 `XxxMapper` |
| 多表联查（预约 + 自习室名 + 座位号）、统计报表、列表聚合 | XML（字段多、可读性优先）；极简单时才用 `@Select` | 对应 `XxxMapper` |

四条硬约定：

1. **Service 层不出现 JOIN**。一旦需要联表、子查询或 `GROUP BY`，方法签名移到 Mapper，Service 只负责“拿结果 → 组装 VO → 校验业务规则”。
2. **自定义 SQL 必须命名表达意图**，如 `selectAdminPage`、`countBySlot`，禁止 `selectList2` 这类名字；返回 VO 时用 `resultType` 直接映射（下划线转驼峰已由 `map-underscore-to-camel-case` 全局开启）。
3. **分页插件对自定义 SQL 同样生效**：Mapper 方法第一个参数声明为 `IPage<...>`，返回值也用 `IPage`，`LIMIT` 与 `count` 由插件改写，Service 侧不接受手写 `LIMIT`。
4. **动态 ORDER BY 只允许 `${orderBy}` 传常量片段**：SQL 里不能用用户原始 `sort` 拼接。约定是 Query DTO 内先按白名单 `switch` 生成固定片段（如 `"r.create_time DESC, r.id DESC"`），再以参数传入；白名单校验失败直接 400 + `code=0`。单表列表的排序则用 `LambdaQueryWrapper.orderByXxx`，本身无注入面。

示例（B26 预约列表，已实现）：

```java
// ReservationMapper.java —— 筛选条件逐项声明，便于 XML 内 <if> 组合
IPage<ReservationVO> selectAdminPage(IPage<?> page,
                                     @Param("userId") Long userId,
                                     @Param("username") String username,
                                     @Param("roomName") String roomName,
                                     @Param("timeSlot") Integer timeSlot,
                                     @Param("reserveDate") LocalDate reserveDate,
                                     @Param("reserveStatus") Integer reserveStatus,
                                     @Param("orderBy") String orderBy);
```

```xml
<!-- src/main/resources/mapper/ReservationMapper.xml（mapper-locations 已配 classpath*:/mapper/**/*.xml） -->
<select id="selectAdminPage" resultType="com.eleven.studyroom.vo.ReservationVO">
  SELECT r.id, r.user_id, u.username, r.room_id, rm.name AS room_name,
         r.seat_id, s.seat_no, r.reserve_date, r.time_slot, t.name AS slot_name,
         r.reserve_status, r.settle_time, r.create_time
  FROM reservation r
  LEFT JOIN `user` u  ON u.id = r.user_id
  LEFT JOIN room rm    ON rm.id = r.room_id      <!-- 历史预约需保留名称：不加 rm.is_deleted=0 -->
  LEFT JOIN seat s     ON s.id = r.seat_id       <!-- 契约要求座位号不过滤软删 -->
  LEFT JOIN time_slot_dictionary t ON t.code = r.time_slot
  <where>
    <if test="userId != null">AND r.user_id = #{userId}</if>
    <if test="roomName != null and roomName != ''">AND rm.name LIKE CONCAT('%', #{roomName}, '%')</if>
    <if test="reserveStatus != null">AND r.reserve_status = #{reserveStatus}</if>
  </where>
  ORDER BY ${orderBy}   <!-- 值来自白名单 switch 的常量片段，永不拼接用户输入 -->
</select>
```

### 4.2 前端分层

| 层 | 职责 |
|----|------|
| 视图层（views / pages） | C 端选座页、预约页、社区页；B 端管理台各管理页。 |
| 组件层（components） | 座位图组件、时段选择器、指标卡、图表封装等可复用 UI。 |
| 状态层（Pinia stores） | 用户态、serverTime、时段字典、座位图数据缓存。 |
| API 层（services / api） | 按 API Reference 模块封装请求函数，返回结构化 VO（以 JSDoc 注释标注字段）。 |
| 工具/拦截层 | Axios 实例与拦截器（鉴权、错误码、serverTime 校准）、通用指令与守卫。 |

### 4.3 请求-响应主链路（示意）

```
浏览器(Vue3)
  ──HTTPS──▶ Nginx（静态资源 / 反向代理 /api）
                 │
                 ▼
            Spring Boot 单体
   Filter链(JWT鉴权: 状态校验→版本校验) → Controller → Service(@Transactional)
                 │                                   │
                 ▼                                   ▼
           统一响应(code/data/msg)+serverTime     MyBatis Mapper
                                                     │
                                                     ▼
                                            MySQL 8.0（STORED生成列唯一索引 / 逻辑外键列）
   （审计切面写 audit_log；文件走 本地/OSS + 缩略图；定时任务经 ShedLock 触发结单）
```

## 5. 与上游硬约束的兑现核对

| 上游冻结约束 | 选型如何兑现 |
|--------------|--------------|
| 防超卖双 STORED 生成列唯一索引 | 持久层用原生 SQL INSERT 依赖 MySQL 8.0 生成列唯一索引；捕获 1062 后按 `(userId,reserveDate,timeSlot)`、`(seatId,reserveDate,timeSlot)` 存在性回查定码，MyBatis 精确可控。 |
| 逻辑外键（禁物理外键） | MyBatis 显式 SQL 承担删除前存在性校验与同事务按序删子表；不依赖 DB 约束，符合"约束上移到应用层"。 |
| 时段末 CAS 结单 | `UPDATE ... WHERE reserve_status=? AND time_slot_end<NOW()` 由 Mapper 精确下发；`@Scheduled`+ShedLock 保证不重复触发，affectedRows 判幂等。 |
| tokenVersion 吊销 | Spring Security 过滤器链 + 用户表版本字段比对，状态校验优先于版本校验。 |
| serverTime 基准 | 只读接口统一下发 serverTime，前端 dayjs/Pinia 以之为唯一时间基准。 |
| MySQL 版本门槛 | 强制 MySQL 8.0.x（STORED 唯一索引、TIMESTAMP 组合、窗口函数），Flyway 迁移脚本以 8.0 语法为准。 |

## 6. 技术栈版本清单

| 类别 | 技术 | 版本 |
|------|------|------|
| 后端运行时 | Java | 17 (LTS) |
| 后端框架 | Spring Boot | 3.2.x |
| 安全 | Spring Security | 6.x |
| 持久层 | MyBatis + Starter | 3.x |
| 连接池 | HikariCP | Boot 默认 |
| 迁移 | Flyway | 9.x |
| 分页 | PageHelper (pagehelper-spring-boot-starter) | 2.x |
| API 文档 | springdoc-openapi | 2.x |
| 数据库 | MySQL | 8.0.x（最低 5.7） |
| 定时任务 | Quartz / ShedLock | 按需（推荐 ShedLock） |
| 前端框架 | Vue | 3.x |
| 构建 | Vite | 5.x |
| UI | Element Plus | 2.x |
| 路由/状态 | Vue Router / Pinia | 4.x / 2.x |
| HTTP | Axios | 1.x |
| 图表 | ECharts | 5.x |
| 前端语言 | JavaScript（ESM，无 TypeScript） | ES2022 |
| 缩略图 | Thumbnailator | 0.4.x |

## 7. 后续章节预告（本章不展开）

部署拓扑与实例规划、定时任务调度与监控告警指标（超卖冲突率、结单积压）、鉴权令牌体系落地、文件存储与鉴权访问、缓存策略、viewCount 去重方案、容量估算、备份恢复、灰度发布——这些属于架构后续章节，将以本章选型与分层为基线展开。

---

内容由 AI 生成
