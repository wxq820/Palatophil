# 无定珍 (Palatophil)

生态食材采购协同系统。全栈实现按《无定珍 V1.2 全栈开发规格说明书》。

**当前进度：M6 收尾已完成，V1.2 规划功能全部落地**——历史版本回滚、账号注销级联、单位换算、采购单并入、会话分享卡片、封面上传、错误页；此前 M1–M5（含 K 换算 V2、采购清单、标签社交）均已上线。
小程序 tabBar：首页（随机推荐/搜索）· 配方（做菜工作台）· 清单（采购单）· 我的（食谱管理）；协同会话功能保留但暂无界面入口。
完整对账见 [docs/里程碑计划.md](docs/里程碑计划.md)。

## 目录结构

```
Palatophil/
├── backend/          Spring Boot 3.3 + Java 17 + MyBatis-Plus + JWT + WebSocket
├── miniprogram/      微信小程序原生（Vant Weapp 后续接入）
├── admin/            Vue 3 + Vite + Element Plus PC 后台
├── docs/             规格书（V1.0 / V1.1 / V1.2）
├── docker-compose.yml
├── pom.xml           Maven 父 POM
└── .env.example
```

## 快速启动（推荐 Docker）

### 1. 启动基础设施（MySQL + Redis）

```bash
docker compose up -d mysql redis
```

> 首次启动会自动执行 `backend/src/main/resources/db/{schema,seed}.sql`，
> 创建 `palatophil` 库、19 张表（含 M5 社交、M6 快照与会话菜品备注）、46 个系统食材、3 个示例食谱、2 个可登录测试账号（`seed.sql` 里另有 1 个 OPENID 用户）。
> 旧库升级时才需手工执行 `backend/src/main/resources/db/m3-migration.sql`；全新建库无需执行。
>
> **端口约定**：Docker MySQL 映射到本机 `3308`（避开 3306/3307），
> Redis 用 `6380`（避开 6379）。后端配置：`application-dev.yml` 已默认指向。
> 若本机没有 Docker，也可使用已有 MySQL/Redis，通过 `SPRING_DATASOURCE_URL` / `SPRING_DATA_REDIS_PORT` 等环境变量覆盖。

### 2. 启动后端

```bash
# 需要 JDK 17+ 与 Maven
cd backend
mvn spring-boot:run
```

启动后可以访问：

- 健康检查：<http://localhost:8080/api/health>
- 接口文档：<http://localhost:8080/doc.html>
- Swagger：<http://localhost:8080/swagger-ui.html>

### 3. 启动 PC 后台

```bash
cd admin
npm install
npm run dev
```

访问 <http://localhost:5173>，默认账号：

| 账号 | 密码 | 角色 |
|------|------|------|
| admin | admin123 | ADMIN |
| testuser | user123 | USER |

### 4. 启动微信小程序

用微信开发者工具导入 `miniprogram/` 目录，
关闭 `不校验合法域名`（开发期可勾上）即可联调。

## 默认测试账号

| 账号 | 密码 | 登录方式 |
|------|------|---------|
| admin | admin123 | PC 后台 |
| testuser | user123 | PC 后台 |

小程序登录：调用 `wx.login` → 调 `POST /api/auth/wx-login`（开发期走 mock 模式）→ 拿 JWT。

## API 端点

