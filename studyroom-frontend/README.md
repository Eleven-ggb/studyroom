# 自习室预约选座系统 · 前端

Vue 3 + Vite + Element Plus + JavaScript（无 TypeScript、无 ESLint）。

当前为**接口全量联调完成态**：常量 / 鉴权 / 时间 / Pinia / Axios 拦截器 / 全量 API 封装 / 路由守卫均已就绪。
C 端（登录注册、首页、公告与资讯、自习室列表与选座预约、个人中心、交流论坛与反馈、资料编辑与改密）与
B 端（登录与强制改密、数据看板、自习室与座位、预约、分类、管理员、内容 / 公告 / 资讯 / 轮播、用户、反馈、审计日志）
共 83 个接口（C01~C31、B01~B51）全部落到页面，无占位页。

## 技术栈

| 能力 | 选型 |
| --- | --- |
| 框架 / 构建 | Vue 3（Composition API）+ Vite |
| UI | Element Plus（全量注册，中文语言包） |
| 路由 / 状态 | Vue Router 4 / Pinia 3 |
| 请求 / 时间 / 图表 | Axios / dayjs / ECharts |
| 响应式 | CSS Grid / Flex + 媒体查询（768px / 1024px），尺寸均为真实 px |

## 目录约定

```
src/
├── api/
│   ├── request.js       # Axios 实例 + 双端令牌 + 9 步判定 + C 端续期锁
│   ├── auth.js          # C01~C07 账户
│   ├── portal.js        # C08~C11 轮播图 / 频道字典
│   ├── room.js          # C12~C14 自习室与座位图
│   ├── reservation.js   # C15~C17 预约
│   ├── community.js     # C18~C30 公告 / 资讯 / 帖子 / 评论 / 反馈
│   ├── file.js          # C31 上传（双端共用）
│   └── admin/           # B01~B51，按模块拆分（login/users/admins/rooms/seats/...）
├── components/
│   ├── FileUpload.vue   # C31 上传：单图 / 多图、jpg·png 与 5MB 校验、预览与删除
│   ├── ArticleReader.vue# 公告 / 资讯详情排版：骨架、空态、封面、正文分段
│   ├── SeatMap.vue      # 座位矩阵：available / reserved / selected，回传 seatId
│   └── RoomCover.vue    # 分类配色的 SVG 封面插画（无外链图片）
├── composables/
│   └── usePagedList.js  # 管理端列表：分页 / loading / 条件重置 / 删除后回退页码
├── mock/
│   ├── c.js             # 早期静态页的同结构样例，仅作字段参考（页面已不依赖）
│   └── admin.js         # 同上：B 端看板 / 表格样例数据
├── layouts/
│   ├── CLayout.vue      # C 端：定宽容器 + 横向导航 + 移动抽屉
│   └── AdminLayout.vue  # B 端：固定侧栏 + 自适应内容区
├── router/
│   ├── index.js         # 路由表（C 端 / B 端 / 登录 / 404）
│   └── guards.js        # 双端鉴权 + 首登强制改密
├── stores/
│   ├── system.js        # serverTime + 时段 / 分类字典
│   ├── user.js          # C 端 userInfo / token / login·logout·refresh
│   └── admin.js         # B 端 adminInfo / token / pwdChangeRequired
├── styles/              # 全局样式与设计令牌
├── utils/
│   ├── constants.js     # 错误码 + 状态枚举 + label 辅助
│   ├── auth.js          # c_access / c_refresh / b_access 读写（唯一入口）
│   ├── time.js          # now()（服务端时间优先）/ isBeforeNow / 格式化
│   └── navigation.js    # 晚绑定的路由导航（切断 request ↔ router 循环依赖）
└── views/
    ├── c/               # Home / RoomList / RoomDetail / Profile / Login / Community / PostCreate / PostDetail
    │                    # AnnouncementList / AnnouncementDetail / NewsList / NewsDetail
    └── admin/           # 登录改密 / 看板 / 自习室 / 座位 / 预约 / 分类 / 管理员 / 内容 / 用户 / 反馈 / 审计
```

## 页面清单

