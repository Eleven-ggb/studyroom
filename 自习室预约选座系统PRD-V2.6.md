# 自习室预约选座系统 产品需求文档（PRD）

> ## 文档版本：V2.10（V2.9 + 看板「热门自习室 TOP5」「时段偏好」两图及接口登记）
>
> 文件名沿用 `自习室预约选座系统PRD-V2.6.md`，仅为保持既有引用有效；**内容、状态枚举、错误码与业务规则一律以本行声明的 V2.10 为准**（增量清单见第十一章）。
>
> **编写日期**：2026-11-21
> **修订日期**：2026-11-28（V2.7 新增签到核销；V2.8 新增管理员代核销；V2.9 收紧代核销时间窗为 `[startTime, endTime]`；**V2.10 登记看板新增的热门自习室 TOP5 与时段偏好两图及 B53/B54 接口**，变更清单见 11.7）
> **产品名称**：自习室预约选座系统（STUDY ROOM）
> **产品定位**：面向高校学生与运营管理员的自习室在线预约、可视化选座与社区运营一体化平台

---

## 一、产品概述

### 1.1 背景与目标

高校自习室资源长期紧张，线下"占座"模式存在效率低、不公平、座位空置浪费、缺乏数据沉淀等问题。本系统通过**线上预约 + 可视化选座**实现座位资源数字化管理，并叠加**论坛社区、资讯公告、意见反馈**形成学生自助服务闭环，为管理员提供**数据看板 + 全量后台管理**能力。

**核心目标：**

- 学生可在 Web 端完成"浏览自习室 → 选日期与时段 → 可视化选座 → 预约/取消"全流程；取消后座位立即可被再次预约；
- 管理员可对自习室、座位布局、分类、预约、帖子/评论、资讯/公告/轮播图、反馈、用户进行统一管理，对管理员账号仅提供列表/新增/修改/启停（不提供删除，以停用替代并保留审计关联）；
- 通过数据看板直观呈现运营指标（区分有效预约、结单量与取消），辅助决策；
- 前后端以统一 RESTful 接口契约对接（HTTP 语义码 + 业务 `code` 双层判定）。

### 1.2 产品架构图

```
自习室预约选座系统
├── 用户端（C端，Web/H5）  路由前缀 /api
│   ├── 首页（轮播图 / 公告栏 / 热门资讯 / 热门帖子）
│   ├── 登录注册 / 修改密码 / 退出登录
│   ├── 自习室浏览（搜索 + 分类筛选 + 分页）
│   ├── 座位预约（日期 + 时段选择 → 可视化选座 → 确认预约）
│   ├── 我的预约（列表 / 到馆签到 / 取消）
│   ├── 交流论坛（帖子列表 / 发帖 / 详情 / 点赞 / 评论）
│   ├── 自习室资讯 / 公告信息（含详情）
│   ├── 意见反馈（提交 + 查看处理结果）
│   └── 个人中心（个人信息 / 我的预约 / 我的帖子 / 我的反馈 / 我的评论）
└── 管理后台（B端，Web）  路由前缀 /api/admin
    ├── 数据看板（统计卡片 + 趋势 + 分类分布）
    ├── 自习室分类管理（CRUD）
    ├── 自习室管理（CRUD + 搜索筛选）
    ├── 座位布局管理（生成 / 编辑 / 删除 / 导入）
    ├── 预约管理（列表 + 强制取消 + 代核销）
    ├── 帖子管理 / 帖子分类管理 / 评论管理
    ├── 反馈管理（列表 + 处理回复）
    ├── 轮播图管理 / 公告管理 / 资讯管理
    ├── 用户管理（列表 + 封禁/解封）
    ├── 管理员管理（列表/新增/修改/启停 + 改密，无删除）
    ├── 审计日志（管理员敏感操作留痕）
    └── 管理员登录
```

> 说明：帖子分类、自习室分类由管理员在后台维护，普通用户不可自定义；两者名称均唯一（重名返回 4007）。时段字典固定（3 条），后台不开放编辑，C 端通过 `GET /api/time-slots` 只读获取，前后端均不得硬编码时段起止时间。

### 1.3 术语表

| 术语 | 定义 |
| ---- | ---- |
| 预约 | 用户针对"某自习室某座位某自然日某时段"发起的占位记录，本系统以**时段**为预约粒度 |
| 时段 | 一天内的固定预约单元，编码 1 上午 08:00–12:00、2 下午 13:00–17:00、3 晚间 18:00–22:00。时段为系统字典，不可自定义 |
| 时段字典 timeSlotDictionary | 系统内置 3 条固定记录（`code` + `name` + `startTime` + `endTime`），C 端经 `GET /api/time-slots` 只读获取，前后端均不得硬编码起止时间。**时段开始时刻** = `reserveDate + startTime`，用于取消截止、签到开始与签到截止（`startTime + 30 分钟`）判定，同时是**管理员代核销的下界**；**时段结束时刻** = `reserveDate + endTime`，用于**管理员代核销的上界**、定时结单/释放判定 |
| 签到窗口 | **用户自助签到**的闭区间 `[reserveDate + startTime, reserveDate + startTime + 30 分钟]`，起止取自时段字典。例如下午时段 13:00 开始，窗口为 **13:00:00–13:30:00**；窗口内本人待使用预约可签，早于开始返回 2008，晚于 `startTime + 30 分钟` 返回 2009。窗口**不覆盖整个时段**，用于防止「迟到很久仍签到」变相占座（理由见 6.4）。**管理员代核销使用另一条窗口** `[startTime, endTime]`：不与用户端 30 分钟窗口共享上界，但**下界同为 `startTime`**——早于时段开始不得代签（见 6.4「管理员代核销」） |
| 签到宽限期 | 固定 **30 分钟**，以 `startTime` 为起点计算，不随自习室或时段变化。属于系统常量而非字典字段；如需调整，须同步修改签到校验、前端三态与 2008/2009 触发时点（**座位释放仍在 `endTime`，不受该常量影响**；若要求提前释放才需改 6.3）。该常量**只约束用户自助签到**，不约束管理员代核销（代核销用 `[startTime, endTime]`，上界由时段字典 `endTime` 决定） |
| 可用时段 | 完全落在自习室 `[openTime, closeTime]` 区间内的时段，边界取自时段字典的 `startTime`/`endTime`。例如开放 08:30–17:00，则上午时段（08:00 起）不可用，下午时段可用 |
| 有效预约 | 尚未结束且未取消的预约（`reserveStatus IN (0,4)`，即待使用 + 已签到），唯一占用座位时段；取消、释放、结单后不再占用 |
| 待使用 / 已完成 / 已取消 / 已释放 / 已签到 | 预约状态（reserveStatus = 0 / 1 / 2 / 3 / 4）。**已签到(4)** 指用户到馆完成核销、时段进行中；**已完成(1)** 指时段结束且已签到，由定时任务结单（履约完成并写 `settleTime`）；**已释放(3)** 指时段结束仍未签到，座位回收（爽约）。V2.7 起启用签到，`3` 由爽约产生 |
| 可选 / 已选 / 已预约 | 座位图三种可视化状态（可选=可点选，已选=当前用户选中且仅前端态，已预约=该时段他人已占）。后端只返回 `seatVisualStatus`，"已选"由前端维护 |
| 新自习室 | 卡片标签，按 `createTime` 距今 ≤7 天自动判定，不单独设字段 |
| 讲台 / 入口 | 座位图方位标识。座位表 `landmark` 字段（1 靠讲台 / 2 靠入口 / 0 无）驱动；无数据时不展示 |
| Token | 登录成功后下发的 JWT 令牌，通过 `Authorization: Bearer <token>` 携带；登录返回 `accessToken` 与 `refreshToken` |
| tokenVersion | 用户/管理员令牌版本号，存于账号表（初始 0）。签发时写入 JWT 载荷，鉴权时比对载荷版本与库中版本，不一致即 401；改密/登出/refresh 续期通过递增版本号使旧令牌即时失效（单活跃会话）。状态校验优先于版本校验，见 3.8 |
| 有效预约数 effectiveCount | 看板指标，reserveStatus IN (0,1,4)（待使用 + 已完成 + 已签到），**不含**已取消(2)与已释放(3)；详见 3.7 状态归属 |
| code | 业务状态码，1 表示成功，非 1 表示业务失败，配合 HTTP 状态码双层判定 |

---

## 二、用户角色与权限

| 角色 | 端 | 获取令牌接口 | 核心权限 |
| ---- | -- | ------------ | -------- |
| **普通用户（学生）** | C端 | `POST /api/users/login` | 浏览自习室、预约/取消座位、发帖/点赞/评论、提交与查看反馈、查看与修改个人信息 |
| **管理员** | B端 | `POST /api/admin/login` | 全量后台管理、座位布局维护、数据看板、强制取消预约、封禁用户、内容审核、字典维护、管理员管理、查看审计日志 |

> **权限隔离规则（双向）**：B 端接口（`/api/admin/**`）需携带管理员 token，后端校验角色，普通用户越权访问返回 HTTP `403 Forbidden` + `code=0`；**管理员 token 调用 C 端需登录接口（`/reservations/my`、点赞、评论、发帖等）按无权限处理，返回 `403 + code=0`**；C 端需登录接口需携带普通用户 token，缺失/过期返回 HTTP `401 Unauthorized`。判定依据为 JWT 载荷中的端类型 `aud`（`c`/`b`），见 3.8。
>
> **身份来源规则**：所有 `/my` 结尾接口、`/users/profile` 及任何以"当前用户"为数据范围的接口，`userId` **一律取自 JWT 载荷**（`uid`），**忽略并覆盖**请求中传入的 `userId`/`authorId` 等身份类参数；参数与 token 不一致时以 token 为准，不额外报错（避免被用于身份探测）。帖子列表的公开 `authorId` 过滤除外（帖子公开可见），但"我的帖子"必须走 token 派生。
>
> **封禁拦截口径**：账号被封禁（`accountStatus=0`）时，登录接口返回 `200 + code=1003`；已持有效 token 的封禁用户调用**需登录接口**统一返回 HTTP `403 Forbidden` + `code=1003`，前端清除本地 token 并跳登录页。**封禁仅拦截需登录接口**；公开接口（帖子/资讯/公告浏览等）对包括封禁用户在内的所有访问者开放，不强制解析 token 查状态。封禁操作时须级联取消该用户待使用预约（见 5.6）。

## 三、全局通用规范（前后端契约）

### 3.1 统一响应格式

```json
{ "code": 1, "msg": "success", "data": null }
```

| 字段 | 类型 | 说明 |
| ---- | ---- | ---- |
| code | number | 业务状态码，1=业务成功，非 1=业务失败 |
| msg | string | 提示信息，可直接用于前端展示 |
| data | any | 业务数据，失败时通常为 null |

> **分页响应嵌套**：所有**业务分页列表接口**的 `data` 固定为 `{ "total": <总条数>, "rows": [...] }`，即完整响应为 `{ "code": 1, "msg": "success", "data": { "total": 36, "rows": [...] } }`。`total` 是总记录条数，非总页数。字典/地图类只读接口（`GET /api/time-slots`、座位图 `GET /rooms/{roomId}/seats`）不分页，`data` 结构见 3.10.1 / 3.10.3。

### 3.2 HTTP 状态码 + 业务码双层判定

| HTTP 状态码 | 含义 | 适用场景 |
| ----------- | ---- | -------- |
| 200 OK | 请求成功 | 正常业务，以及可预见业务失败（密码错误、座位被抢等，配合 `code` 返回原因） |
| 400 Bad Request | 参数错误 | 必填缺失、格式/类型错误（含图片数量/大小超限） |
| 401 Unauthorized | 未认证 | Token 缺失/无效/过期，需重新登录 |
| 403 Forbidden | 拒绝访问 | ① 已登录但无权限（普通用户调 B 端接口，`code=0`）；② 被封禁用户调用需登录接口（`code=1003`）；③ 管理员已停用调用 B 端接口（`code=1005`）；④ 首登管理员未完成强制改密（`code=1006`） |
| 404 Not Found | 路由不存在 | **仅**路由/路径不存在。业务资源（帖子/资讯/公告/自习室/座位/预约等）ID 不存在一律 HTTP 200 + 对应业务码（3001/4001 等），不使用 404 |
| 500 Internal Server Error | 服务器异常 | 代码报错、DB 连接失败等 |

> **404 与业务码的分界**：判断标准是"路由是否存在"而非"数据是否存在"。接口路径匹配成功但目标记录查不到 → `200 + 业务码`；接口路径本身不存在 → `404`。后端统一遵守，前端拦截器据此处理。

**判定优先级**：前端拦截器先按 HTTP 状态码做全局处理——

1. `401` → 清除 token；C 端请求跳 `/login`，B 端（`/api/admin/**` 发起）跳 `/admin/login`；
2. `403` 且 `code=1003` → （用户封禁）清除 C 端 token，跳 C 端登录页并提示"账号已被封禁"；
3. `403` 且 `code=1005` → （管理员停用）清除 B 端 token，跳 `/admin/login` 并提示"账号已被停用"；
4. `403` 且 `code=1006` → （首登强制改密）跳改密页，**保留 token**，仅放行改密接口；
5. `403` 且 `code` 非 1003/1005/1006 → 提示"无权限访问"，**不清除 token**，返回上一页；
6. `404` → 提示"页面不存在（路由无效）"，**不清除 token**，记录日志；
7. `400` → 展示 `msg`，不跳页；
8. `500` → 提示"服务异常"，记录日志；
9. `200` → 再按 `code` 做具体业务提示（`code=1` 正常渲染，非 1 toast）。

### 3.3 业务错误码表