| 方法 | 路径 | 鉴权 | 说明 |
|------|------|------|------|
| POST | `/api/auth/wx-login` | 否 | 微信小程序登录（Mock 模式可用） |
| POST | `/api/auth/admin-login` | 否 | PC 后台账号密码登录（仅 ADMIN 角色） |
| GET | `/api/auth/me` | 是 | 获取当前登录用户 |
| POST | `/api/auth/logout` | 是 | 退出登录 |
| GET | `/api/health` | 否 | 健康检查 |
| GET | `/api/recipes` | 是 | 食谱列表（分页/关键字/可见性/审核状态/孤儿筛选） |
| GET | `/api/recipes/random` | 是 | 首页随机推荐（PUBLIC + 已通过） |
| GET | `/api/recipes/{id}` | 是 | 食谱详情（含食材块、明细、标签） |
| GET | `/api/recipes/{id}/scale` | 是 | 兼容用纯份数 K 换算（`?servings=` 实际份数）；烹饪页本地计算块级 K |
| POST/PUT/DELETE | `/api/recipes` 与 `/api/recipes/{id}` | 是 | 新建 / 更新 / 删除食谱（保存时写版本快照） |
| POST | `/api/recipes/{id}/copy`、`/audit` | 是（audit 仅管理员） | 复制食谱 / 审核食谱（0/1/2） |
| GET/POST | `/api/recipes/{id}/versions[/{version}]` | 是 | 版本列表 / 快照详情 |
| POST | `/api/recipes/{id}/rollback/{version}` | 是 | 回滚到指定版本（生成新版本） |
| GET/POST | `/api/recipe-tags` 及 `/private` | 是 | 公共标签读取/管理、私人标签创建 |
| POST | `/api/ingredients/{id}/audit` | 是（管理员） | 食材审核 |
| GET/POST/PUT/DELETE | `/api/ingredients` | 是（CRUD 登录用户；审核仅管理员） | 食材库列表、详情、CRUD、审核；列表/详情带 `deletable`（引用约束） |
| POST/GET | `/api/sessions/{id}/dish-notes`、`/api/sessions/dish-notes/{noteId}` | 是（会话成员） | 菜品级忌口备注：分行展示、仅本人改删、发起人代管 |
| POST | `/api/sessions` 等 | 是 | 协同会话（创建/加入/离开/关闭/成员/草稿） |
| WS | `/ws/session` | 是（query `token`） | 协同会话实时同步（房间维度、20 人上限） |
| POST | `/api/orders/generate` 等 | 是 | 会话关闭后生成合并采购单 / 我的 / 全部（管理员）/ 详情 / 录价 / 状态流转 / 新建空单 / 并入条目 |
| POST/GET | `/api/social/*` | 是 | 点赞、收藏/分组、关注、举报（读写与管理员处理） |
| POST | `/api/users/deactivate` | 是 | 账号注销级联（私有删/公开转孤儿/社交采购草稿清理） |
| GET | `/api/stats/overview` | 是（管理员） | 后台真实统计 |
| POST | `/api/upload/image` | 是 | 图片上传（≤2MB，jpg/png/webp） |
| POST | `/api/algorithm/compute-k` | 是 | K 系数计算（演示接口） |

## 核心算法（V1.2 + V2）

- 后端兼容接口 K = `K = Σ实际食材总量 / Σ标准食材总量`；每人实际 = `round(标准量 × K, 1)`
- **烹饪页实际使用块级 K V2**：主料 = 本次紧缺的料（输入值不缩放），辅料按 `round(effStd × K_block, 1)` 自动缩放；`K_block = Σ主料输入 ÷ Σ主料 effStd`，每块独立；无主料时退化为份数倍数 M。详见 [docs/K系数换算需求说明.md](docs/K系数换算需求说明.md)
- 数值格式：统一 1 位小数，>0 且 <0.1g 按 0.1g 展示，=0 不展示；K 展示保留 2 位
- 食材合并：按 `ingredient_id` 全局合并（同 id 累加）；会话合并单口径为各成员提交的草稿调整量，无草稿回退标准量；块级 K 为本地临时状态、未持久化，暂不参与会话合并（可通过「添加到采购单」显式并入）
- 保存校验：每块 ≥1 食材（即每谱至少 1 种食材），不区分主辅料

## 里程碑与对账

当前：**M1–M6 全部完成（2026-09-12），V1.2 规划功能已落地**。完整的需求对账表与修订后的里程碑规划见 [docs/里程碑计划.md](docs/里程碑计划.md)（先改计划、再改代码，每轮迭代同步此表）。

- ~~M1:基础设施 + JWT 鉴权~~ ✅
- ~~M2:食材库 + 标准食谱 CRUD + 审核流转~~ ✅
- ~~M3:协同会话 + WebSocket 实时同步 + 草稿恢复~~ ✅
- ~~M4:采购清单生成 + 价格记录 + 归档 + K 换算 V2~~ ✅
- ~~M5:标签体系 + 社交（点赞/收藏分组/关注/举报）~~ ✅（私信按用户决策不做）
- ~~M6:历史版本 + 账号注销 + 单位换算 + 非功能项~~ ✅

2026-12-15 补充完成：清缓存覆盖协同草稿、本地草稿有效期 30 天、烹饪页单位后缀动态显示、自定义食材删除引用约束、会话菜品级多人忌口备注（`session_dish_note`）。用户决定不做的项（批零价、导出图片、数据导出、权限矩阵、食材全拼辅助、临时食材有效期）已从里程碑与对账表移除，不再列为缺口。详见 [docs/里程碑计划.md](docs/里程碑计划.md)。

## 文档

- [V1.0 - 产品说明](docs/无定珍V1.0.docx)
- [V1.1 - 功能详述](docs/无定珍V1.1.docx)
- [V1.2 - 全栈开发规格](docs/无定珍V1.2全栈开发规格说明书.docx)