| 页面 | 路由 | 说明 |
| --- | --- | --- |
| 首页 | `/` | `el-carousel` 轮播 + 公告条 + 热门资讯 / 热门帖子双栏榜单 |
| 自习室 | `/rooms` | 名称搜索 + 分类筛选 + 重置；PC 4 列、移动 1 列卡片 |
| 选座 | `/rooms/:id` | 明天 / 后天 / 大后天 × 上午 / 下午 / 晚间；`SeatMap` 按 row/col 渲染，确认时提交 `seatId` |
| 公告列表 / 详情 | `/announcements`、`/announcements/:id` | C18 分页 + 标题搜索；C19 详情，4001 走空态 |
| 资讯列表 / 详情 | `/news`、`/news/:id` | C20 分页 + 标题搜索；C21 详情含封面与阅读数。列表为左文右图：文本 `flex:1 / min-width:0`，标题 18px、摘要 14px 各两行截断，封面固定 180×120 + `object-fit: cover` + 8px 圆角；<768px 隐藏封面转纯文字列表 |
| 个人中心 | `/profile?tab=` | 左侧 6 个页签；我的预约可取消（2002 / 2007）。取消按钮逐行判定：`reserveStatus=0` 且「服务端当前时间 < 预约日 + 该行时段 startTime（C09 字典）」才显示，已过则显示「已过取消时间」；`utils/reservation.js#cancelAvailability` 为唯一判定入口，`clockTick` 每 30s 重算；反馈页含 C29 表单；资料编辑 C07（头像走 FileUpload）；改密 C05（1004 提示，成功后清 token 回登录） |
| 交流论坛 | `/community`（别名 `/posts`） | C22 列表：标题搜索、分类 chip、热度 / 最新排序、分页；右侧版块与发帖入口 |
| 反馈中心 | `/feedback` | C29 提交（类型 / 描述 / 联系方式，未登录显示登录引导）+ C30 我的反馈（含官方回复与处理状态），双栏布局 ≥960px、单栏 ≤960px |
| 发布帖子 | `/community/new` | C23 + C11；标题 / 分类 / 正文 / 最多 9 图（FileUpload → C31），成功后回列表 |
| 帖子详情 | `/community/:id` | C24 详情、C25 点赞（乐观更新 + 350ms 防抖 + 串行）、C26/C27 评论 |
| 管理员登录 | `/admin/login` | B01 登录；`pwdChangeRequired=1` 强制进改密页，1002 / 1005 按业务码提示 |
| 修改密码 | `/admin/change-password` | B02 改密；成功后用新密码重建会话并进入看板 |
| 数据看板 | `/admin/dashboard` | B48 指标卡 + B49 折线（可切新增 / 结单口径）/ B50 环形 / B51 柱状 |
| 自习室管理 | `/admin/rooms` | B17 服务端分页 + 名称 / 分类 / 状态筛选；B18/B19 弹窗表单；B20 删除并处理 4002；操作列进入座位管理 |
| 座位管理 | `/admin/rooms/:roomId/seats` | B21 列表 + 布局预览；B22 批量生成（行 / 列 / 前缀 / 跳过 / 讲台 / 入口）；B23 CSV 模板下载与导入；B24 编辑；B25 删除并处理 4004 |
| 预约管理 | `/admin/reservations` | B26 用户 / 自习室 / 日期 / 时段 / 状态筛选；B27 强制取消并处理 2002 |
| 分类管理 | `/admin/categories` | B09~B16 双 Tab；4007 重名、4003 / 4006 有资源禁止删除 |
| 管理员管理 | `/admin/admins` | B05~B07；新增账号首登强制改密，当前账号停用按钮禁用（1007） |
| 帖子 / 评论审核 | `/admin/posts`、`/admin/comments` | B28~B31；删除前二次警告「物理删除后不可恢复」 |
| 公告 / 资讯 | `/admin/announcements`、`/admin/news` | B38~B47；新建即草稿，发布后 C 端可见；资讯封面走 FileUpload |
| 轮播图管理 | `/admin/banners` | B34~B37；图片上传 + 排序必填，C 端按 sort 升序展示 |
| 用户管理 | `/admin/users` | B03/B04；封禁前提示「将取消该用户所有待使用预约」 |
| 用户反馈 | `/admin/feedbacks` | B32/B33；未处理可填回复，已处理只读查看 |
| 审计日志 | `/admin/audit-logs` | B08；动作 / 操作人筛选，`actionName` 中文 + `target` JSON 解析 |