| code | msg | HTTP | 触发场景 | 前端建议处理 |
| ---- | --- | ---- | -------- | ------------ |
| 1 | success | 200 | 业务成功 | — |
| 0 | 操作失败 | 200 / 403 | 通用业务失败兜底；普通用户越权调 B 端接口时为 403 | toast 提示 / 无权限提示 |
| 1001 | 用户名已存在 | 200 | 注册冲突 | 提示更换用户名 |
| 1002 | 用户名或密码错误 | 200 | 登录失败 | 提示 |
| 1003 | 账号已被封禁 | 200 / 403 | 登录返回 200；已登录用户调用接口返回 403 | 提示联系管理员，清 token |
| 1004 | 旧密码错误 | 200 | 修改密码 | 提示 |
| 1005 | 管理员账号已停用 | 403 | 已停用管理员（adminStatus=0）持 token 调用 B 端接口 | 清 B 端 token，跳 /admin/login |
| 1006 | 需强制修改密码 | 403 | 首登管理员（pwdChangeRequired=1）访问除改密外的 B 端接口 | 跳改密页，保留 token |
| 1007 | 不能停用当前账号 | 200 | 管理员停用自己（目标 id == 当前登录管理员 id） | 提示"请由其他管理员操作" |
| 1008 | 管理员用户名已存在 | 200 | 新增管理员时 username 与其他管理员重复（唯一索引 `uk_username`） | 提示更换用户名 |
| 2007 | 预约不存在或无权操作 | 200 | 用户取消 / 自助签到时目标预约不存在、**或 userId 与 token 不符**（防枚举：两者返回同一码）。**B52 代核销不使用本码**（管理端按 id 操作，不存在按 2002） | 提示，不暴露他人预约存在性 |
| 2001 | 座位在该时段已被预约 | 200 | 与**有效预约（`reserveStatus IN (0,4)`，待使用或已签到）**冲突（`activeKey` 命中）；历史取消/结单/释放记录不触发 | 刷新座位图 |
| 2002 | 该预约不可取消 / 该预约不可代核销 | 200 | **状态位冲突码，仅用于「取消」与「管理员代核销」两类操作**。取消：已完成/已取消/已释放/**已签到(4)**/已过取消时点（当前时间 ≥ `reserveDate + 时段字典 startTime`），或 CAS 受影响行数为 0。代核销（5.4 / B52）：状态为已完成(1)/已取消(2)/已释放(3)，或 CAS 受影响行数为 0。**C 端自助签到（C32）不得返回本码**（签到状态冲突见 2010） | 提示并刷新列表；`msg` 按接口区分（「该预约不可取消」/「该预约状态不可代核销」） |
| 2003 | 自习室不存在或不可预约 | 200 | 目标自习室 ID 不存在、已关闭（`roomStatus=0`）或已软删除；座位图与预约均适用 | 提示 |
| 2004 | 您已预约该时段座位 | 200 | 同一用户同日同时段已有**进行中预约（0/4）**（`userActiveKey` 命中）；已取消/已释放/已完成记录可重新预约；判定优先于 2001 | 提示 |
| 2005 | 预约日期不合法 | 200 | 不在含当天连续 7 个自然日内 | 提示 |
| 2006 | 该时段不可预约 | 200 | 时段编码非法，或已开始/已结束（起止时刻取自时段字典），或未完全落在自习室开放区间内 | 提示换时段 |
| 2008 | 未到签到时间 | 200 | 签到：当前时间 < `reserveDate + 时段字典 startTime`（早于签到窗口开启）。**C32 与 B52 共用本码**：C32 的下界是用户签到窗口开启时刻，B52 的下界是时段开始时刻，两者同为 `startTime` | C 端：按钮置灰 + 倒计时「13:00 开放签到」；B 端：提示「未到时段开始时间，不可代核销」 |
| 2009 | 已过签到时间 | 200 | 用户自助签到（C32）：当前时间 > `reserveDate + 时段字典 startTime + 30 分钟`（晚于签到窗口关闭）。**管理员代核销（B52）：当前时间 > `reserveDate + endTime`**（已过整个时段，不再允许补签） | 提示已过签到时间并刷新列表；此后仍为待使用的记录由 `endTime` 定时任务置为已释放 |
| 2010 | 该预约不可签到 | 200 | 签到：记录状态为已取消(2)/已释放(3)/已完成(1)，或 CAS 受影响行数为 0 且重查仍非已签到。**与取消的 2002 严格分离** | 提示并刷新列表 |
| 3001 | 帖子不存在或已删除 | 200 | 帖子查询失败 | 提示 |
| 4001 | 内容不存在或已删除 | 200 | 资讯/公告详情查询失败 | 提示 |
| 4002 | 自习室存在未完成预约，禁止删除 | 200 | 删除自习室时存在 `reserveStatus IN (0,4)`（待使用或已签到，均属占用中） | 提示先处理预约 |
| 4003 | 分类下仍有自习室，禁止删除 | 200 | 删除自习室分类时其下仍有自习室 | 提示先转移/删除 |
| 4004 | 座位存在未完成预约，禁止删除 | 200 | 删除座位时存在 `reserveStatus IN (0,4)` | 提示先处理预约 |
| 4006 | 分类下仍有内容，禁止删除 | 200 | 删除帖子分类时仍有帖子引用 | 提示先转移帖子 |
| 4007 | 分类名称已存在 | 200 | 新增或修改自习室分类/帖子分类时 `name` 与其他分类重复（唯一索引约束） | 提示更换名称 |

> 错误码分段：1xxx 账户 / 2xxx 预约 / 3xxx 帖子 / 4xxx 内容与资源约束。参数校验类错误使用 HTTP 400 + `code=0`，不占用业务码号段。
>
> **号段占用**：2xxx 已用至 **2010**（V2.7 新增 2008/2009/2010；V2.8/V2.9 未新增号码，仅扩展 2002/2008/2009 的适用接口），下一条预约类错误码从 **2011** 起；4xxx 现有 4001/4002/4003/4004/4006/4007，4005 未被占用。**2002 与 2010 不可合并**：前者用于取消与管理员代核销的状态冲突，后者仅用于 C 端自助签到的状态冲突，前端按 code 区分文案与后续动作。**V2.9 起 B52 也返回 2008**：代核销的时间窗为 `[startTime, endTime]` 闭区间，`now < startTime` 返回 `2008`、`now > endTime` 返回 `2009`；**早于时段开始不得代签**——用户尚未到场却置为「使用中」，既与「代为核实到场」的语义冲突，又会把座位锁死到 `endTime`，形成刷单/占座漏洞。
> **变更登记**：错误码的新增/修改一律登记到第十一章「版本变更与错误码登记」，本章与第十一章须同时更新，不得只改一处。

### 3.4 请求头规范

| Header | 是否必须 | 说明 |
| ------ | -------- | ---- |
| Authorization | 见下方说明 | 格式 `Bearer <token>` |
| Content-Type | POST/PUT 必须 | `application/json`；文件上传为 `multipart/form-data` |
| Accept | 否 | `application/json` |

- **公开接口（可不携带 token）**：`POST /users/register`、`POST /users/login`、`POST /users/refresh`（凭 refreshToken，不需 accessToken）、`GET /banners`、`GET /time-slots`、`GET /room-categories`、`GET /post-categories`、`GET /rooms`、`GET /rooms/{id}`、`GET /rooms/{id}/seats`、`GET /announcements` 及其详情、`GET /news` 及其详情、`GET /posts` 及其详情、`GET /posts/{id}/comments`。
- **必须携带用户 token**：所有写操作（预约、取消、签到、发帖、点赞、评论、反馈、改密、退出登录）及 `/users/profile`、`/reservations/my`、`/comments/my`、`/feedbacks/my`。**例外**：`POST /files/upload` 同时接受管理员 token（B 端封面/轮播图/资讯配图需要），鉴权列标注为「用户/管理员」。
- **必须携带管理员 token**：全部 `/api/admin/**`。
- **RESTful 约定例外**：动作型子资源 `PUT /reservations/{id}/cancel`、`POST /reservations/{id}/check-in`、`PUT /admin/reservations/{id}/cancel`、`PUT /admin/reservations/{id}/check-in`、`PUT /admin/users/{id}/status` 使用「HTTP 方法 + 动作后缀」形式，作为本契约显式约定，资源型更新仍用 `PUT /resource/{id}`。方法选择按**端**划分：**C 端签到沿用 `POST`**（C32 契约已发布，签到虽幂等，仍按业务动作语义使用 POST，重复提交由服务端幂等逻辑兜底）；**B 端动作型子资源统一 `PUT`**（与 B27 强制取消一致，B52 代核销用 `PUT`）。同一业务动作两端方法不同属**有意为之**，实现时不得为「对称」擅自改动已发布的 C32。

### 3.5 时间与日期格式

| 类型 | 格式 | 示例 |
| ---- | ---- | ---- |
| 日期 | YYYY-MM-DD | 2026-11-22 |
| 时间（时分） | HH:mm | 08:00 |
| 日期时间 | YYYY-MM-DDTHH:mm:ss | 2026-11-21T09:23:00 |

> 所有日期示例以文档编写日为基准取未来日期，避免示例本身违反 BR-004；原型图中的 10-10 等为静态 mock 数据。

### 3.6 分页与排序规范

> **适用范围**：本节仅适用于业务分页列表接口。字典/地图类只读接口（`GET /api/time-slots`、座位图 `GET /rooms/{roomId}/seats`）**不分页、不接收 `page`/`pageSize`/`sort` 参数**，响应结构见 3.10.1 与 3.10.3。

- 列表统一 Query 参数：`page`（默认 1）、`pageSize`（默认 10，最大 100）。
- **越界归一化（所有列表接口一致）**：`page < 1` 或非整数按 1 处理；`pageSize < 1` 按 1、`> 100` 按 100 处理；均不返回错误。请求页超出总页数时仍返回 `code=1`、`data.total` 为实际总条数、`data.rows=[]`（空数组而非报错）。
- 排序参数：`sort`、`order`（`asc`/`desc`，默认 `desc`）。**各资源默认排序字段（均须在数据字典中存在）**：
  - 帖子 `/posts`：`hot`（`likeCount + commentCount` 加权），可切 `createTime`；
  - 资讯 `/news`：`publishTime`；首页热门资讯显式传 `sort=viewCount`；
  - 轮播图 `/banners`：`sort`（升序，`order` 默认 `asc`）；
  - 时段字典 `/time-slots`：固定按 `code` 升序返回（非分页、不接收 `sort`，见 3.10.3）；
  - 其余列表：`createTime`（含 roomCategory/postCategory 等，均须具备该字段，见第八章）；
  - 排序字段必须是该实体实际存在的字段或约定别名（帖子的 `hot` 为唯一约定别名；轮播图的 `sort` 为实体真实字段），否则 HTTP 400 + `code=0`。
- 统一分页响应见 3.1。

### 3.7 核心业务约定

- **预约粒度**：以时段为单位；一个座位"一天 + 一个时段"仅可被**一个有效预约**占用。
- **可预约范围**：含当天在内的连续 7 个自然日（D0~D6），且尚未开始的时段（"开始"以时段字典 `startTime` 为准）。日期超出范围返回 `2005`；时段编码非法、已开始/结束或未完全落在自习室开放区间内返回 `2006`。
- **可用时段校验**：可用时段 = 完全落在 `[openTime, closeTime]` 内的时段，起止边界取自时段字典的 `startTime`/`endTime`（由 `GET /api/time-slots` 下发）；自习室关闭（`roomStatus=0`）或已软删除时不可预约。时段是否已开始/结束一律以 `reserveDate + startTime/endTime` 与**服务器当前时间**比较，前后端均不得硬编码时段起止时间。
- **预约冲突与唯一约束（双维度，均在 DB 层强制）**：
  - **座位维度**生成列 `activeKey`：`CASE WHEN reserveStatus IN (0,4) THEN CONCAT(seatId, '_', reserveDate, '_', timeSlot) ELSE NULL END`，建**唯一索引**，保证"一个座位一个时段仅一个有效预约"；
  - **用户维度**生成列 `userActiveKey`：`CASE WHEN reserveStatus IN (0,4) THEN CONCAT(userId, '_', reserveDate, '_', timeSlot) ELSE NULL END`，建**唯一索引**，保证"一个用户一天一个时段仅一个有效预约"；
  - MySQL 中 NULL 不互斥，故两个唯一索引约束的是**尚未结束的预约**（待使用 `0`、已签到 `4`）；取消/释放/结单后两个键同时变为 NULL，座位时段立即可被再次预约。**已签到(4) 必须继续占位**：否则用户签到后座位图会把正在使用的座位显示为 `available`，破坏"一座位一时段仅一个有效预约"不变量（V2.7 由 `=0` 扩为 `IN (0,4)`）；
  - **冲突判定顺序**：两索引任一命中由 DB 拒绝写入（唯一键异常 1062），应用层捕获后按**索引名**映射——命中 `uk_user_active` → HTTP 200 + `code=2004`；命中 `uk_active` → HTTP 200 + `code=2001`；若两个索引在同一请求同时冲突、DB 仅报其一，则一律先返回 `2004`（用户维度优先）。索引须命名为 `uk_active` / `uk_user_active` 以便区分。不采用"应用层先查后写"的竞态检查；
  - 唯一键以 `seatId` 为准，座位改编号不影响历史预约关联。
  - **生成列表达式变更须重建**：MySQL 不支持原地修改生成列表达式，V2.7 由 `=0` 改为 `IN (0,4)` 时须先删除两个唯一索引与生成列、再按新表达式重建（`GENERATED ALWAYS AS (...) STORED`）并重建索引，重建前清理"同座位同日期同时段存在多条 0/4 记录"的历史脏数据，**迁移窗口内停止预约写入**。
- **状态流转（定时任务驱动，所有状态写入必须 CAS）**：
  - `待使用(0)` → 用户主动取消 → `已取消(2)`；
  - `待使用(0)` → 管理员强制取消（5.4） → `已取消(2)`；
  - `待使用(0)` → 用户被封禁级联取消（5.6） → `已取消(2)`；
  - `待使用(0)` → **用户在签到窗口内到馆签到（V2.7）** → `已签到(4)`（写 `checkinTime`，`activeKey` 值不变、继续占位）；
  - `待使用(0)` → **管理员在 B 端代核销（V2.8，5.4 / B52）** → `已签到(4)`（写 `checkinTime` 与审计 `forceCheckIn`；**时间窗为 `[startTime, endTime]` 闭区间**——不受用户端 30 分钟窗口限制，但**不得早于 `startTime`**，早于返回 `2008`、晚于 `endTime` 返回 `2009`）；
  - `已签到(4)` → 预约时段结束后（当前时间 > `reserveDate + 时段字典 endTime`）定时任务批量 → `已完成(1)`（履约完成，写 `settleTime`）；
  - `待使用(0)` → 预约时段结束后仍未签到 → `已释放(3)`，座位回收（爽约，不写 `settleTime`）。签到窗口在 `startTime + 30 分钟` 即关闭，但**状态不在窗口关闭时立刻变更**：13:30–endTime 之间记录仍为 0，此时调用签到返回 `2009`；直到 `endTime` 由定时任务统一置 3（理由见 6.4）。
  - 上述所有 →2 的成因（用户取消/管理员强退/封禁级联）统一计入看板 `cancelCount`；→3 计入 `releasedCount`；→4 计入 `checkedInCount`。
  - **CAS 防竞态（必须实现，按调用方拆模板）**：
    - **用户取消**（含归属校验）：`UPDATE reservation SET reserveStatus=2 WHERE id=? AND userId=? AND reserveStatus=0`，`userId` 取自 token 载荷，**禁止信任请求参数**。先按 `(id, userId)` 查是否存在，查不到一律返回 `2007`（不区分"不存在"与"他人预约"，防枚举）；查到但非待使用（含已签到）/已过时段返回 `2002`；CAS `affectedRows=0` 返回 `2002`。
    - **用户签到**（含归属校验）：`UPDATE reservation SET reserveStatus=4, checkinTime=NOW() WHERE id=? AND userId=? AND reserveStatus=0`，`userId` 取自 token。判定顺序固定为 **2007 → 幂等 → 2010 → 2008 → 2009 → CAS**：① 先按 `(id, userId)` 查，查不到返回 `2007`；② 已是 `已签到(4)` 视为**幂等成功**（返回 `code=1`，不修改 `checkinTime`）；③ 已取消/已释放/已完成返回 `2010`；④ 当前时间 < `startTime` 返回 `2008`；⑤ 当前时间 > `startTime + 30 分钟` 返回 `2009`；⑥ CAS `affectedRows=0` 时重查一次，仍为 4 则幂等成功，否则 `2010`。签到**不使用 2002**。
    - **管理员代核销**（无归属校验，靠 B 端 token 鉴权）：`UPDATE reservation SET reserveStatus=4, checkinTime=NOW() WHERE id=? AND reserveStatus=0`，**不加 `userId`**。判定顺序固定为 **2002（不存在）→ 幂等(4) → 2002（状态 1/2/3）→ 2008（未到 `startTime`）→ 2009（已过 `endTime`）→ CAS**：① 按 id 查，不存在返回 `2002`；② 已是 `已签到(4)` 视为**幂等成功**（返回 `code=1`，不覆盖 `checkinTime`，与 C32 一致，避免管理员重复点击报错）；③ 状态为 `1/2/3` 返回 `2002`；④ 当前时间 < `reserveDate + startTime` 返回 `2008`；⑤ 当前时间 > `reserveDate + endTime` 返回 `2009`；⑥ CAS `affectedRows=0` 时重查一次，仍为 4 则幂等成功，否则 `2002`。**V2.9 起校验下界**：时段开始前**不得**代核销（用户尚未到场就置为使用中会把座位锁到 `endTime`，形成占座漏洞），故本接口**会返回 2008**。成功后在**同一事务**内写审计 `action=forceCheckIn`。
    - **管理员强制取消 / 定时结单**：`UPDATE reservation SET reserveStatus=<目标状态> WHERE id=? AND reserveStatus=0`（管理员路径已由 B 端 token 鉴权，无需再加 userId）。**管理员强制取消仅作用于 `待使用(0)`，不可强退已签到(4)**；**定时结单须按状态分流为两条**：`UPDATE ... SET reserveStatus=1, settleTime=NOW() WHERE id IN (...) AND reserveStatus=4`（签到后结单）与 `UPDATE ... SET reserveStatus=3 WHERE id IN (...) AND reserveStatus=0`（未签到释放），两者互不重叠；否则趋势图 `type=used` 按 `settleTime` 分组恒为 0。
    - `activeKey`/`userActiveKey` 是**生成列**，随 `reserveStatus` 变化自动变为 NULL，**禁止在 SET 子句中显式赋值**（MySQL ERROR 3105）。`affectedRows=0` 表示记录已被其他流程处理：用户取消返回 `2002`，定时结单按 6.3 先筛出实际待结单集合再更新，未被更新的行不回写、不记日志，**禁止无条件按主键覆盖状态**。
