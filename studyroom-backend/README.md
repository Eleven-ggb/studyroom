# studyroom-backend

自习室预约选座系统 —— 后端服务。

基于 **Spring Boot 3.3.5 + MyBatis-Plus + MySQL 8** 的单体应用，同时为 C 端（学生用户）与 B 端（管理后台）提供 86 个 REST 接口，覆盖账户、自习室与座位、预约与签到、社区内容、文件上传、运营看板与审计日志。

核心难点集中在**预约并发防超卖**：不加分布式锁、不做「先查后写」，完全依赖 MySQL 生成列唯一索引 + CAS 更新在数据库层裁决。

| 项 | 值 |
| --- | --- |
| 构建工具 | Maven（含 Wrapper 3.10.1） |
| 运行时 | JDK 17 |
| 框架 | Spring Boot 3.3.5 |
| 持久层 | MyBatis-Plus 3.5.9 + MySQL 8.0.28+ |
| 鉴权 | Spring Security + 自研 JWT（JJWT 0.12.6） |
| 接口文档 | springdoc-openapi 2.6.0（OpenAPI 3 + Swagger UI） |
| 服务端口 | 8080 |
| 代码规模 | 215 个 Java 文件 / 约 15,200 行 |

---

## 目录

- [技术栈](#技术栈)
- [系统架构](#系统架构)
- [目录结构](#目录结构)
- [核心设计](#核心设计)
  - [统一响应体与业务码](#1-统一响应体与业务码)
  - [鉴权链路与双端隔离](#2-鉴权链路与双端隔离)
  - [预约防超卖](#3-预约防超卖)
  - [预约状态机与定时任务](#4-预约状态机与定时任务)
  - [时间规则统一收口](#5-时间规则统一收口)
  - [文件上传](#6-文件上传)
  - [浏览防刷](#7-浏览防刷)
  - [审计日志](#8-审计日志)
- [数据模型](#数据模型)
- [接口清单](#接口清单)
- [快速开始](#快速开始)
- [配置说明](#配置说明)
- [日志](#日志)
- [开发约定](#开发约定)
- [已知限制与后续规划](#已知限制与后续规划)
- [相关文档](#相关文档)

---

## 技术栈

### 运行时与框架

| 组件 | 版本 | 用途 |
| --- | --- | --- |
| JDK | 17 | 语言级别，使用 `record` / `text block` / `var` |
| Spring Boot | 3.3.5 | 容器、自动装配、调度 |
| spring-boot-starter-web | — | Spring MVC、内嵌 Tomcat |
| spring-boot-starter-security | — | 过滤器链、BCrypt |
| spring-boot-starter-validation | — | Bean Validation（`@Valid`） |
| spring-boot-starter-test | — | JUnit 5 |

### 数据与安全

| 组件 | 版本 | 说明 |
| --- | --- | --- |
| mybatis-plus-spring-boot3-starter | 3.5.9 | `BaseMapper`、分页、逻辑删除 |
| mybatis-plus-jsqlparser | 3.5.9 | 3.5.9 起分页插件被拆出独立模块，**必须显式引入**，否则 `PaginationInnerInterceptor` 找不到 |
| mysql-connector-j | Boot 管理 | MySQL 8 驱动 |
| jjwt-api / impl / jackson | 0.12.6 | JWT 签发与验签（HS256） |

### 工具

| 组件 | 版本 | 说明 |
| --- | --- | --- |
| springdoc-openapi-starter-webmvc-ui | 2.6.0 | 版本必须与 Boot 大版本对齐，跨版本会因 `ControllerAdvice` 变更导致启动失败 |
| thumbnailator | 0.4.20 | 纯 Java 缩略图生成，无本地库依赖 |
| lombok | Boot 管理 | `@Data` / `@Slf4j` / `@RequiredArgsConstructor` |

> `maven-compiler-plugin` 的 `annotationProcessorPaths` 中 Lombok 版本**必须写死** `${lombok.version}`。省略后 Maven 能靠 `dependencyManagement` 解析，但 IntelliJ 会把版本记成 `unknown`，生成不存在的处理器路径，导致 IDE 内构建时 Lombok 完全失效（构造函数、getter、`log` 全部「找不到符号」）。

---

## 系统架构

### 分层

```mermaid
flowchart TB
    subgraph Client["调用方"]
        C["C 端前端<br/>Vue 3 + Vite :5173"]
        B["B 端后台<br/>/admin 路由"]
        S["Swagger UI<br/>/swagger-ui/index.html"]
    end

    subgraph Web["Web 层"]
        F["JwtAuthenticationFilter<br/>验签 → 端隔离 → 查状态 → 版本比对"]
        SC["SecurityFilterChain<br/>公开接口 / 角色 / 登录校验"]
        CT["Controller × 26<br/>参数校验 · 调 Service · 包 Result"]
    end

    subgraph Biz["业务层"]
        SV["Service / ServiceImpl × 27<br/>业务编排 · 事务边界"]
        SP["support × 6<br/>时间规则 · VO 装配 · 浏览闸门 · 用户名解析"]
    end

    subgraph Data["数据层"]
        MP["Mapper × 17<br/>BaseMapper + 自定义 XML"]
        DB[("MySQL 8<br/>study_room · 17 张表")]
    end

    subgraph Async["异步"]
        TK["ReservationSettleTask<br/>每分钟：爽约释放 / 签到结单"]
    end

    C --> F
    B --> F
    S --> SC
    F --> SC --> CT --> SV --> MP --> DB
    SV --> SP
    SP --> MP
    TK --> MP
```

### 包职责

| 包 | 数量 | 职责 |
| --- | --- | --- |
| `controller` | 26 | 只做参数接收/校验、调用 Service、包装 `Result`。**不写业务判断** |
| `service` | 27 | 业务接口，按 C 端 / B 端拆分（如 `RoomService` 与 `AdminRoomService`） |
| `service.impl` | 27 | 业务编排、事务边界、状态流转 |
| `service.support` | 6 | 跨模块复用的横切规则，见下 |
| `mapper` | 17 | MyBatis-Plus 接口，一表一 Mapper；复杂 SQL 落 `resources/mapper/*.xml` |
| `entity` | 17 | 数据库行映射，与表一一对应 |
| `dto` | 32 | 入参对象，承载 Bean Validation 注解 |
| `vo` | 31 | 出参对象，**绝不直接透出 Entity** |
| `config` | 9 | Security / MyBatis-Plus / CORS / Jackson / OpenAPI / 文件上传 / JWT 属性 |
| `security` | 9 | JWT 过滤器、`UserContext`、401/403 出口、路径清单 |
| `common` | 5 | `Result` / `PageResult` / `PageParams` / `BizCode` / 枚举 |
| `exception` | 2 | `BusinessException` + `GlobalExceptionHandler` |
| `util` | 3 | `JwtUtil` / `VisitorIdResolver` / `WebUtils` |
| `task` | 1 | 预约状态推进定时任务 |

**为什么 Entity / DTO / VO 三层分离**：Entity 跟着表结构走（含 `isDeleted`、生成列等内部字段），DTO 跟着接口契约走（含校验注解），VO 跟着展示需求走（含 `reserveStatusName`、`slotName`、`timeSlotText` 等派生字段）。三者混用会让「加一个内部字段」直接泄漏到 API 响应里。

### support 包：为什么单独抽出来

| 类 | 解决的问题 |
| --- | --- |
| `ReserveTimeRules` | 2005 / 2006 / 签到窗口 / 结单时刻的**唯一判定入口**。C14 座位图与 C15 提交预约若各写一套，会出现「座位图能点、提交报 2006」 |
| `ReservationVoAssembler` | C16 与 B26 共用同一套派生字段装配，保证同一条预约在两端文案一模一样 |
| `RoomVoAssembler` | 自习室实体 → VO 的**唯一转换入口**。C12/C13 与 B17 共用同一个 `RoomVO`，各写一份会出现「C 端有 `categoryName`、B 端忘了填」的字段漂移 |
| `ViewCounter` | 阅读量 +1 的唯一闸门，帖子与资讯共用同一防刷口径 |
| `UserNameResolver` | 把 `authorId` 批量补成可读账号名，避免审核后台只看到一串数字 ID，也避免 N+1 |
| `AuthorFilter` | B 端「按作者筛选」的三态解析（不筛选 / 命中若干 / 命中但为空），避免 `IN ()` 语法错误 |

---

## 目录结构

```text
studyroom-backend/
├── pom.xml
├── mvnw / mvnw.cmd / .mvn/
├── HELP.md
├── logs/                            # 运行日志（git 忽略）
├── uploads/                         # 上传文件落盘目录（git 忽略，启动时自动创建）
└── src/
    ├── main/
    │   ├── java/com/eleven/studyroom/
    │   │   ├── StudyroomBackendApplication.java   # @EnableScheduling 入口
    │   │   ├── common/
    │   │   │   ├── Result.java                    # {code, msg, data}
    │   │   │   ├── PageResult.java                # {total, rows}
    │   │   │   ├── PageParams.java                # 分页参数静默归一化
    │   │   │   ├── QuerySupport.java
    │   │   │   ├── BizCode.java                   # 1xxx/2xxx/3xxx/4xxx 业务码
    │   │   │   └── enums/
    │   │   │       ├── ReservationStatus.java     # 0/1/2/3/4
    │   │   │       └── AuditAction.java           # 审计动作码值
    │   │   ├── config/
    │   │   │   ├── SecurityConfig.java
    │   │   │   ├── CorsConfig.java / CorsProperties.java
    │   │   │   ├── MybatisPlusConfig.java
    │   │   │   ├── JacksonConfig.java
    │   │   │   ├── WebMvcConfig.java              # /uploads/** 静态映射
    │   │   │   ├── OpenApiConfig.java
    │   │   │   ├── JwtProperties.java
    │   │   │   └── FileUploadProperties.java
    │   │   ├── security/
    │   │   │   ├── JwtAuthenticationFilter.java   # 鉴权主链路
    │   │   │   ├── SecurityPaths.java             # 公开接口清单（两处共用）
    │   │   │   ├── UserContext.java               # ThreadLocal 当前身份
    │   │   │   ├── LoginUser.java
    │   │   │   ├── CustomUserDetailsService.java
    │   │   │   ├── AuthenticationEntryPointImpl.java   # 401
    │   │   │   ├── AccessDeniedHandlerImpl.java        # 403
    │   │   │   ├── AuthFailure.java
    │   │   │   └── SecurityResponseWriter.java
    │   │   ├── controller/                        # 26 个控制器
    │   │   ├── service/                           # 27 接口 + impl/ + support/
    │   │   ├── mapper/                            # 17 个 Mapper
    │   │   ├── entity/                            # 17 个实体
    │   │   ├── dto/                               # 32 个入参
    │   │   ├── vo/                                # 31 个出参
    │   │   ├── exception/
    │   │   │   ├── BusinessException.java
    │   │   │   └── GlobalExceptionHandler.java
    │   │   ├── util/
    │   │   │   ├── JwtUtil.java
    │   │   │   ├── VisitorIdResolver.java
    │   │   │   └── WebUtils.java
    │   │   └── task/
    │   │       └── ReservationSettleTask.java
    │   └── resources/
    │       ├── application.yml
    │       ├── logback.xml
    │       └── mapper/
    │           ├── ReservationMapper.xml          # 预约的全部自定义 SQL
    │           └── PostMapper.xml                 # 帖子列表多表聚合
    └── test/java/com/eleven/studyroom/
        └── StudyroomBackendApplicationTests.java
```

---

## 核心设计

### 1. 统一响应体与业务码

所有接口（含鉴权失败）都返回同一结构：

```json
{ "code": 1, "msg": "success", "data": null }
```

| 字段 | 含义 |
| --- | --- |
| `code` | 业务状态码。`1` 成功；非 `1` 业务失败（见 `BizCode`）；参数校验类错误恒为 `0` |
| `msg` | 可直接展示给用户的提示 |
| `data` | 业务数据；失败时为显式 `null` |

分页接口的 `data` 为 `{ "total": 36, "rows": [...] }`，`total` 是**总条数**而非总页数。

`Result` 类上标注了 `@JsonInclude(ALWAYS)`：全局配置了 `default-property-inclusion: non_null`，会把 `data` 字段整个从 JSON 里剔除，但契约要求三个字段恒定出现。

**业务码分段**

| 段 | 领域 | 示例 |
| --- | --- | --- |
| `0` | 通用失败 | 越权 / 跨端调用时配合 HTTP 403 |
| `1xxx` | 账户 | `1001` 用户名已存在、`1002` 用户名或密码错误、`1003` 账号已被封禁、`1005` 管理员已停用、`1006` 需强制改密 |
| `2xxx` | 预约 | `2001` 座位已被预约、`2002` 不可取消、`2003` 自习室不可预约、`2004` 您已预约该时段、`2005` 日期不合法、`2006` 时段不可预约、`2007` 预约不存在、`2008` 未到签到时间、`2009` 已过签到时间、`2010` 不可签到 |
| `3xxx` | 帖子 | `3001` 帖子不存在或已删除 |
| `4xxx` | 内容与资源约束 | `4001` 内容不存在、`4002` 自习室有未完成预约、`4003` 分类下有自习室、`4004` 座位有未完成预约、`4006` 分类下仍有内容、`4007` 分类名已存在 |

> 文档中 `4004` 之后直接是 `4006`，**不存在 `4005`**，`BizCode` 不臆造该码。

**HTTP 状态码口径**

| 场景 | HTTP | code |
| --- | --- | --- |
| 业务失败（可预见） | `200` | 非 1 |
| 参数校验 / 类型 / 报文解析失败 | `400` | `0` |
| 未认证、token 过期 | `401` | `0` |
| 越权、封禁、停用、强改密、跨端调用 | `403` | `0` 或对应业务码 |
| 路由不存在 | `404` | `0` |
| 未捕获异常 | `500` | `0`（不向前端泄漏堆栈/SQL） |

**关键分界**：路径匹配成功但记录查不到（`2003`/`3001`/`4001`）必须由 Service 抛 `BusinessException` 走 `200 + 业务码`，**绝不返回 404** —— 404 只表示路由不存在。

`BusinessException` 重写了 `fillInStackTrace()` 返回 `this`：业务异常是高频、非程序缺陷，关闭栈填充以降低开销。

### 2. 鉴权链路与双端隔离

无状态 JWT，无 Session、无 Cookie，CSRF 关闭。

**Token 载荷**

| 声明 | 含义 |
| --- | --- |
| `aud` | 端类型。C 端 `c`，B 端 `b` |
| `uid` / `aid` | 用户 id / 管理员 id。**禁止用通用 `id` 承载身份** |
| `tokenVersion` | 与库中 `token_version` 比对，实现「改密 / 登出 / 封禁即全端失效」 |
| `typ` | `access` / `refresh`。拒绝「拿 refreshToken 当 accessToken 用」 |
| `exp` | 过期时间 |

有效期：access **2 小时**，refresh **7 天**。续期采用轮换机制，`token_version` 用 CAS 递增（`WHERE id=? AND token_version=?`），影响行数为 0 即判定旧 refreshToken 已被使用。

**过滤器判定顺序**（`JwtAuthenticationFilter`，顺序不可调整）

```mermaid
sequenceDiagram
    autonumber
    participant R as 请求
    participant F as JwtAuthenticationFilter
    participant D as DB
    participant A as AuthorizationFilter
    participant H as Handler

    R->>F: Authorization: Bearer <token>
    alt 无 token
        F->>A: 匿名继续（由授权阶段决定 401）
    else 有 token
        F->>F: 1. 验签 + 有效期 → 失败 401
        F->>F: 2. typ 必须是 access → 失败 401
        F->>F: 3. aud 与接口所属端一致 → 不符 403
        F->>D: 4. 按 uid/aid 实时查库
        D-->>F: 账号状态（封禁 1003 / 停用 1005 / 强改密 1006）
        F->>F: 5. tokenVersion 比对 → 不符 401
        F->>F: 6. 写 SecurityContext + UserContext
        F->>A: 放行
    end
    A->>H: 授权通过
```

两处细节值得注意：

- **先查状态、最后比版本**。若顺序颠倒，封禁用户会先拿到 401 而不是 403 + `1003`，前端就无法区分「请重新登录」与「账号已被封禁」。
- **失败时不直接写响应，也不抛 `AccessDeniedException`**。过滤器在 MVC 之外，`@RestControllerAdvice` 捕获不到；而 `ExceptionTranslationFilter` 对匿名态抛出的 `AccessDeniedException` 会统一转成 401。因此把失败信息放进 request attribute（`AuthFailure`），显式调用对应的 `AuthenticationEntryPoint` / `AccessDeniedHandler` 渲染。

**授权规则（顺序即优先级）**

1. `OPTIONS /**` 与 `/uploads/**` 放行（后者来自 `<img src>`，浏览器不带 Authorization 头）
2. Swagger / OpenAPI 路径放行
3. `SecurityPaths.PUBLIC_MATCHERS` 放行（**按 HTTP 方法区分**：`GET /api/posts` 公开，`POST /api/posts` 需登录）
4. `/api/admin/**` 需要 `ROLE_ADMIN`
5. 其余全部需登录

**公开接口不跳过过滤器，而是「可选认证」**：`GET /api/posts/{id}` 这类接口登录后要派生 `liked`、浏览记录要按 uid 去重。若整体跳过过滤器就永远拿不到身份，`liked` 只能恒为 `false`。因此 token 有效就建立身份，无效/缺失一律按匿名放行，绝不返回 401/403。

**端隔离**在过滤器中完成（比 `SecurityConfig` 更早）：`aud=c` 调 `/api/admin/**` 返回 403，`aud=b` 调 C 端需登录接口同样 403。唯一例外是 `POST /api/files/upload`，双端通用。

`UserContext` 用 `ThreadLocal` 承载当前身份，在 Filter 的 `finally` 中清除 —— Tomcat 线程池复用线程，不清除会把上一个请求的身份带给下一个请求（越权事故）。

### 3. 预约防超卖

这是本项目最关键的设计。**不加分布式锁、不做「先查后写」**，直接 `INSERT`，让数据库裁决。

`reservation` 表有两个 `STORED` 生成列 + 唯一索引：

```sql
active_key      AS (CASE WHEN reserve_status IN (0,4)
                         THEN CONCAT(seat_id, '_', reserve_date, '_', time_slot) END) STORED,
user_active_key AS (CASE WHEN reserve_status IN (0,4)
                         THEN CONCAT(user_id, '_', reserve_date, '_', time_slot) END) STORED,

UNIQUE KEY uk_active      (active_key),        -- 同座位同时段只能一条有效预约
UNIQUE KEY uk_user_active (user_active_key)    -- 同用户同日同时段只能一条
```

三个要点：

1. **只对 `IN (0,4)` 求值**。待使用(0) 与已签到(4) 都占用座位；取消(2)、结单(1)、释放(3) 后生成列自动变 `NULL`，座位当场释放。
2. **冲突由 MySQL 抛 1062**，Spring 转成 `DuplicateKeyException`，按索引名映射业务码：`uk_user_active` → `2004`，`uk_active` → `2001`。
3. **`uk_active` 命中后还要补一次归属查询**。MySQL 按索引创建顺序报告冲突，`uk_active` 在 DDL 中先建，所以「同一用户重复约同一座位」这种两键同时冲突的场景只会报 `uk_active`。契约要求统一返回 `2004`，故补一次查询确认归属。这是**失败之后的判定**，不是写入前的竞态检查，不影响正确性。

**取消 / 签到一律用 CAS**，绝不 `selectById` 后 `updateById`：

```sql
-- 用户取消（C17）
UPDATE reservation SET reserve_status = 2
WHERE id = ? AND user_id = ? AND reserve_status = 0;

-- 用户签到（C32）
UPDATE reservation SET reserve_status = 4, check_in_time = ?
WHERE id = ? AND user_id = ? AND reserve_status = 0;
```

受影响行数为 0 即失败。`updateById` 会把并发状态覆盖掉 —— 两个请求同时取消，后到的会把已经结单的记录改回已取消。

**签到不加 `@Transactional`**：全程只有一条 CAS UPDATE，天然原子；包了事务反而会把幂等分支的「回查 + 返回 VO」拉长事务。

### 4. 预约状态机与定时任务

```mermaid
stateDiagram-v2
    state "待使用 (0)" as S0
    state "已完成 (1)" as S1
    state "已取消 (2)" as S2
    state "已释放 (3)" as S3
    state "已签到 (4)" as S4

    [*] --> S0: C15 提交预约
    S0 --> S2: C17 用户取消 / B27 强制取消
    S0 --> S4: C32 自助签到 / B52 代核销
    S0 --> S3: 定时任务 · 时段结束仍未签到
    S4 --> S1: 定时任务 · 时段结束结单
    S1 --> [*]
    S2 --> [*]
    S3 --> [*]
```

| 码 | 名称 | 含义 |
| --- | --- | --- |
| `0` | 待使用 | 尚未签到，占用座位与用户时段 |
| `1` | 已完成 | 时段结束后由定时任务结单，`settle_time` 有值 |
| `2` | 已取消 | 用户取消或管理员强退 |
| `3` | 已释放 | 时段结束仍未签到（爽约），座位回收，**不写 `settle_time`** |
| `4` | 已签到 | 自助签到或代核销，`check_in_time` 有值，继续占用至 `end_time` |

枚举值**不连续**（`4` 是后加的），任何校验必须用显式白名单 `[0,1,2,3,4]`，不得用 `status <= 3` 这类范围推导。

**`ReservationSettleTask`** 每分钟第 0 秒执行，两条互不重叠的扫描：

| 任务 | 条件 | 结果 |
| --- | --- | --- |
| 爽约释放 | `status=0` 且 `now > endTime` | → `3 已释放`，不写 `settle_time` |
| 签到结单 | `status=4` 且 `now > endTime` | → `1 已完成`，写 `settle_time` |

**释放时点是 `endTime` 而不是 `startTime + 30min`** —— 这是本任务最容易被写错的地方。签到窗口在 `start + 30min` 关闭，但那一刻**只关入口、不改状态**。若 13:30 就把状态置为 2 或 3，13:31 用户点签到会命中「状态不可签到」返回 `2010`，而契约要求的是 `2009 已过签到时间`，语义完全不同。

同理，爽约的正确终态是 **已释放(3)** 而不是已取消(2)：取消是「用户主动退出」，释放是「超时未到」，在看板上分属 `cancelCount` 与 `releasedCount`，混用会让取消率虚高。

**分批限流**：单批 `LIMIT 200`，单轮最多 50 批（1 万条/分钟），避免积压时一次锁住整表。每批都是独立的 CAS 更新，与用户签到/取消互不覆盖。

SQL 用相关子查询而非 JOIN —— MySQL 的多表 `UPDATE` 不支持 `ORDER BY` / `LIMIT`，而分批限流必须要 `LIMIT`。

### 5. 时间规则统一收口

`ReserveTimeRules` 是 2005 / 2006 / 签到窗口 / 结单时刻的唯一判定入口。

| 规则 | 判定 | 违反 |
| --- | --- | --- |
| 预约窗口 | 含当天起连续 7 个自然日（D0~D6） | `2005` |
| 时段合法 | 编码存在于 `time_slot_dictionary` | `2006` |
| 时段在开放区间 | `slotStart >= room.openTime && slotEnd <= room.closeTime`（完全落在） | `2006` |
| 当日时段未开始 | 今天且 `now < startTime` | `2006` |
| 取消截止 | `now < reserveDate + startTime` | `2002` |
| 自助签到窗口 | `[startTime, startTime + 30min]` 闭区间 | `2008` / `2009` |
| 代核销窗口 | `[startTime, endTime]` 闭区间 | `2008` / `2009` |

**所有「现在」都用 `ZoneId.of("Asia/Shanghai")` 常量**，不用 `LocalDate.now()`。部署到 UTC 容器时后者会整体偏 8 小时，表现为「今天的晚间时段莫名其妙不可约」。

**时段字典不硬编码**：起止时刻一律查库，字典改了规则自动跟随。签到宽限期 30 分钟是**系统常量**（PRD 1.3），不随自习室或时段变化，实现须用 `startTime.plus(30, MINUTE)` 计算，不得写死 `13:30`。

### 6. 文件上传

`POST /api/files/upload`，双端通用，同步生成缩略图。

| 项 | 值 |
| --- | --- |
| 允许类型 | `jpg` / `jpeg` / `png` |
| 业务上限 | 5MB（容器放宽到 10MB，让 5~10MB 的文件拿到明确提示而非容器的笼统报错） |
| 落盘路径 | `./uploads/{yyyy}/{MM}/{uuid}.{ext}` |
| 缩略图 | `{uuid}_thumb.{ext}`，最长边 400px，等比缩放，原图更小时不放大 |
| 访问前缀 | `/uploads`（由 `WebMvcConfig` 映射，`<img src>` 直接请求不带 token） |

**校验做两遍**：只看扩展名，把 `shell.txt` 改名成 `shell.png` 就能过；只看 magic number，`a.png` 里塞一张 jpg 也能过，后续按扩展名返回的 Content-Type 与真实内容不符。所以两步都做，**且要求两者指向同一类型**。

**文件名完全由 UUID 生成**，客户端文件名只用来取扩展名 —— 规避路径穿越与同名覆盖。

**落盘顺序**：先写原图，再同步生成缩略图，最后才拼 URL。缩略图生成失败视为整次上传失败并回滚原图，否则会留下前端永远拿不到缩略图的孤儿文件。

`WebMvcConfig` 用 `Path.toUri()` 而不是手拼 `file:` 前缀 —— Windows 绝对路径 `D:\...` 手拼会得到 `file:D:\...`，反斜杠与盘符冒号都会让 URL 解析出错。

### 7. 浏览防刷

`ViewCounter` 是阅读量 +1 的唯一入口，帖子与资讯共用。

规则：**同一访客 + 同一内容 + 同一自然日只计一次**。判定交给 `view_record` 的唯一索引 `uk_view(visitor_id, target_type, target_id, view_date)` 与 `INSERT IGNORE` —— 返回受影响行数 1 才让调用方执行 `view_count + 1`。

访客标识：登录用户取 `uid`，未登录取 IP + UA 摘要。`target_type` 为 `post` / `news`。

计数列一律**原子更新**（`UPDATE post SET view_count = view_count + 1`），严禁「查出来 +1 再写回」。

### 8. 审计日志

只覆盖 B 端敏感操作，`audit_log` 只增不删。

`AuditAction` 枚举统一码值（`createRoom`、`banUser`、`forceCancelReservation`、`forceCheckIn` 等），写入用 `AuditAction.XXX.code()` 而非手写字符串，避免 `createroom` / `createRoom ` 这类拼写漂移；读取时由后端派生出中文 `actionName`，前端不维护码表。

**不把中文名写进数据库**：`action` 是码值，中文是展示层信息。存中文会导致「改一个文案要 UPDATE 全表历史数据」，排序和筛选也会跟着变。

C32 用户自助签到**不写审计** —— 审计只覆盖 B 端敏感操作；两者写入的是同一个 `check_in_time` 字段，来源差异体现在 `AuditAction` 上。

---

## 数据模型

MySQL 8，InnoDB，`utf8mb4 / utf8mb4_unicode_ci`，会话时区固定 `+08:00`。

**全部表无 FOREIGN KEY**（逻辑外键，关联由应用层维护），外键约束改由应用层校验并返回业务码（如 `4003` / `4006`）。

| # | 表 | 说明 |
| --- | --- | --- |
| 1 | `user` | 用户。`token_version` 支撑全端失效 |
| 2 | `admin` | 管理员。`pwd_change_required` 首登强制改密 |
| 3 | `time_slot_dictionary` | 时段字典（上午 08:00-12:00 / 下午 13:00-17:00 / 晚间 18:00-22:00） |
| 4 | `room_category` | 自习室分类，`name` 唯一 |
| 5 | `room` | 自习室。`is_deleted` 软删除，`total_seats` 冗余计数 |
| 6 | `seat` | 座位。`uk_room_seatno(room_id, seat_no)`，`is_deleted` 软删除 |
| 7 | `reservation` | 预约事实表。两个生成列 + 两个唯一索引，**无 `is_deleted`** |
| 8 | `post_category` | 帖子分类，`name` 唯一 |
| 9 | `post` | 帖子。`images` 为 JSON 列，三个计数列原子更新 |
| 10 | `post_like` | 点赞。`uk_post_user(post_id, user_id)` |
| 11 | `comment` | 评论 |
| 12 | `view_record` | 浏览记录。`uk_view` 支撑每日去重 |
| 13 | `feedback` | 用户反馈 |
| 14 | `announcement` | 公告，含草稿态 |
| 15 | `news` | 资讯，含草稿态 |
| 16 | `banner` | 轮播图 |
| 17 | `audit_log` | 审计日志，只增不删 |

**软删除与物理删除的划分**

- 逻辑删除（`@TableLogic`）：`room`、`seat`。软删的座位**依然占着** `uk_room_seatno`，所以「删除后重新生成同编号」会撞 1062；正确做法是把那一行复活（`SeatMapper.revive`），而不是删旧插新 —— 后者会让历史预约失去 `seat_id` 归属。
- 物理删除：`post`、`comment`、`post_like`、`view_record`。删帖时同事务级联删除。
- `reservation` 是事实表，只靠状态流转，没有 `is_deleted` 列。

**展示型 JOIN 不加 `is_deleted = 0`**（BR-030）：历史预约要能显示当时的自习室名与座位号，资源软删后仍展示，否则用户会看到空白行。

`total_seats` 冗余列在 `generate` / `import` / `delete` 三个写操作后**重新计数**，而不是 ±1 增减 —— 增减在并发或补数据场景下会漂移。

---

## 接口清单

C 端前缀 `/api`，B 端前缀 `/api/admin`，共 **86 个接口**。

除公开接口外均需请求头 `Authorization: Bearer <accessToken>`；B 端还要求 token 的 `aud=b`。

### C 端（32 个）

| 编号 | 方法 | 路径 | 权限 | 说明 |
| --- | --- | --- | --- | --- |
| C01 | POST | `/api/users/register` | 公开 | 注册 |
| C02 | POST | `/api/users/login` | 公开 | 登录，返回双 token |
| C03 | POST | `/api/users/refresh` | 公开 | 续期（轮换） |
| C04 | POST | `/api/users/logout` | 用户 | 退出登录 |
| C05 | POST | `/api/users/change-password` | 用户 | 修改密码 |
| C06 | GET | `/api/users/profile` | 用户 | 查看个人信息 |
| C07 | PUT | `/api/users/profile` | 用户 | 修改个人信息 |
| C08 | GET | `/api/banners` | 公开 | 轮播图列表 |
| C09 | GET | `/api/time-slots` | 公开 | 时段字典 |
| C10 | GET | `/api/room-categories` | 公开 | 自习室分类字典 |
| C11 | GET | `/api/post-categories` | 公开 | 帖子分类字典 |
| C12 | GET | `/api/rooms` | 公开 | 自习室列表 |
| C13 | GET | `/api/rooms/{roomId}` | 公开 | 自习室详情 |
| C14 | GET | `/api/rooms/{roomId}/seats` | 公开 | 座位图 |
| C15 | POST | `/api/reservations` | 用户 | 提交预约 |
| C16 | GET | `/api/reservations/my` | 用户 | 我的预约 |
| C17 | PUT | `/api/reservations/{id}/cancel` | 用户 | 取消预约（仅本人） |
| C32 | POST | `/api/reservations/{id}/check-in` | 用户 | 到馆签到（仅本人） |
| C18 | GET | `/api/announcements` | 公开 | 公告列表 |
| C19 | GET | `/api/announcements/{id}` | 公开 | 公告详情 |
| C20 | GET | `/api/news` | 公开 | 资讯列表 |
| C21 | GET | `/api/news/{id}` | 公开 | 资讯详情 |
| C22 | GET | `/api/posts` | 公开 | 帖子列表 |
| C23 | POST | `/api/posts` | 用户 | 发帖 |
| C24 | GET | `/api/posts/{id}` | 公开 | 帖子详情 |
| C25 | PUT | `/api/posts/{id}/like` | 用户 | 设置点赞状态（幂等） |
| C26 | GET | `/api/posts/{id}/comments` | 公开 | 评论列表 |
| C27 | POST | `/api/posts/{id}/comments` | 用户 | 发表评论 |
| C28 | GET | `/api/comments/my` | 用户 | 我的评论 |
| C29 | POST | `/api/feedbacks` | 用户 | 提交反馈 |
| C30 | GET | `/api/feedbacks/my` | 用户 | 我的反馈 |
| C31 | POST | `/api/files/upload` | 用户/管理员 | 文件上传（同步缩略图） |

### B 端（54 个）

| 编号 | 方法 | 路径 | 说明 |
| --- | --- | --- | --- |
| B01 | POST | `/api/admin/login` | 登录（首登改密） |
| B02 | POST | `/api/admin/change-password` | 改密 |
| B03 | GET | `/api/admin/users` | 用户列表 |
| B04 | PUT | `/api/admin/users/{id}/status` | 封禁/解封（写审计，封禁级联取消预约） |
| B05 | GET | `/api/admin/admins` | 管理员列表 |
| B06 | POST | `/api/admin/admins` | 新增管理员 |
| B07 | PUT | `/api/admin/admins/{id}` | 修改/启停 |
| B08 | GET | `/api/admin/audit-logs` | 审计日志 |
| B09–B12 | GET/POST/PUT/DELETE | `/api/admin/room-categories` | 自习室分类 CRUD（删除校验 `4003`） |
| B13–B16 | GET/POST/PUT/DELETE | `/api/admin/post-categories` | 帖子分类 CRUD（删除校验 `4006`） |
| B17–B20 | GET/POST/PUT/DELETE | `/api/admin/rooms` | 自习室 CRUD（软删校验 `4002`） |
| B21 | GET | `/api/admin/rooms/{roomId}/seats` | 座位列表 |
| B22 | POST | `/api/admin/rooms/{roomId}/seats/generate` | 批量生成座位 |
| B23 | POST | `/api/admin/rooms/{roomId}/seats/import` | CSV 导入座位 |
| B24 | PUT | `/api/admin/seats/{id}` | 编辑座位 |
| B25 | DELETE | `/api/admin/seats/{id}` | 软删除（`4004`） |
| B26 | GET | `/api/admin/reservations` | 预约列表 |
| B27 | PUT | `/api/admin/reservations/{id}/cancel` | 强制取消（写审计） |
| B52 | PUT | `/api/admin/reservations/{id}/check-in` | 管理员代核销（写审计） |
| B28 | GET | `/api/admin/posts` | 帖子列表 |
| B29 | DELETE | `/api/admin/posts/{id}` | 删除帖子（写审计，级联） |
| B30 | GET | `/api/admin/comments` | 评论列表 |
| B31 | DELETE | `/api/admin/comments/{id}` | 删除评论（写审计，`commentCount−1`） |
| B32 | GET | `/api/admin/feedbacks` | 反馈列表 |
| B33 | PUT | `/api/admin/feedbacks/{id}` | 处理反馈（写审计） |
| B34–B37 | GET/POST/PUT/DELETE | `/api/admin/banners` | 轮播图 CRUD |
| B38–B42 | GET/POST/PUT/PUT publish/DELETE | `/api/admin/announcements` | 公告管理 |
| B43–B47 | GET/POST/PUT/PUT publish/DELETE | `/api/admin/news` | 资讯管理 |
| B48 | GET | `/api/admin/dashboard/stats` | 统计卡片 |
| B49 | GET | `/api/admin/dashboard/trends` | 近 7 天趋势 |
| B50 | GET | `/api/admin/dashboard/room-category` | 自习室分类分布 |
| B51 | GET | `/api/admin/dashboard/post-category` | 帖子分类分布 |
| B53 | GET | `/api/admin/dashboard/hot-rooms` | 热门自习室 TOP5 |
| B54 | GET | `/api/admin/dashboard/time-slots` | 时段偏好（恒 3 条，无预约补 0） |

### 看板口径

三个容易踩的坑，都在代码里显式处理：

1. **取消率的分母是五类状态之和**（0+1+2+3+4），即全部预约。五类互斥且并集为全量，所以分母 = 总条数；分母为 0 时返回 0 而不是 `NaN`。
2. **`type=used` 按 `settle_time` 分组**，不按 `reserve_date`。按预约日期分组会让「昨天的结单量」随定时任务跑批不断变大，曲线永远对不上历史。
3. **分类分布用 `LEFT JOIN` 保留 0 值分类**，否则新建但还没挂资源的分类会凭空消失。

没有数据的日期补 0 点在 Java 侧完成（7 次循环），比在 SQL 里生成日期序列简单，且不受 MySQL 版本限制。

### 分页

`page` / `pageSize` 按 **String 接收**，由 `PageParams` 统一归一化：

- `page < 1` 或非整数 → 按 `1`
- `pageSize < 1` → 按 `1`；`> 100` → 按 `100`
- **均不报错**（契约 2.6）

若直接声明成 `Integer`，`page=abc` 会先被 Spring 的类型转换拦成 `400`，与「静默归一化」不符。

请求页超过总页数时仍返回 `code=1`、`total` 为实际条数、`rows=[]` —— 因此 `PaginationInnerInterceptor` 关闭了 `overflow`（溢出回第一页）。

---

## 快速开始

### 1. 环境要求

| 项 | 版本 |
| --- | --- |
| JDK | 17+ |
| Maven | 3.6+（或直接用仓库内 `mvnw`） |
| MySQL | 8.0.28+ / 8.4 LTS |

### 2. 初始化数据库

在**仓库根目录**执行：

```bash
mysql -u root -p < study_room.sql
```

脚本会建库 `study_room`、建 17 张表，并初始化 3 条时段字典。

**已有旧库**（签到功能上线前的环境）改跑增量脚本：

```bash
mysql -u root -p < study_room_migration_checkin.sql
```

该脚本为 `reservation` 增加 `check_in_time` 列与 `reserve_status=4`，并把两个生成列的求值范围由 `=0` 扩为 `IN (0,4)`。

### 3. 预置管理员

脚本不包含管理员账号。首次使用需手工插入一条记录（`password` 为 BCrypt cost 12 的哈希，可用任意在线工具或临时写个 `BCryptPasswordEncoder(12).encode()` 生成）：

```sql
INSERT INTO admin (username, password, name, admin_status, pwd_change_required)
VALUES ('admin', '<bcrypt-hash>', '超级管理员', 1, 1);
```

`pwd_change_required = 1` 时，首次登录后访问除改密外的任何 B 端接口都会返回 `403 + 1006`，前端据此跳转改密页。

### 4. 修改数据源

编辑 `src/main/resources/application.yml`：

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/study_room?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true&rewriteBatchedStatements=true
    username: root
    password: 123456
```

`serverTimezone=Asia/Shanghai` **不可省略** —— 结单判定、趋势分组、取消截止都强依赖时区。

### 5. 启动

```bash
# 方式一：Maven Wrapper
./mvnw spring-boot:run

# 方式二：打包后运行
./mvnw clean package -DskipTests
java -jar target/studyroom-0.0.1-SNAPSHOT.jar
```

或在 IDEA 中直接运行 `StudyroomBackendApplication`。

启动成功后控制台会打印上传目录的绝对路径：

```text
[静态资源] /uploads/** -> file:///D:/A-JavaLearn/studyRoom/studyroom-backend/uploads/
```

### 6. 验证

| 入口 | 地址 |
| --- | --- |
| Swagger UI | http://localhost:8080/swagger-ui/index.html |
| OpenAPI JSON | http://localhost:8080/v3/api-docs |
| OpenAPI YAML | http://localhost:8080/v3/api-docs.yaml（可直接导入 Apifox / Postman） |

Swagger UI 右上角有 **Authorize** 按钮（全局声明了 `bearerAuth`），填入登录接口返回的 `accessToken` 即可调试全部接口 —— 注意**不要**带 `Bearer ` 前缀。

快速验证：

```bash
curl -X POST http://localhost:8080/api/users/register \
  -H "Content-Type: application/json" \
  -d '{"username":"tester01","password":"123456"}'

curl -X POST http://localhost:8080/api/users/login \
  -H "Content-Type: application/json" \
  -d '{"username":"tester01","password":"123456"}'

curl http://localhost:8080/api/rooms
```

### 7. 前端联调

前端 `studyroom-frontend` 在 `5173` 启动，Vite 把 `/api` 代理到 `http://localhost:8080`（见 `vite.config.js`，目标地址可用 `VITE_API_BASE_URL` 覆盖）。后端已配置 CORS，允许 `localhost` / `127.0.0.1` 任意端口与 `192.168.*` 局域网地址。

---

## 配置说明

全部配置集中在 `src/main/resources/application.yml`，无 profile 拆分。

### server

| 键 | 值 | 说明 |
| --- | --- | --- |
| `server.port` | `8080` | 服务端口 |
| `server.servlet.encoding.force` | `true` | Windows 默认 GBK，必须强制 UTF-8，否则中文入参/响应体乱码 |
| `server.tomcat.max-swallow-size` | `20MB` | 默认 2MB：超大请求体时 Tomcat 只吞掉 2MB 剩余字节就断连，前端看到 connection reset 而非统一 JSON 错误体 |

### 数据源

| 键 | 值 |
| --- | --- |
| `spring.datasource.hikari.maximum-pool-size` | `20` |
| `minimum-idle` | `5` |
| `connection-timeout` | `30000` |
| `max-lifetime` | `1800000` |

### 上传

| 键 | 值 | 说明 |
| --- | --- | --- |
| `file.upload.dir` | `./uploads` | 相对路径以**进程工作目录**为基准 |
| `file.upload.url-prefix` | `/uploads` | 对外访问前缀 |
| `file.upload.max-size` | `5242880` | 5MB，业务层判定 |
| `file.upload.thumbnail-size` | `400` | 缩略图最长边 |
| `spring.servlet.multipart.max-file-size` | `10MB` | 容器层放宽，让 5~10MB 文件拿到明确业务提示 |
| `spring.servlet.multipart.max-request-size` | `20MB` | 与 `max-swallow-size` 保持一致 |

### JWT

| 键 | 值 | 说明 |
| --- | --- | --- |
| `jwt.secret` | 32+ 字节字符串 | HS256 要求密钥 ≥ 32 字节 |
| `jwt.access-expiration` | `7200000` | 2 小时 |
| `jwt.refresh-expiration` | `604800000` | 7 天 |
| `jwt.header` | `Authorization` | |
| `jwt.token-prefix` | `Bearer ` | 注意尾部有一个空格 |

### MyBatis-Plus

| 键 | 值 | 说明 |
| --- | --- | --- |
| `mapper-locations` | `classpath*:/mapper/**/*.xml` | 自定义 SQL |
| `map-underscore-to-camel-case` | `true` | `check_in_time` → `checkInTime` |
| `log-impl` | `StdOutImpl` | **dev 用，prod 请删除此行**，否则日志爆炸 |
| `global-config.db-config.logic-delete-field` | `isDeleted` | 仅 `room` / `seat` 有该列 |
| `id-type` | `auto` | 主键自增 |

### CORS

| 键 | 值 |
| --- | --- |
| `cors.allowed-origin-patterns` | `http://localhost:[*]`、`http://127.0.0.1:[*]`、`http://192.168.*:[*]` |
| `cors.allow-credentials` | `false`（鉴权走 Authorization 头，不依赖 Cookie） |
| `cors.exposed-headers` | `Content-Disposition`（导出文件名） |
| `cors.max-age` | `3600` |

`[ * ]` 是 Spring 的端口通配语法。生产环境请把 `allowed-origins` 换成真实域名，并删掉 `192.168.*` 这类通配。

### 关键常量（代码内）

| 常量 | 值 | 位置 |
| --- | --- | --- |
| 预约窗口 | 7 天（D0~D6） | `ReserveTimeRules.BOOKING_WINDOW_DAYS` |
| 签到宽限 | 30 分钟 | `ReserveTimeRules.CHECK_IN_GRACE_MINUTES` |
| 业务时区 | `Asia/Shanghai` | `ReserveTimeRules.ZONE` |
| 分页上限 | 100 | `PageParams.MAX_PAGE_SIZE` |
| BCrypt cost | 12 | `SecurityConfig#passwordEncoder` |
| 定时任务批次 | 200 × 50 | `ReservationSettleTask` |
| 座位生成上限 | 50 行 × 50 列（2500 座） | `SeatGenerateDTO` |
| 用户名 / 密码长度 | 3–20 / 6–20 | `RegisterRequest` |

---

## 日志

`logback.xml` 配置双输出：

- **控制台**：统一格式 `时间 [线程] 级别 logger - 消息`
- **文件**：`logs/studyroom.log`（当前），按天 + 按 10MB 滚动归档为 `studyroom-yyyy-MM-dd.N.log`，保留 30 天，总量上限 1GB

日志级别：`root=info`，`com.eleven.studyroom=debug`，`com.eleven.studyroom.mapper=debug`。

业务日志统一用 `[模块]` 前缀，便于 grep：

```text
[提交预约] 成功 id=1024 userId=7 roomId=3 seatId=88 date=2026-12-06 slot=2
[取消预约] 成功 id=1024 userId=7 seatId=88 date=2026-12-06 slot=2
[签到] 成功 id=1024 userId=7 seatId=88 date=2026-12-06 slot=2 checkinTime=...
[预约任务] now=2026-12-06T22:00:00 释放(爽约)=3 结单(履约)=11
[静态资源] /uploads/** -> file:///.../uploads/
```

日志与 `uploads/` 均在 `.gitignore` 中。

---

## 开发约定

### 接口与契约

- 所有接口返回 `Result<T>`，不裸返 `List` 或 Entity
- 路径口径：C 端 `/api`，B 端 `/api/admin`；动作型子资源用「HTTP 方法 + 动作后缀」（`PUT /{id}/cancel`）
- 同一业务动作两端方法可以不同（C 端签到 `POST`，B 端代核销 `PUT`），属有意为之，不得为「对称」擅自改动已发布的 C32
- 分页参数按 String 接收，由 `PageParams` 归一化
- 时间格式由 `JacksonConfig` 统一：日期 `yyyy-MM-dd`、时分 `HH:mm`、日期时间 `yyyy-MM-dd'T'HH:mm:ss`

### 编码约定

- **身份一律取自 token**，禁止从请求参数取 `userId`（`UserContext.getUserId()`）
- **写操作一律 CAS 或唯一索引兜底**，禁止「先查后写」做并发判定
- **计数列原子更新**（`SET x = x + 1`），禁止读改写
- **多表 JOIN 落 Mapper XML**，Service 不拼 SQL；动态排序用白名单常量片段（`${orderBy}` 的值由 Java 侧生成，用户输入永不进 SQL）
- **派生字段由后端下发**（`reserveStatusName`、`actionName`、`slotName`、`timeSlotText`），前端不维护码表
- 业务异常用 `BusinessException.of(BizCode.XXX)`，不要 `throw new RuntimeException`
- 枚举校验用**显式白名单**，不用范围推导

### 新增一个接口的步骤

1. `dto/` 加入参（带 Bean Validation 注解）
2. `vo/` 加出参
3. `service/XxxService` 定义接口，`service/impl/` 实现（事务边界在此）
4. `controller/` 加方法，返回 `Result.success(...)`
5. 若需鉴权：确认路径不在 `SecurityPaths.PUBLIC_MATCHERS` 中
6. 复杂 SQL 落 `resources/mapper/XxxMapper.xml`
7. 在 `OpenApiConfig` 的全局 `bearerAuth` 下无需额外标注，Swagger 自动收录

---

## 已知限制与后续规划

### 当前限制

| 项 | 说明 |
| --- | --- |
| 密钥硬编码 | `jwt.secret` 与数据库密码直接写在 `application.yml`。**生产环境必须改为环境变量注入**（`${JWT_SECRET}` / `${DB_PASSWORD}`），且不要把真实密钥入仓 |
| 单实例部署 | `@EnableScheduling` 的定时任务无分布式锁。多实例部署时同一批数据会被并发更新（SQL 幂等，但会重复写日志）。需改为分布式锁或独立调度服务 |
| 无数据库版本管理 | DDL 靠手工执行 `study_room.sql` / `study_room_migration_checkin.sql`。建议引入 Flyway 或 Liquibase |
| 乐观锁为预埋 | `OptimisticLockerInnerInterceptor` 已注册，但 17 张表**没有任何 `version` 列**（`user.token_version` 是 JWT 吊销版本号，语义不同）。后续加列后只需在实体上标 `@Version` |
| 测试覆盖不足 | 仅有 `contextLoads` 冒烟测试。预约并发、状态机流转、时间边界均无自动化用例 |
| 文件存本地磁盘 | 单机可用，多实例或容器化需换对象存储（OSS / S3） |
| 无缓存层 | `tokenVersion` 每次请求实时查库。量级上来后可加 Redis，但需处理「改密后立即失效」的一致性 |
| 无接口限流 | 登录、注册、上传均无限流，存在暴力破解与刷量风险 |

### 可优化项

- `PostCreate` 未读取 `route.query.category`，「去提问」无法预置分类
- 看板柱状图按 series index 取色，分类数量变化时颜色会错位
- 「已取消」与「已释放」同用柔和红，视觉上不易区分

---

## 相关文档

| 文档 | 位置 | 内容 |
| --- | --- | --- |
| 接口文档 V1.0 | `../自习室预约选座系统-接口文档-V1.0.md` | 86 个接口的完整契约、业务码表、请求/响应示例 |
| PRD V2.6 | `../自习室预约选座系统PRD-V2.6.md` | 业务规则、状态机、权限矩阵、验收标准 |
| 技术选型与分层 | `../自习室预约选座系统ARCH-技术选型与分层.md` | 架构决策与理由 |
| 数据库设计 | `../DESIGN.md` | 完整 DDL、索引设计、字段口径 |
| 建表脚本 | `../study_room.sql` | 17 张表 + 时段字典初始化 |
| 签到增量脚本 | `../study_room_migration_checkin.sql` | 旧库升级到 `reserve_status=4` |
| 前端工程 | `../studyroom-frontend` | Vue 3 + Element Plus + ECharts |

---

## License

内部教学项目，未指定开源协议。