## 接口联调状态

| 端 | 已接入接口 | 说明 |
| --- | --- | --- |
| C 端 | C01~C31 | 登录注册 / 改密 / 资料、首页聚合、公告与资讯列表详情、列表筛选、座位图、预约 / 取消、社区发帖 / 点赞 / 评论、反馈、上传 |
| B 端 | B01~B51 | 登录改密、看板、自习室 / 座位（生成 · CSV 导入 · 编辑 · 删除）、预约、分类、管理员、内容审核、公告资讯、轮播图、用户、反馈、审计 |

- 列表筛选与分页一律下发后端参数（`page/pageSize/sort/order`），前端不再本地切片。
- 删除 / 强退使用 `ElMessageBox` 二次确认；`4002`、`4003`、`4006`、`4007`、`2002`、`1007` 等由页面按 `err.code` 给出专属文案（请求带 `silent`，避免与拦截器重复提示）。
- 看板图表在数据返回后 `nextTick` 初始化 `setOption`，同时监听 `window.resize` 与 `ResizeObserver`，侧栏折叠 / 窗口缩放均自适应。
- 管理端表格统一 `v-loading` + `#empty` 的 `el-empty`；提交按钮在请求期间 `loading + disabled`，长文本用 `show-overflow-tooltip` 或 CSS clamp 截断。

> `/reservation/my` 会重定向到 `/profile?tab=reservation`，保留旧链接可用。

## 环境变量

| 变量 | 开发 | 生产 | 说明 |
| --- | --- | --- | --- |
| `VITE_API_BASE_URL` | `http://localhost:8080` | 留空 |  axios 的 `baseURL = VITE_API_BASE_URL + '/api'`。开发直连后端（后端已开 CORS）；生产留空即同源，由 Nginx 反代 `/api` |
| `VITE_APP_TITLE` | 自习室预约选座系统 | 同左 | 站点标题 |

> `vite.config.js` 仍保留 `/api` 代理（目标回落 `http://localhost:8080`）：若把开发态 env 置空，请求会走同源代理，适合后端未开 CORS 的场景。

## 鉴权与拦截器

| 端 | 存储键 | 有效期 | 续期 |
| --- | --- | --- | --- |
| C 端 | `c_access` / `c_refresh` | 2h / 7d | 401 自动 refresh + 原请求重放（并发锁） |
| B 端 | `b_access` | 2h | 无 refreshToken，401 直接回登录 |

判定顺序（接口文档 2.3）：
`401` 清 token 跳对应登录 → `403+1003` 清 C token → `403+1005` 清 B token → `403+1006` 保留 token 跳改密页
→ 其余 `403` 仅提示不跳转 → `404` 提示路由无效 → `400` 显示 msg → `500` 提示服务异常
→ `200` 且 `code=1` 返回 `data`，`code≠1` 提示 msg 并 `reject`（保留 `err.code` 供调用方分支）。

- 令牌选择：`/admin/**` 用 B token，其余用 C token；`/files/upload` 双端共用，按当前页面所处端优先取 token（管理端优先 B，C 端优先 C）。
- 响应含 `serverTime`（body 或 `X-Server-Time` 头）时写入 `stores/system`；两者都没有时回落到 HTTP 标准 `Date` 头（秒级，网关必带），`utils/time.now()` 以该快照 + 本地流逝量推算当前时间，避免客户端时钟快慢导致取消按钮与后端判定错位。
- 守卫：B 端 `pwdChangeRequired=1` 且不在改密页一律拦回 `/admin/change-password`；C 端受保护页未登录跳 `/login?redirect=...`。

## 脚本

```bash
npm install
npm run dev      # http://localhost:5173
npm run build
npm run preview
```