- **取消口径**：仅 `待使用(0)` 且当前时间 < `reserveDate + 时段字典 startTime` 可取消；**已签到(4) 不可取消**（返回 `2002`）——用户已到馆履约，允许取消会造成座位空置却不释放；已取消/已释放/已完成的预约不占用座位时段，也不计入"重复预约"判定（2004）。
- **签到口径**：仅 `待使用(0)` 且当前时间落在 `[reserveDate + startTime, reserveDate + startTime + 30 分钟]`（闭区间）可由本人签到；签到成功后状态为 `已签到(4)`、写 `checkinTime`，座位时段继续占用至时段结束。窗口**只有 30 分钟**，超过即视为爽约，避免「迟到数小时仍签到」变相占座。错误码：早于开始 `2008`、晚于 `startTime + 30 分钟` `2009`、状态不符（1/2/3）`2010`、非本人或不存在 `2007`；**C 端签到链路不得返回 2002**（2002 仅用于取消与 B 端代核销）。签到为**幂等**操作，重复签到返回成功且不覆盖 `checkinTime`（详见 6.4）。**管理员代核销（B52）另有一套口径**：窗口为 `[startTime, endTime]`——上界放宽到时段结束（不受 30 分钟约束），**下界与用户端一致同为 `startTime`**；状态冲突返回 `2002`、未到 `startTime` 返回 `2008`、已过 `endTime` 返回 `2009`（详见 5.4 与 6.4）。
- **预约状态枚举**（`reserveStatus` + `reserveStatusName` 双字段返回）：0 待使用 / 1 已完成 / 2 已取消 / 3 已释放 / **4 已签到**。枚举值不连续，前后端校验须用显式白名单 `[0,1,2,3,4]`，不得用范围推导。
- **各状态在看板中的归属（全枚举覆盖，无遗漏）**：`effectiveCount`（有效预约数）= reserveStatus IN (0,1,4)；`pendingCount` = 0；`checkedInCount`（V2.7 新增）= 4；`completedCount` = 1；`cancelCount`（取消数）= 2；`releasedCount`（释放数）= 3。**五类状态（0/4/1/2/3）互斥且并集为全部预约**，即 `cancelRate = cancelCount / (pendingCount + checkedInCount + completedCount + cancelCount + releasedCount)`；**当分母为 0（系统无任何预约）时 `cancelRate` 固定返回 `0`**，类型为 double、取值 0–1、保留 4 位小数（前端再格式化为百分比）。V2.7 起签到启用，`releasedCount` 与 `checkedInCount` 均可产生；看板可按权限选择性展示，但统计口径必须包含。
- **计数器更新规范（必须原子，禁止读改写）**：`viewCount`/`likeCount`/`commentCount` 一律使用数据库原子表达式 `UPDATE post|news SET col=col+1`（或 `col=col-1`），**严禁**先 SELECT 到内存再 SET 回写（并发会丢更新）。各计数的触发与条件：
  - **viewCount**：以 `INSERT IGNORE INTO viewRecord(visitorId,targetType,targetId,viewDate)` 的结果为条件，**仅当 affectedRows=1（当日首次访问）才执行 viewCount+1**；去重键统一为 `visitorId`（登录用户取 `uid`，未登录取 IP+UA 摘要）。帖子详情与资讯详情同规则。
  - **likeCount**：与 postLike 记录写入在**同一事务**内；`liked=true` → `INSERT IGNORE postLike`，仅 affectedRows=1 才 `likeCount+1`；`liked=false` → `DELETE postLike`，仅 affectedRows=1 才 `likeCount-1`；提交后返回 `{ liked, likeCount }`。
  - **commentCount**：发表评论事务内 `commentCount+1`；管理员删除评论事务内 `commentCount-1`；帖子物理删除随帖子一并移除，无需单独减。该字段为冗余计数，须始终等于该帖现存评论数。

### 3.8 安全与文件上传规范

**认证与安全**

- JWT：C 端 `accessToken` 2 小时 + `refreshToken` 7 天；B 端 `accessToken` 2 小时，过期强制重新登录。
- **JWT 载荷字段**：必须含 `aud`（端类型 `c`/`b`）、`uid`（C 端用户 id）/ `aid`（管理员 id）、`tokenVersion`、`exp`。**禁止用通用 `id` 字段承载身份**，避免管理员与用户 id 空间重叠时身份混淆。后端鉴权先校验 `aud` 与接口所属端一致，不符返回 `403 + code=0`；身份类数据范围一律取 `uid`/`aid`，不取请求参数。
- **唯一双端例外**：`POST /files/upload` 同时接受 `aud=c` 与 `aud=b`，其余接口严格按端隔离。
- 登录响应（对外展示字段）：C 端返回 `{ id, username, name, accessToken, refreshToken }`；B 端返回 `{ id, username, name, adminStatus, pwdChangeRequired, accessToken }`（B 端无 refreshToken）。响应中的 `id` 为展示用；鉴权一律以 token 载荷 `uid`/`aid` 为准。
- **鉴权顺序（必须遵守，决定错误码归属）**：① 验签与有效期校验 → ② 实时查账号状态（用户 `accountStatus=0` → `403+1003`；管理员 `adminStatus=0` → `403+1005`；管理员 `pwdChangeRequired=1` 且访问非改密接口 → `403+1006`）→ ③ 比对 `tokenVersion`（不符 → `401`）。**状态校验一律优先于版本校验**，确保停用/封禁/强制改密返回专属错误码而非笼统 401。管理员被停用时不单独递增版本（状态校验已拦截），避免与版本校验抢先后。
- **令牌版本机制（`tokenVersion`）**：用户表与管理员表均含 `tokenVersion`（初始 0），签发令牌时把当前版本写入 JWT 载荷。本系统按**单活跃会话**设计：以下场景统一递增 `tokenVersion`，使此前签发的所有令牌（含未过期 accessToken）即时失效，客户端须重新登录或原子替换：
  - **退出登录**（`POST /users/logout`）：递增当前用户版本，旧令牌全部失效（无需黑名单表）；
  - **修改密码**（C 端 `/users/change-password`、B 端 `/admin/change-password`）：递增本人版本，全部设备下线；
  - **refreshToken 续期**：校验旧 refreshToken 载荷版本 == 库中版本 → 递增至 N+1 → 签发新 accessToken 与 refreshToken，**两者载荷版本均为 N+1**；该操作使本用户此前所有令牌（含未过期 accessToken）立即失效，客户端须原子替换、禁止并发刷新；
  - **旧 refreshToken 重用**：版本不匹配 → 直接 `401` 要求重新登录（单活跃会话下旧令牌天然失效，不另设"再次递增作废全部"的惩罚逻辑，避免误伤重试）。
- 密码：bcrypt（cost ≥12），自带随机盐，禁止明文/可逆加密。
- **管理员首登强制改密**：admin 表含 `pwdChangeRequired`（初始账号 `admin` 及所有新增管理员置 1，改密成功置 0）。登录响应携带该字段；置 1 时访问除改密外的 B 端接口一律 `403+1006`，前端据此跳改密页；改密成功后置 0 并递增 `tokenVersion`，需重新登录。

**文件上传**

- 类型校验：扩展名 + 文件头 magic number 二次校验，仅 jpg/png；单文件 ≤5MB；单帖配图 ≤9 张，超限 HTTP 400。
- 存储：按 `/uploads/{yyyy}/{MM}/{uuid}.{ext}` 落盘，返回可访问 URL。
- 访问鉴权：公开资源 URL 公开可访问；隐私上传走带签名私有访问。
- 缩略图：**同步**生成，上传接口返回时 `thumbnailUrl` 必须已可访问。

### 3.9 同名 status 按实体区分命名

| 实体 | 字段 | 取值 / 说明 |
| ---- | ---- | ----------- |
| 用户 user | `accountStatus` | 1 正常 / 0 封禁 |
| 管理员 admin | `adminStatus` | 1 启用 / 0 停用 |
| 自习室 room | `roomStatus` | 1 开放 / 0 关闭 |
| 预约 reservation | `reserveStatus` | 0 待使用 / 1 已完成 / 2 已取消 / 3 已释放 / 4 已签到（V2.7 新增，**值不连续**，校验用白名单） |
| 座位 seat（派生） | `seatVisualStatus` | `available` / `selected` / `reserved`；**不落库**，"selected" 为纯前端态 |
| 反馈 feedback | `handleStatus` | 0 未处理 / 1 已处理 |

### 3.10 关键接口请求/响应结构（开发直用）

> 本章定义开发必须明确的请求体与响应 `data` 字段。所有接口外层统一为 `{ code, msg, data }`（见 3.1）；未在本章列出的接口沿用第十章接口清单与对应功能章节描述。失败响应 `data=null`，仅返回 `code`/`msg`。

#### 3.10.1 座位图 `GET /api/rooms/{roomId}/seats`（P0 核心）

- Query 参数：`reserveDate`（YYYY-MM-DD，必填）、`timeSlot`（1/2/3，必填）；`roomId` 走路径。
- 成功响应 `data` 为**对象**（不是数组）：

```json
{
  "roomId": 12,
  "roomName": "第一自习室",
  "reserveDate": "2026-11-22",
  "timeSlot": 1,
  "slotName": "上午",
  "startTime": "08:00",
  "endTime": "12:00",
  "seats": [
    { "id": 101, "seatNo": "A01", "row": 1, "col": 1, "landmark": 1, "seatVisualStatus": "available" },
    { "id": 102, "seatNo": "A02", "row": 1, "col": 2, "landmark": 0, "seatVisualStatus": "reserved" }
  ]
}
```

| 字段 | 说明 |
| ---- | ---- |
| `id` | **即 seatId**，提交预约的唯一合法来源；前端不得用 `seatNo` 代替提交 |
| `seatNo` | 展示用编号（JOIN seat 派生），管理员改号不影响历史预约关联 |
| `row` / `col` | 矩阵行列位置；`landmark` 1 讲台 / 2 入口 / 0 无 |
| `seatVisualStatus` | 后端只返回 `available` / `reserved`；`selected` 纯前端态、不下发 |
| `slotName` / `startTime` / `endTime` | 取自时段字典，供前端展示时段并按 `startTime` 判定取消截止 |
| `seats` | 数组，含该自习室全部**未软删除**座位；已被他人预约的座位仍正常返回并标 `reserved` |

- 参数错误口径见 4.4 表格，不得把"参数错误"渲染成"座位已约满"。

#### 3.10.2 提交预约 `POST /api/reservations`（P0 核心）

- 请求体（JSON）：

```json
{ "roomId": 12, "seatId": 101, "reserveDate": "2026-11-22", "timeSlot": 1 }
```

- 后端须校验 `seatId` 所属自习室与入参 `roomId` 一致，不一致按参数错误处理（HTTP 400 + `code=0`）。
- 成功响应 `data`：

```json
{
  "id": 501,
  "userId": 7,
  "roomId": 12,
  "roomName": "第一自习室",
  "seatId": 101,
  "seatNo": "A01",
  "reserveDate": "2026-11-22",
  "timeSlot": 1,
  "slotName": "上午",
  "reserveStatus": 0,
  "reserveStatusName": "待使用",
  "createTime": "2026-11-21T15:00:00"
}
```

- `id` 为新建预约主键，供前端跳转/定位；`roomName`/`seatNo` 为 JOIN 派生，`slotName`/`reserveStatusName` 为字典派生。

#### 3.10.3 时段字典 `GET /api/time-slots`（公开只读）

- 返回 `data` 为固定 3 条数组（非分页）；前端时段控件、取消截止、结单基准均以此为准：

```json
[
  { "code": 1, "name": "上午", "startTime": "08:00", "endTime": "12:00" },
  { "code": 2, "name": "下午", "startTime": "13:00", "endTime": "17:00" },
  { "code": 3, "name": "晚间", "startTime": "18:00", "endTime": "22:00" }
]
```

#### 3.10.4 其余写接口请求体字段

| 接口 | 请求体 JSON 字段 |
| ---- | ---- |
| `POST /users/register` | `{ "username": "...", "password": "...", "phone": "可选11位" }` |
| `POST /users/login` | `{ "username": "...", "password": "..." }` |
| `POST /users/refresh` | `{ "refreshToken": "..." }`（不携带 accessToken） |
| `POST /users/change-password` | `{ "oldPassword": "...", "newPassword": "..." }` |
| `PUT /users/profile` | `{ "name": "...", "avatar": "URL可选", "phone": "可选" }`（username 不可改） |
| `POST /posts` | `{ "title": "...", "content": "...", "categoryId": 3, "images": ["url1", "url2"] }` |
| `POST /posts/{id}/comments` | `{ "content": "..." }` |
| `POST /feedbacks` | `{ "content": "...", "type": 1, "contact": "可选" }` |
| `POST /reservations/{id}/check-in` | **无请求体**（空 body 或 `{}`；身份取自 token，忽略任何传入的 userId） |
| `PUT /admin/reservations/{id}/check-in` | **无请求体**（空 body 或 `{}`；管理员身份取自 token，操作人写入审计 `forceCheckIn`） |
| `POST /admin/login` | `{ "username": "admin", "password": "..." }` |
| `POST /admin/change-password` | `{ "oldPassword": "...", "newPassword": "..." }` |
| `PUT /admin/admins/{id}` | `{ "name": "...", "adminStatus": 1 }`（目标为本人且 `adminStatus=0` 返回 1007） |

> `images` 为**上传接口返回的 URL 字符串数组（`string[]`）**，不是对象数组；长度 ≤9，每项须为 `POST /files/upload` 返回的可访问 URL。

---

## 四、功能需求 —— 用户端（C端）

### 4.1 首页

| 功能项 | 描述 | 关联接口 | 优先级 |
| ------ | ---- | -------- | ------ |
| 轮播图 | 顶部 Banner 多图轮播，支持跳转链接 | `GET /api/banners` | P0 |
| 公告栏 | 滚动展示最新公告，点击查看详情 | `GET /api/announcements` → `GET /api/announcements/{id}` | P0 |
| 热门资讯 | 阅读量最高的资讯，含标题+阅读量 | `GET /api/news?sort=viewCount&order=desc` | P1 |
| 热门帖子 | 按热度排序的帖子，含标题+评论数 | `GET /api/posts`（默认 hot 排序） | P1 |
| 顶部导航 | 首页/自习室/自习室资讯/交流论坛/反馈中心/公告信息 | — | P0 |

> 热门资讯显式指定 `sort=viewCount`；热门帖子取 `/posts` 默认热度排序前 N 条。均不单独设"热门"标记字段。

### 4.2 登录与注册

| 功能项 | 描述 | 接口 | 关键校验/错误码 |
| ------ | ---- | ---- | --------------- |
| 用户注册 | username(3–20)、password(6–20)、phone(11 位,可选) | `POST /api/users/register` | 1001 |
| 用户登录 | 返回 id/username/name/accessToken/refreshToken | `POST /api/users/login` | 1002 / 1003 |
| 令牌续期 | refreshToken 换发新 token（轮换） | `POST /api/users/refresh` | 失效/重用需重新登录 |
| 退出登录 | 递增 tokenVersion，作废旧令牌（全端下线） | `POST /api/users/logout` | 未登录 401 |
| 修改密码 | 校验旧密码，成功后注销全部 token | `POST /api/users/change-password` | 1004 |
| 个人信息 | 头像、昵称、用户名、手机号、注册时间 | `GET /api/users/profile` | 401 |
| 修改个人信息 | 昵称、头像、手机号（username 不可改） | `PUT /api/users/profile` | 401 |

### 4.3 自习室浏览（对应原型图3）

| 功能项 | 描述 | 接口 | 优先级 |
| ------ | ---- | ---- | ------ |
| 自习室列表 | 卡片展示封面/名称/分类/位置/开放时间区间/座位数，含"新自习室"标签 | `GET /api/rooms` | P0 |
| 名称搜索 | 按 name 模糊搜索 | 同上（`name`） | P1 |
| 分类筛选 | 下拉选项来自分类字典 | `GET /api/room-categories` + `GET /api/rooms?categoryId=` | P1 |
| 分页 | 默认 10 条/页 | 同上（page/pageSize/sort/order） | P2 |

> 列表字段：`id, name, categoryId, categoryName, location, coverImage, openTime, closeTime, totalSeats, roomStatus, createTime`。`roomStatus=0` 或已软删除的自习室卡片"去预约"按钮禁用但可查看详情。

### 4.4 座位预约（核心流程，对应原型图2）

| 功能项 | 描述 | 接口 | 优先级 |
| ------ | ---- | ---- | ------ |
| 自习室详情 | 介绍、位置、开放时间、总座位数 | `GET /api/rooms/{roomId}` | P0 |
| 日期选择 | 含当天连续 7 个自然日 | 查询入参 `reserveDate` | P0 |
| 时段选择 | 选项来自 `GET /api/time-slots`，选择完全落在开放区间内的可用时段（不硬编码起止时间） | 查询入参 `timeSlot` | P0 |
| 座位图渲染 | 矩阵展示座位 `id`(seatId)/`row`/`col`/`seatNo`/`landmark`，返回 `seatVisualStatus`，标注讲台/入口（座位无类型区分）；`data` 结构见 3.10.1 | `GET /api/rooms/{roomId}/seats?reserveDate=&timeSlot=` | P0 |
| 座位状态 | 后端返回 `available`/`reserved`；`selected` 由前端维护 | 同上 | P0 |
| 选座 | 点击可选座位置为"已选"（前端态），提交时使用座位 `id`（seatId） | 前端态 | P0 |
| 确认预约 | 请求体 `{ roomId, seatId, reserveDate, timeSlot }`，成功返回预约 id 等字段（见 3.10.2） | `POST /api/reservations` | P0 |

**确认预约业务失败处理**：`2001` 座位被有效预约占用（刷新座位图）、`2003` 自习室不存在/已关闭、`2004` 同日同时段重复预约、`2005` 日期不合法、`2006` 时段编码非法/已开始/结束或未落在开放区间。

**座位图参数错误口径**（公开接口，与预约判定一致）：

| 场景 | 判定 | 返回 |
| ---- | ---- | ---- |
| 缺 `reserveDate`/`timeSlot`，或 `roomId` 路径格式非法 | 必填/格式校验失败 | HTTP 400 + `code=0`；路径本身不存在按 3.2 返回 404 |
| `roomId` 不存在或已软删除 | 查不到目标自习室 | `200 + 2003` |
| `reserveDate` 超出 D0~D6 | 日期越界 | `200 + 2005` |
| `timeSlot` 不在 1/2/3 | 非法时段编码 | `200 + 2006` |
| 时段已开始/结束，或未完全落在开放区间 | 不可预约 | `200 + 2006`（前端置灰该时段；座位只读展示） |

> 座位图对已被他人预约的座位**正常返回**（`seatVisualStatus=reserved`），不视为错误；仅上表参数/自习室问题才返回错误码。前端不得把参数错误误渲染为"座位已约满"。

> **原型图同步要求**：原型图2 补时段选择控件；日期按钮由 3 天扩为含当天 7 天（图中日期为 mock）。

### 4.5 我的预约（对应原型图6）