## 响应式约定

- **断点**：`768px` 为 C 端 PC / 移动分界，`1024px` 为 B 端最小工作宽度。
- **C 端**：`CLayout` 内容区 `.container` 为 `max-width: 1200px; margin: 0 auto; padding: 0 16px`；PC 居中、手机撑满。
  - 主导航固定六项、顺序固定：首页 `/`（别名 `/home`）、自习室 `/rooms`、自习室资讯 `/news`、交流论坛 `/community`（别名 `/posts`）、反馈中心 `/feedback`、公告信息 `/announcements`。
  - **高亮按路径前缀判定**，不用 `router-link-active`：`isActive()` 逐项比对 `path + alias` 的相等或 `${base}/` 前缀，因此 `/rooms/12`、`/community/9`、`/posts/9`、`/news/3` 都会让父级菜单保持激活；首页因 `exact` 只匹配 `/`，避免通配所有路径。
  - 激活样式只有两件事：文字 `#1677FF` + 底部 2px 主色下划线（`scaleX` 过渡），无背景色块；hover 仅变色，不加底色。
  - 账号区：未登录显示「登录 / 注册」主色文字链接；已登录显示头像（无头像则昵称首字圆形）+ 昵称 + 下拉（个人中心 / 我的预约 / 退出登录），退出走 C04 后回首页（已在首页则整页刷新以清空内存态）。
  - 反馈中心 `/feedback` 为独立页面（C29 提交 + C30 记录），未登录时表单替换为登录引导，登录后回填手机号。
  - ≥ 768px：导航横向铺开（激活项 2px 蓝色下划线），热门资讯 / 帖子两栏并排，自习室卡片四列。
  - ≤ 1024px：菜单项内边距与字号收紧、昵称隐藏，保证 769~1024px 单行不换行、无横向滚动。
  - ≤ 768px：横向菜单隐藏为汉堡按钮，点击弹出 `el-drawer`（登录 / 注册或头像保留在顶栏）；列表降为单列，选座页时段与日期三等分铺满。
- **B 端**：`.admin` 设 `min-width: 1024px`；侧栏白底 + 右侧发丝边，宽度 200px，可由顶栏按钮折叠到 64px（状态存 `localStorage.admin.sidebar.collapsed`），宽度用 `--sb-w` 过渡，右侧内容区 `flex: 1` 平滑重排；菜单区独立滚动（自定义 4px 滚动条），不做移动端折叠。
  - 导航为「1 个直达项（数据看板）+ 4 个 `el-sub-menu` 折叠组（自习室 / 内容运营 / 运营支持 / 系统信息管理）」，`unique-opened` 手风琴，同时只展开一组；路由变化与折叠状态恢复由 `syncOpenedGroup()` 对齐，`@open` 兜底关闭其余组。
  - 折叠态下二级菜单由 Element Plus 的 flyout 承载，样式定义在 `styles/index.css` 的 `.el-menu--popup-container`（挂在 body 上，scoped 覆盖不到）。
  - **滚动**：`.admin-layout` 固定 `height: 100vh`，纵向滚动交给 `.admin-content`（`flex: 1; min-height: 0; overflow-y: auto`），顶栏与侧栏天然不动；路由切换时由 `contentRef.scrollTop = 0` 回到顶部。
- **字号**：桌面标题 38px、移动标题 23px，均由媒体查询显式声明，不随视口等比缩放。

## 弹窗与浮层约定

- **`el-dialog` 必须带 `append-to-body`**：默认就地渲染时，若页面根节点带 `transform`（例如路由入场动画），它会成为 `position: fixed` 的包含块，遮罩 `el-overlay` 就只覆盖内容区而不是整屏。
- `.admin-content > *` 的入场动画用 `animation-fill-mode: backwards`，**不能用 `both`**：保留终态会让根节点长期带 identity 矩阵，同样会截断遮罩。
- `ElMessageBox` 的 `confirm / alert` 已在 `main.js` 统一注入 `appendToBody: true`，调用点不用逐个传参；新增的 `el-drawer` 若放在带变换的容器内，同样要加 `append-to-body`。