| 功能项 | 描述 | 接口 | 优先级 |
| ------ | ---- | ---- | ------ |
| 预约列表 | 自习室/座位号/日期/**时段**/状态/创建时间，按 reserveStatus 筛选（0/1/2/3/4）；座位号由 JOIN 座位表派生 | `GET /api/reservations/my` | P0 |
| 状态标签 | 待使用(0)/已完成(1)/已取消(2)/已释放(3)/**已签到(4)** | 同上 `reserveStatusName` | P0 |
| 到馆签到（V2.7） | 仅**本人**、状态 `待使用(0)`、且当前时间落在 `[reserveDate + startTime, reserveDate + startTime + 30 分钟]` 内可签到；成功后置 `已签到(4)` 并返回更新后的预约对象。**重复签到幂等**：已是 4 再次调用直接返回成功，不改 `checkinTime` | `POST /api/reservations/{id}/check-in` | P0 |
| 签到按钮三态 | ① **未到**：`now < startTime` → 按钮置灰、文案「13:00 开放签到」；② **可签**：窗口内 → 主色「签到」按钮；③ **已过**：`now > startTime + 30 分钟` → 文案「已过签到时间」。**状态已是 4 时不显示任何按钮**，直接展示「已签到」文字（不再提供「去签到」入口）。三态须用**服务端时间**（`serverTime`）与时段字典计算，不得用本机时钟或写死时间 | 同上 | P0 |
| 签到失败 | 未到窗口 `2008`、已过窗口 `2009`、状态不符 `2010`、非本人或不存在 `2007`；前端拦截器直接 toast 后端 `msg`。失败后刷新列表取最新状态 | `2008` / `2009` / `2010` / `2007` | P0 |
| 取消预约 | 仅**本人**的"待使用"预约且当前时间 < `reserveDate + 时段字典 startTime` 可取消；CAS 带 `userId`（取自 token，见 3.7）。**已签到不可取消**（`2002`） | `PUT /api/reservations/{id}/cancel` | P0 |
| 取消失败 | 非待使用（含已签到）/已过取消时点/CAS 受影响行数为 0 → `2002`；预约不存在或属于他人 → `2007`（防枚举，两者同码） | `2002` / `2007` | P0 |

> 取消成功后座位时段立即释放，可被本人或他人重新预约（见 3.7）。原型图6 需补"时段"列与"签到"操作列。列表接口 `GET /api/reservations/my` 的 `userId` 强制取自 token，忽略请求参数（见第二章身份来源规则）。
>
> **签到交互约束**：签到按钮的可用态由前端按「时段字典 + 服务端时钟」实时计算，并与后端校验保持同一判定（避免"按钮可点但返回 2008"）；建议每 30s 重算一次，使 13:00 自动由「未到」切为「可签」、**13:30 自动切为「已过签到时间」并移除按钮**。签到成功后直接以返回对象就地更新该行，无需整表刷新；`reserveStatus=4` 的行只渲染「已签到」文字，不再渲染「去签到」。签到**不加确认弹窗**（区别于取消），避免多一步操作。`2008`/`2009` 的 `msg` 由 Axios 响应拦截器统一 toast，页面不再重复提示。

### 4.6 交流论坛（对应原型图1 热门帖子）

| 功能项 | 描述 | 接口 | 优先级 |
| ------ | ---- | ---- | ------ |
| 帖子列表 | 标题模糊搜、分类筛选、`authorId` 过滤我的帖子、分页；返回当前用户 `liked` 字段 | `GET /api/posts` | P0 |
| 分类选项 | 来自帖子分类字典 | `GET /api/post-categories` | P1 |
| 发布帖子 | 标题(≤100)、正文、分类、配图（≤9 张，先上传） | `POST /api/posts` | P0 |
| 帖子详情 | 正文、作者、点赞/评论数、`liked`；每次有效访问 viewCount +1 | `GET /api/posts/{id}` | P1 |
| 点赞/取消 | 传目标状态，真幂等 | `PUT /api/posts/{id}/like`，Body `{ "liked": true/false }` | P1 |
| 评论列表 | 分页 | `GET /api/posts/{id}/comments` | P1 |
| 发表评论 | 提交评论内容 | `POST /api/posts/{id}/comments` | P1 |
| 我的评论 | 按当前用户过滤 | `GET /api/comments/my` | P2 |
| 图片上传 | jpg/png ≤5MB，同步返回 url + thumbnailUrl | `POST /api/files/upload` | P1 |

> **点赞幂等定义**：`PUT /posts/{id}/like` 为**设置目标状态**（非 toggle）。后端以 `(userId, postId)` 唯一记录为准：`liked=true` 且无记录则新增并 `likeCount+1`；`liked=false` 且有记录则删除并 `likeCount-1`；重复提交同一目标状态不重复计数。返回 `{ liked, likeCount }`。前端根据列表/详情中的 `liked` 决定发送的目标值。
>
> **未登录口径**：帖子列表/详情是公开接口，可不带 token。未登录时派生字段 `liked` **固定返回 `false`**（不返回 null）；点赞接口本身需登录，未登录用户点击点赞时前端先跳转登录页，不发送 like 请求。
>
> 帖子分类字典由管理员在 5.5 维护，用户不可自定义；帖子不存在返回 `3001`。

### 4.7 资讯、公告与反馈

| 功能项 | 描述 | 接口 | 优先级 |
| ------ | ---- | ---- | ------ |
| 资讯列表 | 标题模糊，默认按 publishTime 排序；**仅返回 `publishStatus=1`** | `GET /api/news` | P0 |
| 资讯详情 | 正文、封面、发布时间、阅读量；有效访问 viewCount +1；仅 `publishStatus=1` 可见 | `GET /api/news/{id}` | P0 |
| 公告列表 | **仅返回 `publishStatus=1`**（已发布） | `GET /api/announcements` | P0 |
| 公告详情 | 标题、正文、发布时间；仅 `publishStatus=1` 可见 | `GET /api/announcements/{id}` | P0 |
| 提交反馈 | 内容、类型(1 系统问题/2 环境建议)、联系方式（默认带出手机号，可改） | `POST /api/feedbacks` | P1 |
| 我的反馈 | 查看本人反馈及处理回复 | `GET /api/feedbacks/my` | P1 |

> 资讯/公告详情不存在返回 `4001`。

### 4.8 个人中心

聚合入口：个人信息、修改密码、退出登录、我的预约、我的帖子、我的反馈、我的评论（分别复用 4.2 / 4.5 / 4.6(`authorId`) / 4.7(`feedbacks/my`) / 4.6(`comments/my`) 接口按当前 userId 过滤）。

---

## 五、功能需求 —— 管理后台（B端）

> 以下接口均需管理员 token，前缀 `/api/admin`。

### 5.1 数据看板（对应原型图4）

| 功能项 | 图表 | 接口 | 统计口径 | 优先级 |
| ------ | ---- | ---- | -------- | ------ |
| 顶部统计卡片 | 自习室总数/有效预约数/结单量/资讯总数/帖子总数 | `GET /api/admin/dashboard/stats` | **均为截至查询时刻的存量快照，无时间窗**：`roomCount`（`isDeleted=0`）、`newsCount`/`postCount`（现存记录，物理删除不计）、`effectiveCount`(0+1+4)、`pendingCount`(0，当前 reserveStatus=0 存量)、`checkedInCount`(4，当前在场存量，V2.7 新增)、`completedCount`(1)、`cancelCount`(2)、`releasedCount`(3)、`cancelRate`（见 3.7，分母为 0 返回 0） | P0 |
| 近 7 天预约趋势 | 折线图 | `GET /api/admin/dashboard/trends` | **仅此接口有近 7 天时间窗**（B53/B54 为全量累计、B50/B51 为全库计数，均无时间参数）：`type=create` 按 `createTime`；`type=used` 按 `settleTime`（真实结单时刻）分组统计 reserveStatus=1 记录，运营默认（见下方说明） | P1 |
| 自习室分类分布 | 环形图 | `GET /api/admin/dashboard/room-category` | 按 `categoryId` 分组统计 `isDeleted=0` 的自习室数，**与 `roomCount` 同口径**（含 0 数量分类以保证与分类字典对齐） | P2 |
| 帖子分类分布 | 柱状图 | `GET /api/admin/dashboard/post-category` | 按 `categoryId` 分组统计**现存帖子**数（物理删除不计），与 `postCount` 同口径 | P2 |
| 热门自习室 TOP5 | 横向条形图 | `GET /api/admin/dashboard/hot-rooms` | **累计预约单量**（`COUNT(*)`，**不过滤 reserveStatus**，含已取消/已释放），按 `roomId` 分组倒序取前 5；JOIN 自习室带 `isDeleted=0`（已下线房间不占榜）；并列按 `roomId` 升序稳定排序；**可能少于 5 条或为空数组**（V2.10 新增） | P2 |
| 用户预约时段偏好 | 环形图（中心显示总计） | `GET /api/admin/dashboard/time-slots` | 以时段字典为左表 LEFT JOIN 预约，**恒 3 条**（上午/下午/晚间，无预约 `count=0` 也返回）；起止时刻取字典 `startTime`/`endTime`（`HH:mm`，前端不硬编码）；`count` 口径同热门榜（累计单量，V2.10 新增） | P2 |

> 界面注明："有效预约数 = 待使用 + 已签到 + 已完成（不含已取消、已释放）；结单量 = 已完成（已签到且时段结束自动结单）；取消率 = 已取消 / 全部预约"。五类状态（0/4/1/2/3）互斥且完整覆盖全部预约（见 3.7）。各指标不得混称。
>
> **`type=used` 口径说明**：结单定时任务在 CAS 置 `reserveStatus=1` 的同时写入 `settleTime`（结单发生时刻）。趋势按 `settleTime` 分组才是"每日真实结单量"；不采用 `reserveDate` 分组（那会导致当日数据随时段结单递增、查询时刻不同结果不同）。V2.7 起 `reserveStatus=1` 仅由「已签到 → 时段结束」产生，因此该趋势等价于"每日履约完成量"，爽约量不计入。
>
> **爽约率（V2.7 衍生口径，可选展示）**：`releasedCount / (checkedInCount + completedCount + releasedCount)`，即"未签到释放 / 应到场预约"。其中 `releasedCount` 指**未在 `startTime + 30 分钟` 内签到、于时段结束时被置为已释放**的预约。该值由前端按现有字段派生，后端 `stats` 不单独下发。
>
> **看板存在两套口径，不可互引（V2.10 明确）**：
> - **存量快照**（`stats` 的 `effectiveCount`/`pendingCount`/`checkedInCount`/`completedCount`/`cancelCount`/`releasedCount`）：统计**截至查询时刻**处于该状态的行数，随预约流转而变化，**五类之和恒等于预约表总行数**。
> - **累计单量**（`hot-rooms` / `time-slots` 的 `count`）：统计**历史全部预约**，不过滤状态、只增不减，用于刻画"需求强度"与"用户偏好画像"。
>
> 同一自习室在「有效预约」与「热门榜 count」上的数字**不相等属正常**：前者回答"现在有多少人占着/待使用"，后者回答"历史上被约过多少次"。**运营解读时不得用热门榜数字反推有效预约，也不得用有效预约给热门榜排序**；若只按有效预约统计热门榜，一次换座高峰就会让榜单塌陷，被误读为"这间没人去了"。

### 5.2 自习室管理 + 座位布局管理（对应原型图5）

| 功能项 | 描述 | 接口 | 优先级 |
| ------ | ---- | ---- | ------ |
| 列表 | ID/名称/分类/位置/开放时间区间/座位数/状态/操作，支持筛选+分页 | `GET /api/admin/rooms` | P0 |
| 新增 | name/categoryId/location/openTime/closeTime/description/status 必填；coverImage 选填（走上传接口取 URL） | `POST /api/admin/rooms` | P0 |
| 修改 | 路径参数 id | `PUT /api/admin/rooms/{id}` | P0 |
| 删除 | **软删除**（isDeleted=1），历史预约保留；存在 reserveStatus=0 时禁止（4002） | `DELETE /api/admin/rooms/{id}` | P0 |
| 座位列表 | 含行列/编号/landmark（无座位类型） | `GET /api/admin/rooms/{roomId}/seats` | P0 |
| 批量生成座位 | rows/cols/编号前缀/跳过位/讲台区/入口区 | `POST /api/admin/rooms/{roomId}/seats/generate` | P0 |
| 编辑座位 | 可改编号/行列/landmark（座位无类型字段；seatId 不变，历史预约不受影响） | `PUT /api/admin/seats/{id}` | P1 |
| 删除座位 | 软删除；存在 reserveStatus=0 时禁止（4004） | `DELETE /api/admin/seats/{id}` | P1 |
| 导入座位 | CSV 批量导入 | `POST /api/admin/rooms/{roomId}/seats/import` | P2 |

> **软删除规则**：自习室/座位删除均为逻辑删除；`isDeleted=0` 过滤**仅用于"可选资源查询"**（自习室列表、座位图、新增预约校验）。**展示型 JOIN 不过滤软删**："我的预约"、"预约管理列表"等历史记录在 JOIN seat/room 派生 `seatNo`/`roomName` 时不对关联表加 `isDeleted=0` 条件（用 LEFT JOIN 且不加软删条件，取原值展示），否则软删后历史预约的座位号/自习室名会变 NULL。已完成/已取消的历史预约保留，看板统计含已删除自习室的历史数据。
>
> **软删级联**：软删自习室时须在**同一事务**内级联软删其下所有 `isDeleted=0` 的座位，避免残留"属于已删自习室的有效座位"；座位统计与 B 端座位列表须同时校验 `room.isDeleted=0`。
>
> **删除并发控制**：4002/4004 的"存在未完成预约"检查为应用层判断，软删除本身是 UPDATE、无唯一索引可依赖。删除操作必须在事务内对目标自习室/座位执行 `SELECT ... FOR UPDATE` 加行锁后再检查 `reserveStatus=0`，检查通过方可置 `isDeleted=1`，避免"检查后、删除前"有新预约落入造成脏数据。
>
> **开放时间规则**：`openTime < closeTime` 即为合法（如 07:00、08:30 均可）；可用时段按时段是否完全落在区间内动态判定，不对齐边界时不返回错误，只是该时段不可选。`totalSeats` 由未删除座位条数派生。

### 5.3 自习室分类管理（CRUD）

| 操作 | 接口 | Body | 优先级 |
| ---- | ---- | ---- | ------ |
| 查询 | `GET /api/admin/room-categories` | — | P0 |
| 新增 | `POST /api/admin/room-categories` | `{ "name": "..." }` | P0 |
| 修改 | `PUT /api/admin/room-categories/{id}` | `{ "name": "..." }` | P1 |
| 删除 | `DELETE /api/admin/room-categories/{id}` | 其下仍有自习室时禁止（4003） | P1 |

> 分类 `name` 全表唯一（DB 唯一索引 `uk_name`），新增或修改重名返回 `4007`；帖子分类同规则（见 5.5）。

### 5.4 预约管理

| 功能项 | 描述 | 接口 | 优先级 |
| ------ | ---- | ---- | ------ |
| 列表 | userId/username/roomName/seatNo/timeSlot/reserveDate/reserveStatus（0/1/2/3/4），多条件筛选；seatNo 由 JOIN 派生 | `GET /api/admin/reservations` | P0 |
| 强制取消 | 以管理员 CAS（`WHERE id=? AND reserveStatus=0`，**不加 userId**，见 3.7）对待使用预约强制取消、释放时段并写审计（`action=forceCancelReservation`）；非待使用或受影响行数为 0 返回 2002。列表 `userId` 按筛选参数过滤（B 端可查全部用户） | `PUT /api/admin/reservations/{id}/cancel` | P1 |
| 代核销（V2.8，V2.9 收紧时间窗） | 对**待使用(0)** 预约由管理员代为置为 `已签到(4)` 并写 `checkinTime`，用于用户手机没电、无法登录、验证码收不到等线下突发情况。**时间窗为 `[reserveDate + startTime, reserveDate + endTime]` 闭区间**：上界不受用户端 30 分钟窗口限制（13:30–17:00 之间仍可代签），**下界必须到时段开始**——`now < startTime` 返回 `2008` 未到签到时间、`now > endTime` 返回 `2009`，状态为 1/2/3 返回 `2002`，已是 4 幂等返回成功。写审计 `action=forceCheckIn`（`target` 含自习室/座位/日期时段，便于追溯是谁代签的） | `PUT /api/admin/reservations/{id}/check-in` | P1 |

> **已签到(4) 不可强退**：用户已在场使用座位，强退会造成"座位显示空闲但实际有人占用"。若需清场（如座位损坏），由管理员线下处理后等待时段结束自动结单（`4 → 1`）；本期不提供「管理员强制释放」接口，不得复用强制取消接口。
>
> **代核销 ≠ 强制取消，用途不可互换**：代核销是「人到了但无法自助签到」，核销后座位**继续占用到 `endTime`**，不释放时段；强制取消是「人不来/需立即释放座位」，取消后座位**立即可被他人预约**。管理员须按现场实际情况选择：用户已到场 → 代核销；用户不来 → 强制取消。**代核销不可用于"帮用户提前占座"**——V2.9 起该约束由**服务端强制拦截**：`now < startTime` 一律返回 `2008`，管理端按钮同时置灰，不再依赖运营自觉（用户提前到馆的，等到 `startTime` 再点即可）。
>
> **代核销的边界**：① 只改状态与 `checkinTime`，**不改** `reserveDate`/`timeSlot`/`seatId`；② 不做座位冲突校验（同座位同时段已存在其他 0/4 记录属数据异常，按 2.8 / BR-001 处理并记 error 日志）；③ 成功后该预约在看板计入 `checkedInCount`，时段结束由定时任务按 `4 → 1` 结单；④ 管理端列表筛选 `reserveStatus=4` 可查到代核销记录，与用户自助签到**不区分来源**（区别只在审计日志有无 `forceCheckIn`）。

### 5.5 内容与社区审核

| 模块 | 操作 | 接口 | 优先级 |
| ---- | ---- | ---- | ------ |
| 帖子管理 | 列表 / 删除（写审计 `deleteContent`，级联清理评论/点赞/浏览） | `GET /api/admin/posts`、`DELETE /api/admin/posts/{id}` | P1 |
| 帖子分类管理 | 列表 / 新增 / 修改 / 删除（有帖子引用时禁止 4006；重名 4007；删除写审计 `deleteCategory`） | `GET/POST /api/admin/post-categories`、`PUT/DELETE /api/admin/post-categories/{id}` | P1 |
| 评论管理 | 列表 / 删除（写审计 `deleteContent`，同步 `commentCount-1`） | `GET /api/admin/comments`、`DELETE /api/admin/comments/{id}` | P1 |
| 反馈管理 | 列表 / 处理（handleStatus + reply，写审计 `handleFeedback`） | `GET /api/admin/feedbacks`、`PUT /api/admin/feedbacks/{id}` | P1 |
| 轮播图管理 | 列表 / 新增 / 修改 / 删除（删除写审计 `deleteContent`） | `GET/POST /api/admin/banners`、`PUT/DELETE /api/admin/banners/{id}` | P2 |
| 公告管理 | 列表 / 新建草稿 / 修改 / 发布 / 删除（发布 `publishContent`、删除 `deleteContent` 均写审计） | `GET/POST /api/admin/announcements`、`PUT /api/admin/announcements/{id}`、`PUT /api/admin/announcements/{id}/publish`、`DELETE /api/admin/announcements/{id}` | P2 |
| 资讯管理 | 列表 / 新建草稿 / 修改 / 发布 / 删除（发布 `publishContent`、删除 `deleteContent` 均写审计） | `GET/POST /api/admin/news`、`PUT /api/admin/news/{id}`、`PUT /api/admin/news/{id}/publish`、`DELETE /api/admin/news/{id}` | P2 |

> **内容发布态**：资讯与公告新增时 `publishStatus=0`（草稿），C 端不可见；管理员执行"发布"（`PUT /{id}/publish`）置 `publishStatus=1` 并写入 `publishTime` 后 C 端可见。修改草稿或已发布内容走 `PUT /{id}`；后台列表可查草稿，但需按 `publishStatus` 标注状态。C 端列表/详情只返回 `publishStatus=1`，未发布 ID 视为不存在返回 `4001`。
>
> **内容删除策略**：帖子、资讯、公告、评论、轮播图删除均为**物理删除**（与自习室/座位的软删除区分），删除后记录不再存在，C 端列表自然不返回；因此这些实体不设 `isDeleted` 字段，看板的 `newsCount`/`postCount` 直接统计现存记录数。帖子详情删除后按 ID 访问返回 `3001`，资讯/公告返回 `4001`。
>
> **删除级联**：物理删除帖子时，须在**同一事务**内级联清理其下 comment、postLike、viewRecord（`targetType=post AND targetId=该帖`），外键声明为 `ON DELETE CASCADE` 或应用层按序显式删除，禁止留下孤儿记录。管理员删除评论时事务内将 post.commentCount 减 1（见 3.7）。
>
> **删除审计**：5.5 所有删除/处理接口均须写审计——帖子/评论/轮播图/资讯/公告删除用 `action=deleteContent`，两个分类删除用 `deleteCategory`，反馈处理用 `handleFeedback`（见 5.6 action 表）。

### 5.6 用户、管理员与审计

| 功能项 | 描述 | 接口 | 优先级 |
| ------ | ---- | ---- | ------ |
| 管理员登录 | 下发 token，初始账号首登强制改密 | `POST /api/admin/login` | P0 |
| 管理员改密 | 修改当前管理员密码 | `POST /api/admin/change-password` | P1 |
| 管理员管理 | 列表/新增/修改/启停（**无删除接口**，以停用替代并保留审计关联）；停用自己返回 `200 + 1007`；新增管理员 username 重名返回 `1008`、`pwdChangeRequired=1` 首登强制改密；停用后其 token 立即失效，调用 B 端接口返回 `403 + 1005` | `GET/POST /api/admin/admins`、`PUT /api/admin/admins/{id}` | P1 |
| 用户列表 | name 模糊 + accountStatus 筛选 + 分页 | `GET /api/admin/users` | P0 |
| 封禁/解封 | accountStatus（1/0），写审计（`action=banUser`/`unbanUser`）。**封禁时**须在同一事务内批量 CAS 取消该用户所有 `reserveStatus=0` 的预约（`UPDATE ... SET reserveStatus=2 WHERE userId=? AND reserveStatus=0`，生成列自动释放），避免占座浪费；**已签到(4) 不参与级联取消**（用户可能已在场使用，强退会导致座位显示空闲但实际有人占用，由时段结束自然由 `4 → 1` 结单）；解封不恢复已取消预约 | `PUT /api/admin/users/{id}/status` | P1 |
| 审计日志 | 敏感操作留痕：操作人 ID+名称、动作(`action`+`actionName`)、目标(`target`)、时间、IP | `GET /api/admin/audit-logs` | P1 |

> **审计日志字段约定**：`action` 为英文 camelCase 枚举字符串（见下表），后端同时返回中文 `actionName` 供前端直接展示，前端不维护码表；`target` 为 JSON 字符串 `{"type":"reservation","id":501,"name":"第一自习室 / A01 / 2026-11-22 上午"}`，前端解析后展示对象类型与名称。
>
> | action | 含义 | action | 含义 |
> | ------ | ---- | ------ | ---- |
> | `login` | 管理员登录 | `changePassword` | 修改密码 |
> | `forceCancelReservation` | 强制取消预约 | `banUser` / `unbanUser` | 封禁 / 解封用户 |
> | `createAdmin` | 新增管理员 | `updateAdmin` | 修改 / 启停管理员 |
> | `createRoom` / `updateRoom` / `deleteRoom` | 自习室增 / 改 / 删 | `generateSeats` / `updateSeat` / `deleteSeat` | 座位生成 / 编辑 / 删除 |
> | `createCategory` / `updateCategory` / `deleteCategory` | 分类增 / 改 / 删 | `publishContent` | 资讯/公告发布 |
> | `deleteContent` | 帖子/评论/轮播图/资讯/公告删除 | `handleFeedback` | 处理反馈 |
> | `forceCheckIn` | **强制代核销**（管理员代签到，V2.8 新增，B52 专用） | — | 新增操作按同一 camelCase 规则续加 |

---

## 六、核心业务流程

### 6.1 用户预约流程

```
登录 → 浏览自习室(GET /api/rooms) → 选日期(D0~D6)+可用时段
  → 座位图(GET /api/rooms/{roomId}/seats?reserveDate=&timeSlot=)
  → 点击选座（前端 selected 态）
  → 确认预约(POST /api/reservations: roomId/seatId/reserveDate/timeSlot)
        ├─ 成功 → reserveStatus=0，activeKey 与 userActiveKey 同时占位
        ├─ 2004 用户同日同时段已有预约 → 提示（优先于 2001）
        ├─ 2001 座位被有效预约占用 → 刷新座位图重试
        └─ 2005/2006 日期或时段不可约 → 换日期/时段
  → 到馆使用 → 时段开始后 **30 分钟内**到馆签到（见 6.4，超时视为爽约） → 时段结束由定时任务按状态分流（见 6.3）
```

### 6.2 取消预约流程

```
我的预约(GET /api/reservations/my)
  → 本人 reserveStatus=0 记录 → 取消(PUT /api/reservations/{id}/cancel，userId 取自 token)
        ├─ 成功 → CAS 更新（WHERE id=? AND userId=? AND reserveStatus=0）置 reserveStatus=2，两个生成列随状态变更自动置 NULL，座位时段立即释放
        ├─ 2007 → 预约不存在或属于他人（防枚举，两者同码）
        └─ 2002 → 非待使用（含已签到 4）/ 当前时间 ≥ reserveDate + 时段字典 startTime / CAS 受影响行数为 0
```

### 6.3 状态自动结单流程

```
定时任务（每时段末 + 每日兜底）
  → 扫描「时段已结束」（当前时间 > reserveDate + 时段字典 endTime）的两个集合：
       ① 已签到待结单：reserveStatus=4
       ② 未签到待释放：reserveStatus=0
  → 各自先 SELECT id ... WHERE id IN (...) AND reserveStatus=<4 或 0> 复核，得到实际可更新集合
  → 按集合分别 CAS 批量更新：
       ① UPDATE reservation SET reserveStatus=1, settleTime=当前时刻 WHERE id IN (...) AND reserveStatus=4   // 履约完成
       ② UPDATE reservation SET reserveStatus=3 WHERE id IN (...) AND reserveStatus=0                        // 爽约释放，不写 settleTime
  → 两个生成列随状态变更自动置 NULL，座位时段释放；仅对实际更新的 id 记结单/释放日志
  → 查询阶段被筛掉的 id（已被取消、强退，或复核时状态已变）跳过，不回写、不记日志；必要时按 id 复查 reserveStatus 二次确认
```

> **为什么分两条而不是一条**：V2.7 起「已完成」代表**已签到且时段结束**（真实履约），「已释放」代表**未签到**（爽约）。若仍用一条 `WHERE reserveStatus=0` 统一置 1，会把爽约也记成履约，`settleTime` 与看板 `completedCount`/`releasedCount` 全部失真。两条 SQL 的条件互斥（4 与 0），不存在同一行被更新两次。

### 6.4 到馆签到（核销）流程（V2.7 新增）

```
我的预约(GET /api/reservations/my) → 本人 reserveStatus=0 记录
  → 前端按「时段字典 + 服务端时间」计算按钮三态：
        ├─ now < reserveDate + startTime            → 置灰，文案「HH:mm 开放签到」
        ├─ startTime ≤ now ≤ startTime + 30 分钟     → 可点「签到」
        ├─ now > reserveDate + startTime + 30 分钟   → 文案「已过签到时间」，不渲染按钮
        └─ reserveStatus=4                          → 只显示「已签到」文字，无按钮
  → 点击签到(POST /api/reservations/{id}/check-in，无 body，userId 取自 token)
        ├─ 成功 → CAS（WHERE id=? AND userId=? AND reserveStatus=0）置 reserveStatus=4、checkinTime=NOW()；
        │          activeKey 值不变，座位继续占用至时段结束
        ├─ 已是已签到(4) → 幂等成功（code=1，不覆盖 checkinTime），用于双击/网络重试
        ├─ 2007 → 预约不存在或属于他人（防枚举，两者同码）
        ├─ 2010 → 状态为已取消(2) / 已释放(3) / 已完成(1)，不可签到
        ├─ 2008 → 未到签到时间（now < reserveDate + startTime）
        └─ 2009 → 已过签到时间（now > reserveDate + startTime + 30 分钟）
  → 时段结束 → 定时任务按 6.3 分流：已签到 → 已完成(1)；未签到 → 已释放(3)
  → 用户无法自助签到（手机没电/损坏、收不到验证码）→ 管理员在 B 端「预约管理」代核销
       (PUT /api/admin/reservations/{id}/check-in，无 body，adminId 取自 token)
        ├─ 成功 → 同一套 CAS（WHERE id=? AND reserveStatus=0，不加 userId）置 4、写 checkinTime，
        │          并写审计 action=forceCheckIn；不受 30 分钟窗口限制，但须落在 [startTime, endTime] 内
        ├─ 已是已签到(4) → 幂等成功（code=1，不覆盖 checkinTime）
        ├─ 2002 → 不存在 / 已完成(1) / 已取消(2) / 已释放(3)
        ├─ 2008 → 未到签到时间（now < reserveDate + startTime），时段尚未开始不得代签
        └─ 2009 → 已过时段结束时间（now > reserveDate + endTime），不再允许补签
```

> **管理员代核销（B52，V2.8 新增，V2.9 收紧时间窗）**：
>
> - **触发场景**：用户已到馆但无法自助签到——手机没电/损坏、忘记密码、短信验证码收不到、现场无网络。管理员核实身份（学号/姓名 + 座位号）后操作。
> - **时间边界**：窗口为 **`[reserveDate + startTime, reserveDate + endTime]` 闭区间**。**上界**比用户端宽（不受 30 分钟限制，13:30–17:00 之间仍可代签），因为到馆事实可由管理员现场核实；**下界与用户端一致，同为 `startTime`**——`now < startTime` 返回 `2008`，`now > endTime` 返回 `2009`。**早于时段开始一律拒绝**：用户尚未到场就置为「使用中」，等于用一次点击把座位锁到 `endTime`，正是防占座要堵的漏洞，且与「代为核实到场」的语义直接冲突。用户提前到馆的，等 `startTime` 到了再点即可（通常只差几分钟）。
> - **状态边界**：仅 `待使用(0)`；已是 `已签到(4)` 幂等返回成功（`code=1`，不覆盖 `checkinTime`）；`已完成(1)/已取消(2)/已释放(3)` 返回 `2002`。
> - **与自助签到的差异**：仅三点——① 无 `userId` 归属校验（由 B 端 token 鉴权 + 审计追溯操作人）；② 上界放宽到 `endTime`（自助为 `startTime + 30min`）；③ 写审计 `forceCheckIn`。其余完全一致：下界同为 `startTime`、CAS 置 4、写 `checkinTime`、`activeKey` 不变继续占位、`endTime` 后由 `4 → 1` 结单、计入 `checkedInCount`。
> - **不做的事**：不改座位/日期/时段、不释放座位、不做座位冲突校验。用途不可与强制取消互换（用户已到场 → 代核销；用户不来 → 强制取消，见 5.4）。
> - **防滥用**：时间下界由服务端强制校验（`2008`），不再依赖运营自觉；事后代核销记录可在管理端按 `reserveStatus=4` + 审计 `forceCheckIn` 复查，异常操作由管理流程追责（系统无 GPS/二维码核销）。
>
> **自助签到不写审计**：C32 为用户自助操作，审计日志仅覆盖 B 端管理员敏感操作（见 5.6 action 表），故 C32 不写 `auditLog`、不新增 action。**管理员代核销写 `forceCheckIn`**（与 `forceCancelReservation` 同属管理端强制动作），须可追溯操作人、时间与目标。
>
> **签到窗口为何只有 30 分钟**：窗口若开到时段结束（如下午场到 17:00），用户 13:00 未到、16:50 才签到也能「履约」，等于用一次点击白占半个下午，防占座形同虚设。因此窗口固定为 `[startTime, startTime + 30min]`，13:30 后一律 `2009`，并在 `endTime` 由定时任务置为已释放（爽约）。30 分钟足以覆盖排队、找座、电梯等正常迟到，又不给长期占座留空间。
>
> **窗口关闭后状态为何不立刻变 3**：13:30 只是关闭签到入口，记录仍为 `待使用(0)` 直到 `endTime`。这样做有两个原因——① 13:30–endTime 之间调用签到能稳定返回 `2009`（否则会变成状态冲突 `2010`，与「已过签到时间」的语义不符）；② 该时段已开始、系统禁止再预约（2006），提前置 3 不会产生可再售座位，只会让看板提前计数。若后续要求「一过 13:30 就释放」，须同时把 6.3 的 ② 扫描条件由 `endTime` 改为 `startTime + 30 分钟`，并接受此后签到统一返回 `2010`。
>
> **幂等与并发**：双击、超时重试、前端重放都可能对同一 id 连发多次。已签到(4) 再次调用**必须**返回成功（`code=1`）、不改 `checkinTime`，不得返回 500 或唯一键错误；CAS `affectedRows=0` 时重查一次，仍是 4 即按幂等成功处理。签到是 `0→4` 原地更新，`activeKey` 值不变，不会触发 1062。管理员代核销同此口径（重复点击不报错）。

### 6.5 管理员运营流程

```
登录 → 数据看板(有效预约/结单量/取消率) → 自习室 + 座位布局维护
  → 预约管理强制取消 / 代核销（用户无法自助签到时） → 内容审核(帖子/分类/评论/反馈)
  → 门户运营(轮播图/公告/资讯) → 用户封禁/管理员维护
  → 审计日志留痕
```

---

## 七、业务规则

| 编号 | 规则 | 对应错误码/HTTP |
| ---- | ---- | --------------- |
| BR-001 | 预约以时段为粒度，`activeKey`（座位维度）与 `userActiveKey`（用户维度）唯一索引仅约束 `reserveStatus IN (0,4)`（待使用 + 已签到），历史记录不占位；已签到仍继续占位至时段结束 | 2001 |
| BR-002 | 同一用户同日同时段不可有**进行中预约**(0/4)，由 `userActiveKey` 唯一索引强制；已签到(4) 同样占位，已取消/已释放/已完成记录可重新预约；与座位维度冲突时优先返回本码 | 2004 |
| BR-003 | 仅**本人**"待使用(0)"且未到时段开始时间可由用户取消（CAS 带 userId，取自 token）；**已签到(4) 不可取消**；预约不存在或属于他人返回 2007 | 2002 / 2007 |
| BR-004 | 预约日期限含当天在内连续 7 个自然日（D0~D6） | 2005 |
| BR-005 | `roomStatus=0` 或已软删除的自习室不可预约 | 2003 |
| BR-006 | 管理员可强制取消**待使用(0)**预约并释放时段，写审计；非待使用（含已签到 4）返回 2002 | 2002 |
| BR-007 | 自习室分类、帖子分类由管理员维护；时段字典固定不开放编辑 | — |
| BR-008 | 封禁账号登录返回 200+1003，已登录调用返回 403+1003 | 1003 / 403 |
| BR-009 | 普通用户越权调 B 端接口返回 403 + `code=0`；已停用管理员调用返回 403 + `code=1005` | 0 / 1005 |
| BR-010 | Token 缺失/无效/过期要求重新登录；旧 refreshToken 重用直接 401、**不额外递增版本**（单活跃会话，见 BR-023） | HTTP 401 |
| BR-011 | 时段结束定时任务按状态分流：已签到(4) 置为已完成(1) 并写 settleTime；未签到(0) 置为已释放(3) 且不写 settleTime | — |
| BR-012 | 已开始/结束的时段，或未完全落在开放区间内的时段不可预约 | 2006 |
| BR-013 | 存在未完成预约（`reserveStatus IN (0,4)`）的自习室/座位禁止删除；历史预约允许软删除 | 4002 / 4004 |
| BR-014 | 其下仍有自习室的分类禁止删除（4003）；仍有帖子的帖子分类禁止删除（4006） | 4003 / 4006 |
| BR-015 | 点赞以 `PUT` + 目标状态实现真幂等，重复提交同一状态不重复计数 | — |
| BR-016 | 管理员敏感操作（封禁/强制取消/删除/改密/管理员变动）强制写审计 | — |
| BR-017 | 预约通过 `seatId` 关联座位；`seatNo` 不冗余存储，由 JOIN 派生，改编号不影响关联 | — |
| BR-018 | 可用时段 = 完全落在 `[openTime, closeTime]` 内的时段；开放时间只需 start < end | 2006 |
| BR-019 | 单帖配图 ≤9 张、单图 ≤5MB，缩略图同步生成 | HTTP 400 |
| BR-020 | 帖子/资讯详情按 `(visitorId, targetType, targetId, viewDate)` 唯一键去重；`visitorId` = 登录用户 `uid` / 未登录 IP+UA 摘要；仅首次插入（`INSERT IGNORE` affectedRows=1）才 `viewCount+1` | — |
| BR-021 | 业务资源 ID 不存在返回 HTTP 200 + 业务码（3001/4001），仅路由不存在返回 404 | 3001 / 4001 / 404 |
| BR-022 | 资讯/公告新增为草稿（publishStatus=0），C 端不可见；发布后置 1 并写 publishTime；未发布 ID 对 C 端返回 4001 | 4001 |
| BR-023 | 改密/登出/refresh 续期均递增 tokenVersion 使旧令牌失效（单活跃会话）；旧 refreshToken 重用直接 401 不额外递增；鉴权时状态校验优先于版本校验；管理员新增账号首登强制改密（pwdChangeRequired=1）返回 1006，停用返回 1005 | 401 / 1005 / 1006 |
| BR-024 | 删除自习室/座位须在事务内加行锁后检查 reserveStatus=0，通过方可软删除 | 4002 / 4004 |
| BR-025 | 座位图参数口径与预约一致：缺失/格式错 → HTTP 400；自习室不存在 → 2003；日期越界 → 2005；时段非法/不可约 → 2006；已预约座位正常返回并标 `reserved` | 400 / 2003 / 2005 / 2006 |
| BR-026 | 取消/强制取消/定时结单一律使用 `WHERE reserveStatus=0` 的 CAS 更新，受影响行数为 0 视为已被其他流程处理（取消返 2002、结单跳过），禁止无条件按主键覆盖 | 2002 |
| BR-027 | 自习室分类/帖子分类 `name` 全表唯一（DB 唯一索引），重名返回 4007；管理员不得停用自己，返回 1007（以停用替代删除，无管理员删除接口） | 4007 / 1007 |
| BR-028 | 时段起止时间一律取自 `GET /api/time-slots` 下发的时段字典：开始时刻用于取消截止，结束时刻用于结单，前后端不得硬编码 | 2002 / 2006 |
| BR-029 | 用户取消预约须校验归属（CAS `AND userId=?`，取自 token）；预约不存在或属于他人统一返回 2007 防枚举；管理员强制取消与定时结单不加 userId | 2007 |
| BR-030 | 历史预约展示型 JOIN（我的预约/预约管理）不对 seat/room 施加 `isDeleted=0`；软删自习室须同事务级联软删其座位 | — |
| BR-031 | 物理删除帖子须同事务级联清理 comment/postLike/viewRecord；删除评论同步 `commentCount-1`；禁止孤儿记录 | — |
| BR-032 | user.username/admin.username 唯一（1001/1008）；所有 `/my` 与 `/users/profile` 的 userId 强制取自 token，忽略请求参数 | 1001 / 1008 |
| BR-033 | JWT 载荷含 `aud`(c/b) 与 `uid`/`aid`，跨端调用返回 403+0；`POST /files/upload` 为唯一双端例外 | 403 / 0 |
| BR-034 | 计数一律原子更新 `SET col=col±1`；viewCount 以 `INSERT IGNORE viewRecord` 成功为条件，likeCount 与 postLike 写同事务，commentCount 随评论增删 | — |
| BR-035 | 5.5 删除/处理接口均写审计（deleteContent/deleteCategory/handleFeedback）；封禁用户时同事务批量 CAS 取消其待使用预约 | — |
| BR-036 | 看板卡片为查询时刻存量快照（无时间窗）；`cancelRate` 分母为 0 返回 0；趋势 `type=used` 按 `settleTime` 分组；分类分布与 roomCount/postCount 同口径；**热门自习室 TOP5 与时段偏好为累计单量（全状态，含已取消/已释放），与 `effectiveCount` 等存量口径分离、不可互引（V2.10）** | — |
| BR-037 | 签到窗口为 `[reserveDate + startTime, reserveDate + startTime + 30 分钟]` 闭区间（两端当刻可签，13:00:00–13:30:00）；早于开始返回 2008，晚于 `startTime + 30 分钟` 返回 2009；30 分钟为系统常量，时点一律取自时段字典并对照服务器时间，前后端不得硬编码 | 2008 / 2009 |
| BR-038 | 签到仅本人待使用(0)可执行，CAS `WHERE id=? AND userId=? AND reserveStatus=0` 置 4 并写 `checkinTime`；重复签到为幂等成功（`code=1`，不覆盖 `checkinTime`）；状态不符（1/2/3）返回 2010、非本人/不存在返回 2007；**签到链路不得返回 2002** | 2010 / 2007 |
| BR-039 | 已签到(4) 继续占用座位时段（`activeKey` 非空），且**不可取消、不可被管理员强退、不参与封禁级联**；时段结束由定时任务置为已完成(1)，座位随生成列置空而释放。已签到来源（自助 C32 / 代核销 B52）不影响上述规则 | 2002 |
| BR-040 | 2002 与 2010 职责分离：2002 用于「取消」与「管理员代核销」的状态冲突，2010 仅用于「C 端自助签到」的状态冲突；**C32 不得返回 2002，B52 不得返回 2010**，前端按 code 区分文案与后续动作 | 2002 / 2010 |
| BR-041 | **管理员代核销（B52）**：仅对 `待使用(0)` 有效；时间窗为 `[reserveDate + startTime, reserveDate + endTime]` 闭区间——**上界**不受 30 分钟签到窗口限制，**下界**与用户端一致同为 `startTime`，**不得早于时段开始**；状态 1/2/3 返回 2002、`now < startTime` 返回 2008、过 `endTime` 返回 2009、已是 4 幂等成功（不改 `checkinTime`）；成功写 `checkinTime`、置 4 并写审计 `forceCheckIn`；**不改座位/日期/时段、不释放座位、不做座位冲突校验**；用途不可与强制取消互换 | 2002 / 2008 / 2009 |

---

## 八、数据字典（核心实体）

| 实体 | 关键字段 |
| ---- | -------- |
| 用户 user | id, username(**唯一索引 uk_username**，注册重名 1001), password(bcrypt), name, phone, avatar, accountStatus(1/0), tokenVersion(int，初始 0), createTime |
| 管理员 admin | id, username(**唯一索引 uk_username**，重名 1008), password(bcrypt), name, adminStatus(1 启用/0 停用), pwdChangeRequired(0/1，新增账号置 1), tokenVersion(int，初始 0), createTime |
| 时段字典 timeSlotDictionary | id, code(1/2/3 唯一), name(上午/下午/晚间), startTime(HH:mm), endTime(HH:mm)；系统内置 3 条、后台不可编辑，C 端 `GET /api/time-slots` 只读下发 |
| 自习室分类 roomCategory | id, name(**唯一索引 uk_name**,重名 4007), createTime |
| 自习室 room | id, name, categoryId, location, coverImage(封面 URL，选填), openTime, closeTime, description, totalSeats(由未删除座位派生), roomStatus(1/0), isDeleted(0/1), createTime |
| 座位 seat | id, roomId, seatNo(如 A01), row, col, landmark(1 讲台/2 入口/0 无), isDeleted(0/1)；座位无类型区分（原型图仅可选/已选/已预约三态），不设 type 字段 |
| 预约 reservation | id, userId, roomId, **seatId**(FK), reserveDate, timeSlot(1/2/3), reserveStatus(0/1/2/3/4), **activeKey**(座位维度生成列，`reserveStatus IN (0,4)` 时非空)、**userActiveKey**(用户维度生成列，同上，见 3.7), **checkinTime**(签到时刻，datetime，可空，签到写一次，仅 4/1 有值；**用户自助签到 C32 与管理员代核销 B52 均写此字段，不区分来源**，来源差异见审计日志；V2.7 新增), settleTime(结单时刻，可空，仅 reserveStatus=1 有值，供趋势图分组), createTime；**无 seatNo 字段，展示时 JOIN seat（不过滤软删）**；`checkinTime` 与 `settleTime` 均为普通字段，不得放入生成列 |
| 帖子点赞 postLike | id, postId, userId, createTime；唯一键(postId,userId)；FK(postId)→post `ON DELETE CASCADE` |
| 帖子 post | id, title(≤100), content, categoryId, authorId, images[](≤9), viewCount, likeCount, commentCount, createTime；`liked` 为按当前用户派生的返回字段 |
| 评论 comment | id, postId, content, authorId, createTime；FK(postId)→post `ON DELETE CASCADE` |
| 浏览记录 viewRecord | id, visitorId(用户 id 或 IP+UA 摘要), targetType(post/news), targetId, viewDate, createTime；唯一键(visitorId,targetType,targetId,viewDate)；帖子删除时按 `(targetType=post,targetId)` 级联清理 |
| 反馈 feedback | id, userId, content, type(1/2), contact, handleStatus(0/1), reply, createTime |
| 公告 announcement | id, title, content, publishStatus(0 草稿/1 已发布), publishTime, createTime |
| 资讯 news | id, title, content, coverImage, publishStatus(0 草稿/1 已发布), publishTime, viewCount, createTime |
| 轮播图 banner | id, imageUrl, linkUrl, sort(轮播顺序，默认升序), createTime |
| 帖子分类 postCategory | id, name(**唯一索引 uk_name**,重名 4007), createTime |
| 审计日志 auditLog | id, adminId, adminName, action(camelCase 枚举，见 5.6 表), actionName(中文，派生返回), target(JSON 字符串 `{type,id,name}`), ip, createTime |

---

## 九、非功能需求

| 类别 | 要求 |
| ---- | ---- |
| 性能 | 页面加载 ≤2s；座位图渲染 ≤1s；并发预约通过 `activeKey` 唯一索引保证不超卖 |
| 安全 | JWT（accessToken 2h + refreshToken 7d，轮换）；B 端角色校验（403）；bcrypt；封禁拦截；magic number 校验；敏感操作强制审计 |
| 一致性 | 状态枚举、错误码、时段字典（经 `GET /api/time-slots` 下发）、字段名（3.9）、关键接口请求/响应结构（3.10）、计数原子更新与看板口径（3.7/5.1）前后端严格对齐本文档；错误码变更须登记变更表 |
| 兼容性 | C 端支持主流浏览器及移动端 H5；B 端支持主流 PC 浏览器 |
| 可用性 | 业务失败均有可读 msg；分页统一嵌在 `data`；403 按 code 分四种分支处理（0/1003/1005/1006） |
| 可观测性 | 结单定时任务、文件上传、登录失败、refresh 异常、预约冲突记录运行日志 |

---

## 十、接口清单汇总

### C端（`/api`）

| 模块 | 方法 | 路径 | 鉴权 | 说明 |
| ---- | ---- | ---- | ---- | ---- |
| 账户 | POST | /users/register | 公开 | 注册 |
| 账户 | POST | /users/login | 公开 | 登录，返回双 token |
| 账户 | POST | /users/refresh | 公开 | 续期（轮换） |
| 账户 | POST | /users/logout | 用户 | 退出登录 |
| 账户 | POST | /users/change-password | 用户 | 修改密码 |
| 账户 | GET/PUT | /users/profile | 用户 | 查看 / 修改个人信息 |
| 门户 | GET | /banners | 公开 | 轮播图列表 |
| 门户 | GET | /time-slots | 公开 | 时段字典（1/2/3 + 起止时间，前端不硬编码） |
| 门户 | GET | /room-categories | 公开 | 自习室分类字典 |
| 门户 | GET | /post-categories | 公开 | 帖子分类字典 |
| 预约 | GET | /rooms | 公开 | 自习室列表 |
| 预约 | GET | /rooms/{roomId} | 公开 | 自习室详情 |
| 预约 | GET | /rooms/{roomId}/seats | 公开 | 座位图（reserveDate + timeSlot） |
| 预约 | POST | /reservations | 用户 | 提交预约（seatId） |
| 预约 | GET | /reservations/my | 用户 | 我的预约 |
| 预约 | PUT | /reservations/{id}/cancel | 用户 | 取消预约（仅本人，userId 取自 token；他人/不存在 2007） |
| 预约 | POST | /reservations/{id}/check-in | 用户 | 到馆签到（仅本人；未到 2008 / 已过 2009 / 状态不符 2010；重复签到幂等） |
| 社区 | GET | /announcements | 公开 | 公告列表 |
| 社区 | GET | /announcements/{id} | 公开 | 公告详情 |
| 社区 | GET | /news | 公开 | 资讯列表 |
| 社区 | GET | /news/{id} | 公开 | 资讯详情 |
| 社区 | GET | /posts | 公开 | 帖子列表（含 authorId） |
| 社区 | POST | /posts | 用户 | 发帖 |
| 社区 | GET | /posts/{id} | 公开 | 帖子详情 |
| 社区 | PUT | /posts/{id}/like | 用户 | 设置点赞状态（幂等） |
| 社区 | GET | /posts/{id}/comments | 公开 | 评论列表 |
| 社区 | POST | /posts/{id}/comments | 用户 | 发表评论 |
| 社区 | GET | /comments/my | 用户 | 我的评论 |
| 社区 | POST | /feedbacks | 用户 | 提交反馈 |
| 社区 | GET | /feedbacks/my | 用户 | 我的反馈 |
| 文件 | POST | /files/upload | 用户/管理员 | 文件上传（同步缩略图，B 端封面亦用此接口） |

### B端（`/api/admin`，全部需管理员 token）

| 模块 | 方法 | 路径 | 说明 |
| ---- | ---- | ---- | ---- |
| 登录 | POST | /admin/login | 登录（首登改密） |
| 登录 | POST | /admin/change-password | 改密 |
| 用户 | GET | /admin/users | 用户列表 |
| 用户 | PUT | /admin/users/{id}/status | 封禁/解封（写审计；封禁级联取消其待使用预约） |
| 管理员 | GET/POST | /admin/admins | 列表 / 新增 |
| 管理员 | PUT | /admin/admins/{id} | 修改 / 启停 |
| 审计 | GET | /admin/audit-logs | 审计日志 |
| 分类 | GET/POST | /admin/room-categories | 列表 / 新增 |
| 分类 | PUT | /admin/room-categories/{id} | 修改 |
| 分类 | DELETE | /admin/room-categories/{id} | 删除（4003） |
| 自习室 | GET/POST | /admin/rooms | 列表 / 新增 |
| 自习室 | PUT | /admin/rooms/{id} | 修改 |
| 自习室 | DELETE | /admin/rooms/{id} | 软删除（4002） |
| 座位 | GET | /admin/rooms/{roomId}/seats | 座位列表 |
| 座位 | POST | /admin/rooms/{roomId}/seats/generate | 批量生成 |
| 座位 | POST | /admin/rooms/{roomId}/seats/import | 导入 |
| 座位 | PUT | /admin/seats/{id} | 编辑 |
| 座位 | DELETE | /admin/seats/{id} | 软删除（4004） |
| 预约 | GET | /admin/reservations | 预约列表 |
| 预约 | PUT | /admin/reservations/{id}/cancel | 强制取消（写审计） |
| 预约 | PUT | /admin/reservations/{id}/check-in | 代核销（写审计 forceCheckIn；窗口 [startTime, endTime]，未到 2008 / 已过 2009，B52） |
| 帖子 | GET | /admin/posts | 列表 |
| 帖子 | DELETE | /admin/posts/{id} | 删除 |
| 帖子分类 | GET/POST | /admin/post-categories | 列表 / 新增 |
| 帖子分类 | PUT | /admin/post-categories/{id} | 修改 |
| 帖子分类 | DELETE | /admin/post-categories/{id} | 删除（4006） |
| 评论 | GET | /admin/comments | 列表 |
| 评论 | DELETE | /admin/comments/{id} | 删除 |
| 反馈 | GET | /admin/feedbacks | 列表 |
| 反馈 | PUT | /admin/feedbacks/{id} | 处理 |
| 轮播图 | GET/POST | /admin/banners | 列表 / 新增 |
| 轮播图 | PUT | /admin/banners/{id} | 修改 |
| 轮播图 | DELETE | /admin/banners/{id} | 删除 |
| 公告 | GET/POST | /admin/announcements | 列表 / 新建草稿 |
| 公告 | PUT | /admin/announcements/{id} | 修改 |
| 公告 | PUT | /admin/announcements/{id}/publish | 发布（publishStatus=1） |
| 公告 | DELETE | /admin/announcements/{id} | 删除 |
| 资讯 | GET/POST | /admin/news | 列表 / 新建草稿 |
| 资讯 | PUT | /admin/news/{id} | 修改 |
| 资讯 | PUT | /admin/news/{id}/publish | 发布（publishStatus=1） |
| 资讯 | DELETE | /admin/news/{id} | 删除 |
| 看板 | GET | /admin/dashboard/stats | 统计卡片 |
| 看板 | GET | /admin/dashboard/trends | 近 7 天趋势 |
| 看板 | GET | /admin/dashboard/room-category | 自习室分类分布 |
| 看板 | GET | /admin/dashboard/post-category | 帖子分类分布 |
| 看板 | GET | /admin/dashboard/hot-rooms | 热门自习室 TOP5（累计单量，最多 5 条） |
| 看板 | GET | /admin/dashboard/time-slots | 用户预约时段偏好（恒 3 条，无预约补 0） |


---

## 十一、版本变更与错误码登记

> 本章用于闭环「新增/修改错误码须登记变更表」的要求（见 3.3）。**任何错误码、状态枚举、接口的增删改，必须同时修改正文对应章节并在本章登记**，不得只改一处。

### 11.1 版本历史

| 版本 | 日期 | 变更摘要 |
| ---- | ---- | -------- |
| V2.6 | 2026-11-21 | 补齐资源归属校验、跨端 token 隔离、计数原子性与级联/看板口径 |
| V2.7 | 2026-11-28 | **新增「到馆签到（核销）」**：预约状态 `4 已签到`、签到接口、错误码 2008/2009/2010、30 分钟签到窗口、结单分流、看板 `checkedInCount`；修正 V2.6 遗留的章节引用与空标题（见 11.3） |
| V2.8 | 2026-11-28 | **新增「管理员代核销」**：B 端 B52 `PUT /admin/reservations/{id}/check-in`、审计 `forceCheckIn`、2002/2009 适用接口扩展；**推翻 V2.7「本期不做代核销」的决策**（见 11.4-3 与 11.5） |
| V2.9 | 2026-11-28 | **收紧代核销时间窗为 `[startTime, endTime]` 闭区间**：B52 新增下界校验，`now < startTime` 返回 `2008`，**推翻 V2.8「早于 `startTime` 亦可代核销」**；2002 复用口径经产品复核**维持**（取消 + 代核销）；B52 响应 data 明确为 `null`（见 11.6） |
| V2.10 | 2026-11-28 | **登记看板新增两图及接口**：`GET /api/admin/dashboard/hot-rooms`（热门自习室 TOP5，B53）与 `GET /api/admin/dashboard/time-slots`（时段偏好，B54）；明确二者为**累计单量口径**，与 `effectiveCount`（0+1+4 存量）**分离且不可互引**；无新增错误码/状态枚举（见 11.7） |

### 11.2 错误码登记

| code | msg | 版本 | 变更类型 | 说明 |
| ---- | --- | ---- | -------- | ---- |
| 2008 | 未到签到时间 | V2.7 | 新增 | 签到早于 `reserveDate + startTime` |
| 2009 | 已过签到时间 | V2.7 | 新增 | 签到晚于 `reserveDate + startTime + 30 分钟`（签到窗口仅 30 分钟，与 `endTime` 无关） |
| 2010 | 该预约不可签到 | V2.7 | 新增 | 签到遇到状态 1/2/3，或 CAS 0 行且重查非已签到；**与 2002 分离** |
| 2002 | 该预约不可取消 | V2.7 | 修改 | 由「取消/签到共用」**收窄为仅取消**；触发场景含已签到(4)、已过取消时点、CAS 0 行。签到链路不得返回本码 |
| 2001 | 座位在该时段已被预约 | V2.7 | 修改 | 冲突判定范围由 `reserveStatus=0` 扩为 `IN (0,4)` |
| 2007 | 预约不存在或无权操作 | V2.7 | 修改 | 适用操作由「取消」扩为「取消 / 签到」 |
| 4002 / 4004 | 存在未完成预约，禁止删除 | V2.7 | 修改 | 占用判定由 `=0` 扩为 `IN (0,4)`（含已签到） |
| 2002 | 该预约不可取消 / 该预约不可代核销 | V2.8 | 修改 | 适用范围由「仅取消」**扩为「取消 + 管理员代核销（B52）」**；B52 的状态冲突（1/2/3）返回本码，msg 为「该预约状态不可代核销」。**C32 仍不得返回本码** |
| 2009 | 已过签到时间 | V2.8 | 修改 | 触发条件按接口分化：C32 为 `now > startTime + 30 分钟`；**B52 为 `now > endTime`**（已过整个时段不可补签） |
| 2008 | 未到签到时间 | V2.9 | 修改 | 适用范围由「仅 C32」扩为「C32 + B52」：B52 在 `now < reserveDate + startTime` 时返回本码，**禁止时段开始前代核销**。C32 触发条件不变 |
| 2002 | 该预约不可取消 / 该预约不可代核销 | V2.9 | 复核（不改） | 产品最终确认**维持复用**：代核销的「状态 1/2/3 或 CAS 0 行」本质是「当前状态不可操作」，复用 2002 合理，不为严格分离新增前端不认识的码。**C32 仍不得返回 2002** |

### 11.3 V2.7 变更清单（逐节）

| 章节 | 变更 |
| ---- | ---- |
| 文档头 | 版本 V2.6 → V2.7，增修订日期与「已包含签到核销功能」声明（文件名保持不变） |
| 1.2 架构图 | C 端「我的预约」增加「到馆签到」 |
| 1.3 术语表 | 新增「签到窗口」「签到宽限期」；改写「有效预约」「待使用/已完成/已取消/已释放/已签到」「effectiveCount」「时段字典」 |
| 3.3 错误码表 | 新增 2008/2009/**2010**；2002 收窄为仅取消；修改 2001/2007/4002/4004；补号段占用与变更登记要求 |
| 3.4 请求头 | 需登录写操作增加「签到」；RESTful 例外增加 `POST /reservations/{id}/check-in` |
| 3.7 核心约定 | 唯一键 `IN (0,4)` + 生成列重建说明；状态流转增加 0→4、4→1、0→3；CAS 模板增加用户签到（固定判定顺序、2010/2008/2009）、结单拆两条；新增「签到口径」；状态枚举与看板归属增加 4 / checkedInCount |
| 3.9 命名表 | `reserveStatus` 增加 4 |
| 3.10.4 请求体 | 增加签到接口（无 body）；修正「第十一章」误引用为第十章 |
| 4.5 我的预约 | 新增签到（30 分钟窗口）、按钮三态 + 已签到态、签到失败码；状态标签与筛选增加 4；取消口径补「已签到不可取消」 |
| 5.1 看板 | 统计口径增加 `checkedInCount`、`effectiveCount`(0+1+4)；界面文案改「五类状态」；新增爽约率衍生口径 |
| 5.4 预约管理 | 筛选增加 4；新增「已签到不可强退」说明 |
| 5.6 用户封禁 | 明确已签到不参与级联取消 |
| 6.1 / 6.2 | 预约流程接入签到（30 分钟窗口）；取消失败增加已签到 |
| 6.3 结单流程 | 改为按状态分流的两条 CAS（4→1、0→3） |
| 6.4（新增） | 到馆签到（核销）流程、30 分钟窗口理由、窗口关闭与状态释放的时序、幂等与并发、~~不提供管理员代核销~~（**V2.8 已推翻，见 11.5**）、不写审计 |
| 6.4 → 6.5 | 原「管理员运营流程」顺延为 6.5 |
| 第七章 | 修改 BR-001/003/006/011/013；新增 BR-037/038/039/**040** |
| 第八章 | `reservation` 增加 `checkinTime`，`reserveStatus` 与生成列说明同步 |
| 第十章 | C 端接口清单增加签到 |
| 第十一章（新增） | 本章：版本历史、错误码登记、逐节变更清单、已确认决策 |

### 11.4 已确认决策（2026-11-28 产品拍板，实现以此为准）

> 本节为签到核销的口径决策，**已定稿、无待确认项**。正文各章节与接口文档最新版（**V1.5**）必须与本表一致；若后续调整，须同时在 11.2 登记并同步修改正文与接口文档。**第 3 项已于 V2.8 被推翻改写**（原「本期不做代核销」→「提供代核销」），**并已于 V2.9 二次收紧**（下界由「不限」→ `startTime`），其余三项不变。

| # | 决策事项 | **最终规则** | 落点与实现要求 |
| - | -------- | ------------ | -------------- |
| 1 | 签到窗口上界 | **严格 30 分钟**：窗口 = `[startTime, startTime + 30 分钟]`。13:00 开始的下午场，窗口为 13:00:00–13:30:00；**13:30 之后一律不允许签到**，返回 `2009 已过签到时间` | 理由：若窗口开到 `endTime`（17:00），用户 16:50 签到即可「履约」，等于白占半个下午，防占座失效。落点：3.3 的 2009、3.7 签到口径与 CAS、4.5 按钮三态、6.1/6.4 流程、BR-037。**实现侧须以 `startTime.plus(30, 'minute')` 计算上界**，不得写死 `13:30`（上午 08:00 场应为 08:30，晚间 18:00 场应为 18:30） |
| 2 | 重复签到 | **必须幂等**：状态已是 `4 已签到` 时再次调用，返回 `code=1` 成功（`msg` 可为「您已签到，请勿重复操作」），**不更新数据库、不覆盖 `checkinTime`**，禁止返回 500/1062 | 落点：3.7 CAS（`affectedRows=0` 重查为 4 即成功）、6.4、BR-038。前端：`reserveStatus=4` 的行**不渲染「去签到」按钮**，只显示「已签到」文字；双击/重试不得产生第二个请求结果差异 |
| 3 | 管理员代核销 | **做（V2.8 新增，V2.9 收紧时间窗）**。B 端「预约管理」提供「代核销」操作，接口 `PUT /api/admin/reservations/{id}/check-in`（B52），写审计 `forceCheckIn`。**时间窗为 `[startTime, endTime]` 闭区间**：上界不受用户端 30 分钟窗口限制（13:30–17:00 仍可代签），**下界必须到 `startTime`**——`now < startTime` 返回 `2008`、`now > endTime` 返回 `2009`、状态 1/2/3 返回 `2002`、已是 4 幂等成功 | 落点：3.3 的 2002/2008/2009、3.7 状态流转与 CAS、5.4 代核销行与边界、5.6 审计表、6.4「管理员代核销」、BR-041、十章 B 端清单、接口文档 B52。**用途不可与强制取消互换**：用户已到场 → 代核销（座位继续占用至 `endTime`）；用户不来 → 强制取消（座位立即释放）。**下界不可省**：提前代签会把「没来的人」标成使用中并把座位锁到 `endTime`，构成刷单/占座漏洞，且与「代为核实到场」语义冲突 |
| 4 | 2002 是否复用 | **不复用，新增 `2010 该预约不可签到`**。`2002` 收窄为「该预约不可取消」专用；`2008` 未到签到时间、`2009` 已过签到时间、`2010` 签到状态冲突 | 落点：3.3 错误码表与号段说明（2xxx 已用至 2010，下一条从 2011 起）、3.7 CAS、6.4、BR-038/040、10 章接口清单。前端：Axios 响应拦截器按 `code` 直接 toast 后端 `msg`，**2008/2009/2010 均不弹确认框、不做静默处理** |

> **对实现的一处提醒（不是待确认，而是执行顺序）**：2009 与「释放」的时序必须按 3.7 执行——13:30 只关闭签到入口，记录仍为 `待使用(0)` 直到 `endTime` 才被置为 `已释放(3)`。若实现时把释放任务提前到 13:30，则 13:30 之后再点签到会得到 `2010` 而非 `2009`，与本决策第 1 条「超过 13:30 直接提示 2009」冲突。

---

### 11.5 V2.8 变更清单（管理员代核销）

> 本轮为**纯增量**：不改 V2.7 已定的 30 分钟窗口、幂等、2010 分离三项决策，只新增「管理员代核销」能力，并相应扩展 2002/2009 的适用接口、补审计枚举。

| 章节 | 变更 |
| ---- | ---- |
| 文档头 | 版本 V2.7 → V2.8（已包含签到核销 + 管理员代核销），修订日期补 V2.8 |
| 1.2 架构图 | B 端「预约管理（列表 + 强制取消）」→「预约管理（列表 + 强制取消 + 代核销）」 |
| 1.3 术语表 | 「时段字典」`endTime` 增加「管理员代核销截止」用途；「签到窗口」与「签到宽限期」注明**仅约束用户自助签到**，代核销不受限 |
| 3.3 错误码表 | `2002` 适用范围扩为「取消 + 管理员代核销」，msg 按接口区分；`2009` 触发条件按接口分化（C32 为 `startTime+30min`，B52 为 `endTime`）；号段说明补「B52 不返回 2008」（**该结论已被 V2.9 推翻，见 11.6**） |
| 3.4 请求头 | RESTful 例外新增 `PUT /admin/reservations/{id}/check-in`，并说明「C 端签到 POST / B 端动作 PUT」为有意划分 |
| 3.7 核心约定 | 状态流转新增 `0 → 4`（管理员代核销）；CAS 模板新增「管理员代核销」（无 userId，判定顺序：不存在 `2002` → 幂等(4) → 状态 `2002` → `2009` → CAS，同事务写审计）**〔V2.9 已在该顺序中插入 `2008`，见 11.6〕** |
| 5.4 预约管理 | 新增「代核销」行；新增三段说明：已签到不可强退（去掉「不提供代核销」）、代核销与强制取消用途不可互换、代核销的四条边界 |
| 5.6 审计表 | 新增 `forceCheckIn` / 强制代核销 |
| 6.4 签到流程 | 流程图增加 B 端代核销分支；新增「管理员代核销（B52）」小节（触发场景、时间/状态边界、与自助签到差异、不做的事、防滥用）；「签到不写审计」改为「自助签到不写审计，代核销写 `forceCheckIn`」 |
| 6.5 管理员运营流程 | 增加「代核销（用户无法自助签到时）」 |
| 第七章 | 修改 BR-039（去掉「不提供代核销」）、BR-040（2002 适用范围扩为取消 + 代核销，2010 仅 C32）；新增 BR-041 |
| 第八章 | `checkinTime` 注明「C32 与 B52 均写、不区分来源」 |
| 第十章 | B 端接口清单增加代核销 |
| 第十一章 | 11.1 版本历史增 V2.8；11.2 登记 2002/2009 修改；11.4 第 3 项改为「做」；新增本节 |
| 接口文档 | 升 V1.3：1.2 列表增 B52、5.5 预约管理增 B52 详情、附录 C 增 `forceCheckIn`、附录 D 增两条自查 |

> **与 V2.7 决策的冲突说明**：V2.7 的 11.4-3 明确「本期不做代核销」，理由是「少 1 个接口、少 1 条越权/审计链路」。V2.8 因线下真实场景（手机没电、验证码收不到）改为提供，代价是新增 1 个管理端接口与 1 条审计 action。**原决策未被删除，而是保留在 11.3 变更记录中并标注「已推翻」**，便于追溯决策演变。

---

### 11.6 V2.9 变更清单（代核销时间窗收紧）

> 本轮为**口径修正**，不改 V2.7/V2.8 的任何接口路径、错误码编号或状态枚举：只把 B52 的时间下界从「不限」收紧到 `startTime`，并对 2002 复用与响应 data 做出最终确认。**C32 契约完全不受影响。**

| # | 事项 | V2.8 口径 | **V2.9 最终口径** | 原因 |
| - | ---- | --------- | ---------------- | ---- |
| 1 | B52 时间下界 | 不限，`now < startTime` 亦允许 | **必须 ≥ `startTime`**；`now < startTime` 返回 `2008` | 代核销的业务语义是「代为核实到场」，人未到时段不可能到场。提前代签会让未到场者记为使用中，并把座位锁到 `endTime`，既是刷单/占座漏洞，也让「代核销 vs 强制取消」的边界失效 |
| 2 | B52 时间窗表述 | 只受 `endTime` 约束 | **闭区间 `[startTime, endTime]`** | 与用户端下界统一，运营与开发记忆成本最低；只有上界因「现场可核验」而放宽 |
| 3 | 2002 适用范围 | 取消 + 代核销 | **维持不变**（取消 + 代核销） | 状态 1/2/3 或 CAS 0 行本质是「当前状态不可操作」，复用 2002 合理；不为严格分离新增前端不认识、也无独立处置动作的码。**C32 仍严格不返回 2002** |
| 4 | B52 响应 data | 默认 `null`（允许实现返回 VO） | **固定 `null`** | 与 B27 强制取消一致；前端成功后重拉列表，符合现有架构习惯。不再保留「可返回 VO」的二义性 |
| 5 | C32 `POST` vs B52 `PUT` | 有意为之 | **维持不变**，文档 2.1 / 3.4 已标注 | 已发布的 C32 契约不得为对称改动；B 端动作型接口统一 `PUT`（B04/B27/B52） |

逐节落点：

| 章节 | 变更 |
| ---- | ---- |
| 文档头 | 版本 V2.8 → V2.9，修订日期补 V2.9 |
| 1.3 术语表 | 「时段字典」注明 `startTime` 是代核销**下界**、「签到窗口」改写为「代核销使用 `[startTime, endTime]`，下界同为 `startTime`」 |
| 3.3 错误码表 | `2008` 适用范围扩为 C32 + B52，提示文案按端区分；`2009` 不变；号段说明把「B52 不返回 2008」改为「V2.9 起 B52 也返回 2008」并补原因 |
| 3.4 请求头 | 无改动（RESTful 例外段落已含「同一业务动作两端方法不同属有意为之」） |
| 3.7 核心约定 | 状态流转 `0 → 4` 注明窗口 `[startTime, endTime]`；CAS 模板判定顺序插入 `2008`（位于状态判定之后、`2009` 之前）；「签到口径」末段改写 |
| 5.4 预约管理 | 「代核销」行时间窗改写；「代核销不可用于提前占座」由「应拒绝并说明规则」改为「服务端强制拦截 `2008`」 |
| 6.4 签到流程 | 流程图 B52 分支补 `2008`；「管理员代核销」小节的时间边界、与自助签到差异（两点→三点）、防滥用三段改写 |
| 第七章 | BR-041 时间窗改写，错误码列增 `2008`；BR-040 不变 |
| 第十章 | B 端接口清单 B52 描述补「未到 2008」 |
| 第十一章 | 11.1 增 V2.9；11.2 登记 2008 修改与 2002 复核；11.4-3 改写；新增本节 |
| 接口文档 | 升 V1.4：1.2 列表 B52 描述、2.4 的 2008/号段说明、2.8 CAS 表、B52 详情（判定表 + 错误码表 + 前端建议）、附录 A/D 同步 |

> **兼容性说明**：本变更**只新增一种失败返回（B52 的 `2008`），不改变任何成功路径与已发布字段**。前端 B 端「代核销」按钮需增加可用性判断（`now < startTime` 置灰并提示「时段未开始」），否则会出现「按钮可点但返回 2008」；后端只需在状态判定之后、`endTime` 判定之前插入一次下界比较，改动面约 3 行。**本轮仅改文档，代码待指令后统一修改。**

---

### 11.7 V2.10 变更清单（看板两图接口登记）

> 本轮为**看板视觉优化过程中新增的两个只读聚合接口**，业务上不改变任何预约规则：**无新增错误码、无新增状态枚举、无既有字段变更**，C 端与 B 端既有接口完全不受影响；原前端两图无专属后端数据源（只能自行派生），现改为真实聚合查询。

| # | 事项 | 内容 |
| - | ---- | ---- |
| 1 | 热门自习室 TOP5 | 新增 `GET /api/admin/dashboard/hot-rooms`（接口文档 B53），返回 `[{ roomId, roomName, count }]`，最多 5 条；`count` 为该房间**累计预约单量** |
| 2 | 用户预约时段偏好 | 新增 `GET /api/admin/dashboard/time-slots`（接口文档 B54），返回 `[{ timeSlot, slotName, startTime, endTime, count }]`，**恒 3 条** |
| 3 | 统计口径 | 两者均为**累计单量**（含已取消 2 / 已释放 3），与 5.1 `effectiveCount`(0+1+4) 的**存量口径分离，不可互引**（已写入 5.1 说明段） |
| 4 | 审计 | 均为只读查询，**不写审计**（与 B48–B51 一致，查看看板不改变任何状态） |
| 5 | 稳定性约束 | B53：`LIMIT 5` 写死在 SQL、不开放 `size`、**并列按 `roomId` 升序**、软删自习室退出榜单；B54：字典 LEFT JOIN 预约保证恒 3 行、无预约补 `count=0`、起止时刻取字典不硬编码（BR-028） |
| 6 | 空数据行为 | 新库无预约时 B53 返回 `[]`、B54 返回三条 `count=0`；两图均须有「暂无预约数据」占位（ECharts 环形图全 0 不渲染，横向条形空数组会画出空坐标系） |

逐节落点：

| 章节 | 变更 |
| ---- | ---- |
| 文档头 | 版本 V2.9 → V2.10，修订日期补 V2.10 |
| 5.1 看板 | 功能表增「热门自习室 TOP5」与「用户预约时段偏好」两行（P2）；新增「看板存在两套口径，不可互引」说明段 |
| 第七章 | BR-036 补「热门榜/时段偏好为累计单量，与存量口径分离」 |
| 第十章 | B 端接口清单增 `hot-rooms` / `time-slots` 两行 |
| 第十一章 | 11.1 增 V2.10；新增本节 |
| 接口文档 | 升 V1.5：1.2 列表与总数（86）、1.3 修订记录与 PRD 对应关系、5.7 的 B53/B54 详情、附录 D 索引 |

> **兼容性说明**：纯增量，**不修改任何既有接口的请求/响应与判定逻辑**。前端只需把看板两图的数据源换成真实请求，并在空数据时给占位；后端新增两个 `@Select` 聚合查询，无写库、无事务、无审计。

---

> **文档结束**。本版为 V2.10：V2.7 新增签到规则，V2.8 新增管理员代核销（B52），V2.9 把代核销时间窗收紧为 `[startTime, endTime]`，V2.10 登记看板新增的热门自习室 TOP5 与时段偏好两图及其接口（B53/B54，累计单量口径）。接口契约以《自习室预约选座系统 接口文档 **V1.5**》为准，两文档的字段、错误码、状态枚举、看板口径必须逐项一致。
