# come-often

> 面向周边 3 公里熟客的私域复购小程序，把集章、积分、优惠券、订座与自提下单串成闭环。

## 📋 目录

- [项目简介](#项目简介)
- [界面预览](#界面预览)
- [技术栈](#技术栈)
- [项目结构](#项目结构)
- [环境要求](#环境要求)
- [快速开始](#快速开始)
- [配置说明](#配置说明)
- [部署指南](#部署指南)
- [常见问题](#常见问题)

## 项目简介

项目按 [docs/development-plan.md](docs/development-plan.md) 分阶段实施、每阶段独立验收。M0~M11 及 M12 登录体系、M13 首页改版与排队叫号已交付，M13 未完项按 [docs/milestone-m14.md](docs/milestone-m14.md) 分六个批次（B0~B4）补齐，当前 M0~M14 B4 全部完成，覆盖门店与菜品、购物车与自提订单、支付退款、优惠券、积分等级、预约订座、评价搜索、商家端、数据报表与团购储值。与开发计划的逐条差异见 [deploy/init.md](deploy/init.md)。

十六份验收脚本 `deploy/verify-m1.ps1` ~ `verify-m11.ps1`、`deploy/verify-m13.ps1`、`deploy/verify-m14-b2.ps1` ~ `verify-m14-b4.ps1` 与 `deploy/verify-pay-sim.ps1`（微信支付仿真网关 + M17 支付域联调）串行执行（B4 一次 109 条断言、0 失败），单测 255 个用例全绿。

### 核心功能

- √ 四个工程骨架与 JDK8 构建适配脚本
- √ 统一响应、异常、日志与 Knife4j 在线文档
- √ 51 张表 DDL（含 M13 排队号表、M14 B1 储值 / 套餐 / 核销 6 张表与 M15 内容安全 2 张表）、M1 种子数据与中间件隔离初始化脚本
- √ RabbitMQ 延迟/业务/死信拓扑、库存 Lua 与并发不超发验证
- √ MinIO 后端转存、三端独立视觉 token
- √ 三端登录与 RBAC：code2session、员工 BCrypt 登录、微信绑定与免密登录、统一认证 starter（access 30m + refresh 轮换）、按权限渲染菜单与宫格（M1，M16 换成 auth-starter）
- √ 门店/营业时间/桌台、6 分类 33 道菜、规格加料、每日售罄、预定菜规则、Banner/公告（M2）
- √ 33 张菜品图处理管线（列表图 4:3 且 ≤80KB）、PC 后台 CRUD、顾客端分类页与详情页（M2）
- √ 购物车、确认订单、订单状态机与 PICKUP / DINE_IN 双分支、订单日志、取餐码与到店核销码（M3）
- √ 预定菜提前 24 小时、强制 DINE_IN、200 元定金整单抵扣的硬校验（M3）
- √ MQ 可靠性三件套：本地消息表、未确认消息定时重发、死信落库告警；延迟消息超时取消并回补库存（M3）
- √ PC 后台订单看板 / 消息可靠性面板，顾客端购物车、确认订单与订单分包页（M3）
- √ PayGateway 抽象、微信支付 V3 公钥模式网关（dev 接 wechatpay-v3-sim 仿真网关，异步回调与 `payment_record` 幂等）、退款单与制作中审核态、PC 后台退款审核 Tab（M4，联调入口见 [docs/mock-replacement.md](docs/mock-replacement.md)）
- √ 支付成功 `PAY_SUCCEEDED` 事件经本地消息表投递，供 M5/M6 消费（M4）
- √ 5 类券模板、领券与后台定向发券、卡包三 Tab、30 秒时间窗动态券码（M5）
- √ `CouponVerifyService` 单份核销规则、PC 输码/扫码枪核销台、核销记录与券 ROI（M5）
- √ 线上下单券抵扣与取消退回、首单支付后自动发新人券、券过期提醒延迟消息（M5）
- √ 积分账户与流水、签到 / 分享 / 完善资料发放、订单完成发积分（M6）
- √ 积分抵现「下单冻结 → 支付成功实扣 → 取消/超时回滚」，每日 00:05 过期批处理（M6）
- √ 会员等级按年度消费额与累计积分自动升级，PC 后台等级配置与会员积分查询（M6）
- √ 预约时段库存预生成（capacity 由 store_table 聚合）、Redis Lua + DB 双层防超订（M7）
- √ 预约创建 / 审核 / 取消（2 小时限制）/ 改期（双桶回补）/ 到店签到（R 前缀动态码）（M7）
- √ 延迟消息触发超时 15 分钟 NO_SHOW 并回补容量、提前 1 小时提醒落库（M7）
- √ PC 后台预约管理（日历视图 + 审核 + 桌台看板）、小程序门店列表 / 详情与预约链路（M7）
- √ 一单一评 + 可选单道菜品、评价图上传落 `review_image`、评价发积分与重复提交拦截（M8）
- √ 菜品评分聚合与评价分页、菜品详情页评价区、订单 `canReview` 入口（M8）
- √ `DishSearchService` 右模糊搜索（菜名 / 副标题 / 描述 / 标签）与稳定排序，接口预留换 ES（M8）
- √ 历史订单推荐（最近 3 单、去重、排除下架售罄、仅登录可见）与首页「最近吃过」横滑（M8）
- √ 搜索页与菜品评价列表页、首页搜索入口；Banner 权重与时间窗验收（M8）
- √ 商家端小程序 11 页：工作台、订单看板与详情、扫码、核销结果、核销记录、预约管理、桌台看板、菜品售罄、我的（M9）
- √ `POST /api/merchant/scan/resolve` 统一扫码：券码 / 预约签到码 / 取餐码按码串分流，失败返回可展示原因枚举（M9）
- √ 前台轮询 + 震动的新单提醒、商家端订阅消息埋点与模板缺失时的 `message_record` 降级（M9）
- √ PC 后台经营看板：今日净营收 / 订单数 / 客单价、实时预约看板、今日热销 Top 5（M10）
- √ 数据报表：营收与订单趋势（按日 / 周 / 月）、热销排行、券 ROI、复购率与次日留存、高价值用户（M10）
- √ 四类报表 Excel 导出（EasyExcel 4.0.3，行数上限 300，超限返回 30056）（M10）
- √ `@JobLock` 注解 + AOP 切面接管 11 个兜底任务，抢不到锁直接跳过（M11 起 7 个；M14 B2 过号、B3 沉睡打标 / 券规则、B4 预售上下架）
- √ 补齐库存键按 DB 重建（每日 00:10）、订单自动完成、券过期小时级兜底（M11）
- √ 通知与告警收口到 `NotifySender` 接口，死信与投递失败告警可经接口分页查询（M11）
- √ 三条端到端脚本、RabbitMQ 停机恢复不丢消息、重投不重复发积分（M11）
- √ 交付文档四件：README、部署说明、接口清单、Mock 能力替换清单（M11）
- √ 首页改版：按星期营业时间、取号 / 预约入口、团餐券板块、领券中心、最近吃过（M13）
- √ tabBar 改为首页 / 点餐 / 领券 / 我的；自提预约时间、购物车改为从下弹出的面板（M13）。堂食桌码经 `POST /api/app/store/table/bind` 服务端校验，下单携带 `tableId` 落 `trade_order.table_id`，下单成功后清空绑定（M14 B2）
- √ 排队叫号：顾客取号 / 查号 / 取消、商家端叫号 / 入座（M13）。PC 后台 `/queue` 排队页已接入，叫号经 `NotifySender` 落 `message_record(QUEUE_CALL)`，顾客端前台每 10 秒轮询、离页停止，昨天的等待号由 `queue-expire` 过号任务收口（M14 B2）
- √ 储值账户与流水、档位赠送充值、PC 后台储值管理；下单可用余额抵扣，取消 / 超时 / 退款分别写 `#ROLLBACK` / `#REFUND` 冲销（M14 B3）
- √ 会员价菜品与等级折扣：会员价替换计价基数，折扣独立落 `trade_order.member_discount`，与不可叠加券同单时「券优先」（M14 B3）
- √ 券发放规则（新客 / 生日 / 复购 / 沉睡唤醒）与 `user_coupon.grant_biz_id` 幂等键，沉睡标签每日刷新并支持后台按标签筛选（M14 B3）
- √ 积分兑换菜品：整单用积分结算、下单即已支付，取消走 `#EXCHANGE_ROLLBACK` 退回积分（M14 B3）
- √ 团购套餐：`group_bundle` + 明细独立商品，小程序展示 / 下单 / 商家扫码核销，PC 后台套餐管理；M13 三张团餐券保留为营销券（M14 B4）
- √ 预售定时开售：开售 / 结束时间、独立预售库存、未开售 30081 / 已结束 30082 拦截、`presale-shelf` 每分钟自动上下架；与「提前 1 天预定的预定菜」互不相干（M14 B4）
- √ 指定包间：`store_table.room_type` 三值，预约创建即锁 `reservation.table_id`，PC / 小程序可选具体包间（M14 B4）
- √ 订单核销记录：`order_verify_record` 落核销人、渠道、码串、时间与 `#PICKUP` / `#BUNDLE` 幂等键，顾客端核销记录页；订单列表补四组状态 Tab 与触底分页（M14 B4）
- √ 评价审核：`review.status` 三态 + PC 后台审核页，评分聚合只统计通过评价；先发后审默认通过，被拒绝的评价仍占「一单一评」（M14 B4）

## 界面预览

截图为真实运行画面：顾客端小程序 440×925（2 倍图，按 240 宽展示），PC 后台 1600×800（按 420 宽展示），压缩版放在 `assets/screenshots/`。

### 小程序

| 首页 | 点餐 |
| --- | --- |
| <img src="assets/screenshots/customer-01-home.png" width="240" alt="顾客端首页：营业时间、搜索、取号与套餐入口" /> | <img src="assets/screenshots/customer-02-menu.png" width="240" alt="点餐页：用餐方式选择与菜品分类" /> |

| 菜品详情 | 领券中心 |
| --- | --- |
| <img src="assets/screenshots/customer-03-dish-detail.png" width="240" alt="菜品详情：菜品信息、食材与评价" /> | <img src="assets/screenshots/customer-04-coupon.png" width="240" alt="领券中心：可领取的优惠券列表" /> |

| 储值 | 会员等级 |
| --- | --- |
| <img src="assets/screenshots/customer-05-balance.png" width="240" alt="储值页：充值档位与余额" /> | <img src="assets/screenshots/customer-06-member-level.png" width="240" alt="会员等级页：当前等级、成长值与等级列表" /> |

| 预约订座 | 排队取号 |
| --- | --- |
| <img src="assets/screenshots/customer-07-reservation.png" width="240" alt="预约订座页：日期、时段与桌型选择" /> | <img src="assets/screenshots/customer-08-queue.png" width="240" alt="排队取号页：当前号与前面等待人数" /> |

### 管理后台

| 订单看板 | 菜品管理 |
| --- | --- |
| <img src="assets/screenshots/admin-01-order-board.png" width="420" alt="订单看板：各状态订单与今日净营收" /> | <img src="assets/screenshots/admin-02-dish.png" width="420" alt="菜品管理：分类、价格与售罄开关" /> |

| 排队叫号 | 预约管理 |
| --- | --- |
| <img src="assets/screenshots/admin-03-queue.png" width="420" alt="排队叫号页：等待队列与叫号操作" /> | <img src="assets/screenshots/admin-04-reservation.png" width="420" alt="预约管理：日历视图与桌台看板" /> |

| 数据报表 | 储值管理 |
| --- | --- |
| <img src="assets/screenshots/admin-05-report.png" width="420" alt="数据报表：营收趋势与热销排行" /> | <img src="assets/screenshots/admin-06-balance.png" width="420" alt="储值管理：会员储值账户与流水" /> |

## 技术栈

| 分类 | 技术 | 版本 |
| --- | --- | --- |
| 后端 | JDK + Spring Boot | 17.0.21.1 + 3.5.16 |
| ORM | MyBatis-Plus | 3.5.19 |
| 数据库 | MySQL | 8.0.37 |
| 缓存 | Redis | 6.2.6 |
| 消息队列 | RabbitMQ | 3.8.16（含延迟消息插件） |
| 对象存储 | MinIO Java SDK | 8.5.7 |
| 接口文档 | Knife4j（OpenAPI3） | 4.5.0 |
| 构建工具 | Maven | 3.9.8 |
| 报表导出 | EasyExcel（自带 POI 5.2.5） | 4.0.3 |
| PC 后台 | Vue 3 + Vite 5 + TypeScript + Element Plus + Pinia + ECharts | 3.4.x / 5.4.x / 5.5.x / 2.8.x / 2.2.x / 5.5.x |
| 顾客端小程序 | 微信原生框架（WXML/WXSS/ES2020） | 最低基础库 2.11.1 |
| 商家端小程序 | 微信原生框架 | 最低基础库 2.11.1 |
| 运行时 | Node.js（构建 PC 后台） | 22.22.2 |

## 项目结构

```text
come-often/
├── .vscode/                  # IDE 配置，语言服务器 JDK 与项目编译 JDK 分离
├── assets/                   # README 界面预览截图
│   └── screenshots/          # 顾客端 8 张、PC 后台 6 张压缩图
├── deploy/                   # 中间件初始化、图片管线、M1～M14 验收脚本与说明
│   └── image-pipeline/       # 33 张菜品图裁切调色、SQL 生成、MinIO 上传
├── docs/                     # 文档统一目录：需求、开发计划、视觉基线、菜品素材、交付文档、数据库脚本
│   ├── db/                   # 数据库脚本：DDL、种子数据、增量迁移
│   │   ├── schema.sql        # 51 张表 DDL
│   │   ├── seed-m1.sql       # M1 账号、角色、菜单、权限点种子数据
│   │   ├── seed-m2.sql       # M2 分类、菜品、图片、库存、运营位、桌台种子数据
│   │   ├── migration-m13.sql # M13 增量迁移（排队号表 + 团餐券种子）
│   │   └── migration-m14.sql # M14 增量迁移（B1 的 6 张新表 + 加列 + 菜单权限点，末尾追加 B4 的 trade_order.bundle_id）
│   └── 菜品/                 # 菜品主数据 Excel 与图片素材
├── come-often-parent/        # 后端 Maven 聚合根，mvn 在此目录执行
│   ├── pom.xml               # 父 pom：版本、依赖与注解处理器统一管理
│   ├── come-often-common/    # 统一响应、异常、常量、枚举、工具类
│   │   └── src/main/java/com/comeoften/common/{response,exception,constant,enums,util}
│   ├── come-often-framework/ # 配置、安全、缓存、异常处理、任务切面与三方集成
│   │   └── src/main/java/com/comeoften/framework/{config,security,cache,handler,job,integration,util}
│   └── come-often-server/    # 业务模块与启动类
│       └── src/main/java/com/comeoften/
│           ├── ComeOftenApplication.java
│           ├── auth / balance / bundle / cart / content / coupon / dish / home / member / merchant /
│           │   order / payment / points / queue / reservation / review / stats / store / file
│           │   # 每个业务模块内再分 controller / service / service.impl / mapper / entity / dto / vo
│           ├── message/      # MQ 拓扑、生产者、监听器、本地消息表与死信告警
│           └── ops/          # 定时任务（job）、任务触发（service）与运维接口（controller）
├── come-often-admin/         # Vue3 + Element Plus 商家 PC 后台
├── come-often-miniapp-user/  # 微信原生小程序（顾客端）
├── come-often-miniapp-merchant/ # 微信原生小程序（商家端：工作台、订单看板、扫码核销、预约 / 桌台 / 售罄）
├── logs/                     # 运行日志（按时间与大小滚动）
├── .gitignore                # 白名单式忽略，仅放行代码模块与 assets
└── README.md                 # 本文件
```

## 环境要求

- Windows 11，JDK 17.0.21.1（`%LOCALAPPDATA%\Toolbox\runtime\jdk\store\17.0.21.1+2`），Maven 3.9.8
- Docker 27.1.1；中间件由根目录 `docker compose up -d` 启动（`come-often-*` 容器，独立端口 23306 / 26379 / 25672 / 29000，不改动旧共享容器）
- RabbitMQ 已启用 `rabbitmq_delayed_message_exchange` 插件（compose 已挂载并启用）
- Node.js 22.22.2，微信开发者工具（开发期可用游客模式 `touristappid`）
- VSCode Java 扩展的语言服务器需 JDK 25，Spring Boot Tools 需 JDK 21，均已写入 `.vscode/settings.json`

## 快速开始

### 启动中间件

项目根目录 `docker-compose.yml` 用 `come-often-*` 专属容器、独立端口与独立数据目录（`D:/docker/come-often/...`）编排四个中间件，不改动原有共享容器 `mysql-8.0` / `redis-6.2.6` / `rabbitmq` / `minio`：

| 中间件 | 容器 | 宿主机端口 | 本项目占用 |
| --- | --- | --- | --- |
| MySQL 8.0.37 | `come-often-mysql` | 23306 | `come_often`、`come_often_test` |
| Redis 6.2.6 | `come-often-redis` | 26379 | 库 `1`（`REDIS_DATABASE`），业务键前缀 `comeoften:` |
| RabbitMQ 3.8.16 + 延迟插件 | `come-often-rabbitmq` | 25672 / 25673 | vhost `/come-often`、`/come-often-test` |
| MinIO | `come-often-minio` | 29000 / 29001 | 桶 `come-often`（私有） |

```powershell
docker compose up -d          # 启动（4 个常驻容器，无临时容器）
docker compose ps             # 查看状态
docker compose stop           # 只停容器；恢复用 docker compose up -d
```

4 个常驻容器设置了内存上限：MySQL 2G、Redis 2.5G、RabbitMQ 1.5G、MinIO 1G，合计 7G（≤ 8G，仅开发使用）。

首次启动会自动初始化（幂等，不创建额外容器，日志在主容器 `docker logs`）：

- `come-often-mysql`：首次初始化空数据目录时自动执行迁移脚本，优先从旧 `mysql-8.0`（`host.docker.internal:3306`）导出 `come_often` / `come_often_test` 迁移；旧库不可达时按 `docs/db` 的 schema、M1/M2 种子与 M13~M16 迁移建库。日志见 `docker logs come-often-mysql`。
- `come-often-minio`：启动入口脚本在数据目录为空时从 `D:/docker/minio/data` 拷贝 `come-often` 桶与 `.minio.sys`（首次执行前旧 `minio` 需处于停止状态）。日志见 `docker logs come-often-minio`。
- `come-often-rabbitmq`：启动时加载 `deploy/compose/rabbitmq/definitions.json`，自动创建 `admin` 用户、`/come-often`、`/come-often-test` vhost 与权限（账号固定 `admin` / `123456`）；交换机与队列由后端启动声明。日志见 `docker logs come-often-rabbitmq`。
- Redis 不迁移：缓存与库存键由后端按 DB 重建，登录态在 MySQL 的 `auth_*` 表。

若首次 `up` 时旧 MySQL 未启动，新库会按 `docs/db` 建种子库；之后要补迁旧测试数据，可清空本项目独立数据目录 `D:/docker/come-often/mysql/data` 后重新 `docker compose up -d`（不影响旧库）。旧共享容器时代的 `deploy/init.cmd` 仅作历史参考。

导入的三个初始账号密码均为 `Come@2026`：

| 账号 | 角色 |
| --- | --- |
| `admin` | 超级管理员 |
| `manager` | 店长 |
| `waiter` | 服务员 |

MinIO 私有桶 `come-often` 的旧数据由 `come-often-minio` 启动入口拷贝；全新环境无旧桶时由后端首次上传时自动创建。`docs/db/seed-m2.sql`（6 分类 33 道菜、99 条图片记录、当日库存、Banner/公告、营业时间与桌台）同样在种子初始化时导入，这份 SQL 从 `docs/菜品/菜品.xlsx` 生成，改了 Excel 要先重新生成再初始化：

```powershell
python deploy\image-pipeline\generate_seed.py
python deploy\image-pipeline\process_images.py
```

`process_images.py` 产出 99 张 webp（列表 750×563、详情 750×500、缩略图 320×240）、`output/manifest.json`，以及 `output/preview/contact_sheet.jpg` 拼版。裁切和调色后要看一遍拼版：近方形原图裁成 4:3 会切掉上下约 9%，奶汤类白菜不能被暖调拉黄。管线依赖见 `deploy/image-pipeline/requirements.txt`。

### 后端启动

```powershell
# 1. 进入后端聚合根，pom.xml 在父工程，仓库根不放 pom
cd come-often-parent
# 2. 打包，产物在 come-often-server\target\，-Dfile.encoding 防止中文注释乱码
mvn clean package -Dfile.encoding=UTF-8
# 3. 用 dev Profile 启动，默认监听 8080；启动后可访问 http://localhost:8080/doc.html
java -Dfile.encoding=UTF-8 -jar come-often-server\target\come-often-server-0.0.1-SNAPSHOT.jar --spring.profiles.active=dev
```

构建要求 `JAVA_HOME` 指向 JDK 17，执行前用 `mvn -v` 核对 `Java version`。

### 启动微信支付仿真网关（dev 支付联调）

dev 默认 `comeoften.pay.gateway=wxpay`，支付下单、回调验签解密与退款都走同级目录的 [wechatpay-v3-sim](../wechatpay-v3-sim)，不再使用本地 Mock 网关。仿真网关运行在 Docker 容器内（单容器 `wechatpay-v3-sim`，数据落命名卷 `wechatpay-sim-data`，端口映射到宿主机 `127.0.0.1:18080`）：

```powershell
cd ..\wechatpay-v3-sim
docker compose up -d --build
# 另开终端确认健康：curl http://127.0.0.1:18080/__sim/health
```

> 若改为本机 jar 方式启动仿真网关（不推荐，容器才是联调默认）：`mvn clean package && $env:SIM_ADMIN_TOKEN="dev-admin-token"; java -Dfile.encoding=UTF-8 -jar target\wechatpay-v3-sim-0.1.0.jar`，同时用 `WXPAY_NOTIFY_URL=http://127.0.0.1:8080/api/pay/notify` 覆盖回调地址；容器启动则无需覆盖。

- 后端 dev 默认配置：`base-url=http://127.0.0.1:18080`（容器映射到宿主机 `127.0.0.1:18080`）、`mch-id=1900000001`、`app-id=wx0000000000000001`、私钥/公钥路径默认指向 `../wechatpay-v3-sim/fixtures/dev/`（仿真夹具，非真实凭据）。
- 回调地址默认 `http://host.docker.internal:8080/api/pay/notify`：仿真网关在 Docker 容器内，必须用 `host.docker.internal` 访问宿主机后端（容器内 `127.0.0.1` 是容器自己）；该主机名与端口 8080 均在仿真网关默认白名单内。若仿真网关改回本机 jar 运行，用 `WXPAY_NOTIFY_URL=http://127.0.0.1:8080/api/pay/notify` 覆盖。
- 小程序支付：`POST /api/app/order/{orderNo}/pay` 只做 V3 预下单并返回 `payParams`，订单保持 `CREATED`；dev 环境由 `POST /api/dev/pay/success` 推进仿真订单/充值单支付并等待真实加密回调入账，生产环境由小程序 `wx.requestPayment` 调起支付后轮询订单状态。取消/超时订单在本地取消前先调渠道关单。
- 退款异步状态机：申请/审核通过后订单进入 `REFUND_PROCESSING`、退款单状态 3；渠道 `REFUND.SUCCESS` 回调或 `payment-compensate` 查单后落 `REFUNDED`，`ABNORMAL/CLOSED` 落 `REFUND_ABNORMAL`；余额抵扣部分仅在渠道退款成功后原路退回。
- 储值充值：`POST /api/app/balance/recharge` 创建充值单并预下单返回 `payParams`（`payChannel=WXPAY_V3`），回调校验金额后幂等入账本金与赠送；`GET /api/app/balance/recharge/{rechargeNo}` 查询状态（0 待支付 / 1 已支付 / 2 已关闭）。旧同步 Mock 入账已移除。
- `payment-compensate` 定时任务（`comeoften.job.payment-compensate-cron` 默认每分钟，可 `POST /api/admin/job/payment-compensate/run` 手动触发）：扫描待支付订单查单入账、退款中记录查单/重试、待支付充值单查单/关单。
- 迁移：已有库执行 `docs/db/migration-m17-pay.sql`（`refund_record` 扩展字段 + 新建 `recharge_order`），新库 `docs/db/schema.sql` 已同步。
- 手动推进一笔仿真订单：`curl -X POST http://127.0.0.1:18080/__sim/orders/{orderNo}/pay -H "X-Sim-Project: demo" -H "X-Sim-Token: sim_demo_token_7f3c9a2e5b1d4c60"`；查询回调尝试：`GET /__sim/callbacks?outTradeNo={orderNo}`（同样带项目头）。
- 端到端验证脚本：`powershell -ExecutionPolicy Bypass -File .\deploy\verify-pay-sim.ps1`（需后端与仿真网关均已启动）。

### 管理后台

```powershell
# 1. 进入 PC 后台工程
cd come-often-admin
# 2. 按 package-lock.json 锁定版本安装依赖
npm ci
# 3. 启动开发服务器，浏览器访问 http://localhost:5173（/api 代理到后端 8080）
npm run dev
# 4. 编译生产包到 dist\，由 Nginx 托管
npm run build
```

### 小程序

两个小程序都是微信原生框架，无 `package.json`，不需要安装 npm 依赖：

```text
1. 打开微信开发者工具，导入 come-often-miniapp-user 目录，AppID 用 wxa4bcf3ff846e14d3（开发期测试号）
2. 点「编译」在模拟器预览；接口地址在 config/env.js，默认 dev 指向 127.0.0.1:8080
3. 商家端同理导入 come-often-miniapp-merchant 目录；上线前改用独立企业主体 AppID
```

真机预览需在微信开发者工具点「预览」扫码，且手机与后端同网段；接口地址不可达时检查 `config/env.js` 的 `CURRENT_ENV`。

## 配置说明

| 配置项 | 说明 | 默认值 |
| --- | --- | --- |
| `spring.profiles.active` | 激活的 Profile | `dev` |
| `spring.datasource.url` | MySQL 连接 | `jdbc:mysql://127.0.0.1:23306/come_often` |
| `spring.redis.host` / `spring.redis.port` | Redis 连接 | `127.0.0.1` / `26379` |
| `spring.rabbitmq.virtual-host` | 项目专用 vhost | `/come-often` |
| `spring.rabbitmq.publisher-confirm-type` | 发布确认 | `correlated` |
| `spring.rabbitmq.listener.simple.acknowledge-mode` | 消费确认；`rabbitmq-reliability` 禁止 manual | `auto` |
| `spring.rabbitmq.listener.simple.retry.stateless` | 事务消费者每次重试开新事务 | `false` |
| `comeoften.order.pay-timeout-seconds` | 待支付超时秒数，下单发延迟消息；`ORDER_PAY_TIMEOUT_SECONDS` 覆盖 | `900` |
| `comeoften.mq.retry-interval-ms` | 未确认消息补偿扫描间隔（毫秒）；`MQ_RETRY_INTERVAL_MS` 覆盖 | `60000` |
| `comeoften.mq.pending-timeout-seconds` | PENDING 超过该秒数进入重发；`MQ_PENDING_TIMEOUT_SECONDS` 覆盖 | `60` |
| `comeoften.mq.max-retry` | 最大重发次数，超过转 FAILED + 告警；`MQ_MAX_RETRY` 覆盖 | `3` |
| `mybatis-plus.global-config.db-config.id-type` | 主键策略 | `ASSIGN_ID` |
| `comeoften.minio.*` | MinIO 端点、凭据、桶 | `http://127.0.0.1:29000` / `admin` / `12345678` / `come-often` |
| `app.auth.secret` | 三端共用的 HS256 密钥，不少于 32 字节；由 `AUTH_SECRET` 注入，缺失或过短启动即失败 | dev 内置占位串 |
| `app.auth.clients.*` | 三个端的认证路径、登录方式与有效期：admin 30m/2h/8h，app 与 merchant 30m/7d/7d | 见 `application.yml` |
| `app.auth.permit-paths` | 免认证回调路径，正式只放 `/api/pay/notify`，dev 额外放 `/api/dev/pay/**`（仿真支付推进）；验签仍由业务保证 | 见配置 |
| `app.auth.captcha.enabled` | 本期关闭滑块，登录失败只走递增封禁（40111） | `false` |
| `app.auth.long-to-string` | 关闭全局 `Long`→字符串，沿用项目逐字段 `@JsonSerialize` 口径 | `false` |
| `comeoften.wx.mock-enabled` | 是否走 Mock code2session，dev 无需 AppSecret | `true` |
| `comeoften.wx.appid` / `secret` | 真实小程序凭据，关闭 Mock 后必填 | `touristappid` / 空 |
| `comeoften.pay.gateway` | 支付网关；dev 默认 `wxpay` 接 wechatpay-v3-sim 仿真网关，真实商户换环境变量 | `wxpay` |
| `comeoften.pay.wxpay.*` | 仿真网关地址、AppID、商户号、证书序列号、APIv3 密钥、公私钥路径、公钥 ID、支付/退款回调地址、仿真项目凭据；均可用 `WXPAY_*`（含 `WXPAY_REFUND_NOTIFY_URL`）/ `SIM_PROJECT_*` 覆盖 | 见 `application-dev.yml`（仿真夹具） |
| `comeoften.coupon.code-secret` | 动态券码 HMAC-SHA256 密钥；`COUPON_CODE_SECRET` 覆盖，生产必须注入 | dev 内置长字符串 |
| `comeoften.coupon.expire-remind-ahead-hours` | 券过期提醒提前量（小时）；`COUPON_EXPIRE_REMIND_AHEAD_HOURS` 覆盖 | `24` |
| `comeoften.coupon.newcomer-template-id` / `newcomer-template-name` | 新人券模板：优先按 ID 匹配，留空按名称匹配发放中的同名模板 | 空 / `新人无门槛券` |
| `comeoften.points.order-earn-rate` | 每消费 1 元获得积分；`POINTS_ORDER_EARN_RATE` 覆盖 | `1` |
| `comeoften.points.exchange-rate` | 多少积分抵 1 元；抵现后订单至少保留 0.01 元；`POINTS_EXCHANGE_RATE` 覆盖 | `100` |
| `comeoften.points.sign-in-points` / `share-points` / `profile-points` / `review-points` | 签到、分享、完善资料、评价的发放额度；评价额度在 M8 生效，`biz_id` 为评价 ID | `5` / `5` / `20` / `10` |
| `comeoften.points.valid-days` | 积分有效期（天），写入 `points_record.expire_at`；`POINTS_VALID_DAYS` 覆盖 | `365` |
| `comeoften.points.expire-cron` / `expire-batch-size` | 每日过期批处理 cron 与单批条数；`@JobLock` 做单实例互斥 | `0 5 0 * * ?` / `200` |
| `comeoften.order.auto-complete-hours` / `auto-complete-batch-size` | `READY` 超过该小时数未取餐自动完成，单批条数；`ORDER_AUTO_COMPLETE_HOURS` 覆盖 | `24` / `200` |
| `comeoften.job.stock-rebuild-cron` | 三类库存键按 DB 重建的 cron | `0 10 0 * * ?` |
| `comeoften.job.order-auto-complete-cron` | 订单自动完成任务的 cron | `0 5 0 * * ?` |
| `comeoften.job.coupon-expire-cron` | 券过期提醒小时级兜底的 cron | `0 0 * * * ?` |
| `comeoften.job.presale-shelf-cron` | 预售到点自动上架 / 结束自动下架的 cron；只处理配了预售时间窗的菜品（M14 B4） | `0 * * * * ?` |
| `comeoften.job.payment-compensate-cron` | 支付域补偿任务 cron：待支付查单、退款查单/重试、待支付充值单查单关单（M17） | `0 * * * * ?` |
| `comeoften.coupon.expire-fallback-batch-size` | 券过期兜底的单批条数 | `200` |
| `comeoften.notify.channel` | 通知通道：`log` 落库 + 日志；`wx-subscribe` 为订阅消息骨架（同样降级落库）；`NOTIFY_CHANNEL` 覆盖 | `log` |
| `comeoften.notify.wx-subscribe-template-id` | 订阅消息模板 ID，只影响日志里的 `templateConfigured` | 空 |
| `comeoften.reservation.days-ahead` | 可预约未来天数（含当天），时段库存按 天数 × 时段 × 桌型 预生成；`RESERVATION_DAYS_AHEAD` 覆盖 | `7` |
| `comeoften.reservation.time-slots` | 开放预约的时段，逗号分隔 HH:mm；`RESERVATION_TIME_SLOTS` 覆盖 | `11:00`～`20:00` 共 13 个 |
| `comeoften.reservation.table-types` | 开放预约的桌型；`RESERVATION_TABLE_TYPES` 覆盖 | `HALL_CARD,PRIVATE_SMALL,PRIVATE_LARGE` |
| `comeoften.reservation.cancel-limit-hours` | 距预约不足该小时数不可取消，返回 30045 | `2` |
| `comeoften.reservation.no-show-minutes` | 预约时刻过后多少分钟未签到置 NO_SHOW，延迟消息按此投递 | `15` |
| `comeoften.reservation.remind-ahead-minutes` | 预约前多少分钟发提醒延迟消息 | `60` |
| `comeoften.reservation.auto-confirm` | 下单后是否自动确认；`false` 时停在 PENDING 等后台审核 | `true` |
| `comeoften.reservation.no-show-scan-cron` / `no-show-scan-batch-size` | 未到店兜底扫描 cron 与单批条数（实时仍走延迟消息） | `0 */5 * * * ?` / `200` |
| `comeoften.merchant.subscribe-template-id` | 商家端「新订单提醒」订阅消息模板；留空时降级为落 `message_record` + 日志 | 空 |
| `comeoften.stats.export-max-rows` | 报表 Excel 单次导出行数上限，超过返回 30056；`STATS_EXPORT_MAX_ROWS` 覆盖 | `300` |
| `comeoften.snowflake.worker-id` / `datacenter-id` | 多实例雪花节点号 | `0` / `0` |
| `spring.servlet.multipart.max-file-size` / `max-request-size` | 上传体积上限，容纳菜品原图 | `20MB` |
| `config/env.js` 的 `CURRENT_ENV` | 小程序接口环境 | `dev` |
| `config/env.js` 的 `SERVER_BASE_URL` | 小程序访问后端根地址（dev 支付推进接口使用） | `http://127.0.0.1:8080` |
| `config/env.js` 的 `FILE_BASE_URL` | 小程序图片只读地址 | `http://127.0.0.1:8080/api/public/file` |

凭据全部支持环境变量覆盖，生产环境不要沿用 dev 默认值。

## 部署指南

```powershell
cd come-often-parent
mvn clean package -Dfile.encoding=UTF-8
java -Dfile.encoding=UTF-8 -jar come-often-server/target/come-often-server-0.0.1-SNAPSHOT.jar --spring.profiles.active=prod
```

运行日志在仓库根 `logs/app.log`（从仓库根启动）或 `come-often-parent/logs/app.log`（从父工程目录启动），按时间与大小滚动。生产环境还需 HTTPS 与已备案域名、独立部署的中间件、微信支付 V3 证书与每日对账、短信与订阅消息资质，详见开发计划第十章。

中间件准备、环境变量清单、启动自检、日常运维（消息面板 / 兜底任务补跑 / 库存重建）、升级回滚与故障排查见 [docs/deployment.md](docs/deployment.md)。接口清单见 [docs/api-list.md](docs/api-list.md)，Mock 能力替换清单见 [docs/mock-replacement.md](docs/mock-replacement.md)，规范整改后有意保留的偏差见 [docs/spec-deviations.md](docs/spec-deviations.md)；启动后可访问 `http://localhost:8080/doc.html` 查看 Knife4j 在线文档。

## 常见问题

**Q: 本机装了多个 JDK，构建到底用哪个？**
A: 只看 `mvn -v` 输出的 `Java version`，必须是 17。`.vscode/settings.json` 里给语言服务器保留的 JDK 21/25 与构建无关，二者是不同进程。

**Q: 启动日志报 RabbitMQ vhost 不存在，或连不上 `come_often` 库？**
A: 先在仓库根执行 `docker compose up -d`，确认 `docker compose ps` 里 4 个 `come-often-*` 容器均为 healthy，再看主容器日志 `docker logs come-often-mysql` / `docker logs come-often-rabbitmq`。

**Q: 直接把 `schema.sql` 通过 PowerShell 管道喂给 `mysql` 出现中文乱码？**
A: 走 `come-often-mysql` 首次启动的自动初始化（日志见 `docker logs come-often-mysql`），或把 SQL `docker cp` 进 `come-often-mysql` 后用容器内重定向导入，绕开宿主终端编码。

**Q: 商家端小程序和顾客端能共用一个 AppID 吗？**
A: 开发期可以，openid 相同不影响功能验证。上线前商家端必须换成独立 AppID（企业主体，内部管理工具类目）。

**Q: 没有微信 AppSecret，M1 的登录怎么跑通？**
A: dev 默认 `comeoften.wx.mock-enabled=true`，`MiniAppClient` 走 `MockMiniAppClient`：顾客端手输手机号直接作为 `phoneCode`，商家端把持久化的 `mockKey` 与随机串拼成 `code`（`<key>#<时间戳>`），既满足 auth-starter 的一次性 code 校验，又让 openid 保持稳定。拿到真实 AppID/AppSecret 后把该开关设为 `false` 并配置 `WX_APPID` / `WX_APPSECRET`，改用 `WxJavaMiniAppClient`，业务代码不用改。

**Q: 清空 `wx_openid` 后，商家端 token 会立刻失效吗？**
A: 不会立刻失效。auth-starter 的账号状态只剩「启用/停用」两态，60 秒缓存生效，`/auto-login` 已并入 `/api/merchant/auth/login` 的 `wechat_openid` grant；解绑后重新免密登录会失败（401），但已签发的 access 最长 30 分钟仍可用，refresh 撤销后彻底失效。

**Q: `doc.html` 里看不到 `/auth/login`、`/auth/refresh`？**
A: auth-starter 的认证端点是启动后动态注册的，springdoc 在上下文刷新时已扫描完，抓不到这些映射；`/auth/info`、`/auth/menus` 这类业务端点照常可见。登录/刷新/登出的报文契约以 `docs/auth-standard.md` 第 14 章为准。

**Q: 三个端各自的登录报文是什么？**
A: 统一 `POST {path}/login`，body 为 `{grantType, username, password, phoneCode, code, deviceId}`：后台 `grantType=password`；顾客小程序 `grantType=wechat_phone`（`phoneCode` 来自 `getPhoneNumber`）；商家小程序首次 `password_wechat_bind`、之后 `wechat_openid`。续期用 `POST {path}/refresh`（`refreshToken` + `deviceId`），登出用 `POST {path}/logout`。

**Q: 员工离职或换绑微信后，已登录的 token 会立刻失效吗？**
A: 停用账号（`sys_user.status=0`）60 秒内生效，access 与 refresh 都会被拒（40105）。**只清空 `wx_openid` 不会撤销已签发会话**：业务侧没有解绑接口，会话撤销依赖账号状态；需要立即踢登时，先停用账号，必要时手工删 `auth_refresh_token` 中该用户的族并清 `auth:ver:{userId}`。

**Q: 后台的 refresh token 存在浏览器哪里？**
A: 本项目三端统一用 body transport，access 与 refresh 都落在 `sessionStorage`（关标签即失效），这是与 `docs/auth-standard.md` §15.1「admin 用 HttpOnly Cookie」不同的已知偏差；若后续要按标准做，把 admin client 的 `transport` 改成 `cookie`、前端登录/刷新/登出加 `credentials: include` 即可，其余代码不用动。

**Q: 小程序里菜品图为什么不显示？**
A: 图片走 `GET /api/public/file?objectKey=...` 匿名只读通道。`/api/public/**` 在认证链上固定 `permitAll`，服务端只放行 `dish/`、`banner/`、`review/` 前缀并拒绝路径穿越。先执行 `python deploy\image-pipeline\upload_images.py` 把产物传进 MinIO 桶；换域名时改 `come-often-miniapp-user/config/env.js` 的 `fileBaseUrl`，DB 里的 objectKey 不用动。

**Q: 后台改了库存，顾客端多久生效？**
A: 立即。设置备货或一键售罄在 DB 事务提交后重置 `comeoften:dish:stock:{storeId}:{dishId}:{yyyyMMdd}`，key 带 48 小时 TTL；DB 的 `remain` 是最终事实源，下单前校验直接读 DB。每日 00:10 由 `stock-rebuild` 任务按 DB 把三类库存键（菜品余量 / 券模板余量 / 时段占用）全量拉回，Redis 重启或漂移最多影响一天；要立刻纠正可调 `POST /api/admin/job/stock-rebuild/run`。

**Q: 后台新建菜品时没填当日备货会怎样？**
A: 默认按 50 份初始化。M3 下单前若发现 Redis 库存键不存在，会按 DB 的 `remain` 重建（带 48 小时 TTL），不会误判售罄；没有当日库存记录的菜品按「不限量」处理，与 M2 的下单校验一致。

**Q: 含预定菜的订单，200 元定金到底怎么算？**
A: 定金 = `min(200, 整单金额)`，是整单金额的一部分，不额外加收。`payAmount` 仍是整单应付，小程序先付定金即转 PAID，尾款 `payAmount − depositAmount` 到店付。含预定菜的订单由服务端强制为 `DINE_IN`，到店时间必须晚于当前 24 小时。M4 起 `/pay` 走 `PayGateway` 预下单，Mock 回调入账只记已收的 200 元；退款时同样只退这 200 元，未收的 38 元尾款不退，且按计划 4.7 只能由商家后台主动发起（顾客端申请返回 30021）。

**Q: 待支付订单多久自动取消？验收脚本为什么几秒就能看到？**
A: 默认 900 秒，可用 `ORDER_PAY_TIMEOUT_SECONDS` 覆盖。延迟消息到点触发取消，同时回补 DB 与 Redis 库存。`verify-m3.ps1` 不改全局配置，而是调 `POST /api/admin/order/{orderNo}/resend-timeout?delaySeconds=3` 补发一条短延迟消息走同一消费链路；消费端按订单幂等，自动消息与补发消息不会重复回补。

**Q: 下单用积分抵现，钱从哪一步扣？订单超时或取消会退回来吗？**
A: 下单时写一条 `FREEZE` 流水并用带余额条件的 `UPDATE` 扣减 `points_account.balance`，同时落 `trade_order.points_amount / points_used` 快照；支付成功后这条流水 CAS 改成 `USE` 并累加 `total_used`，余额不再变动；取消或超时写一条 `ROLLBACK` 流水把积分加回余额。`balance = Σ change_amount` 恒成立，可直接对账。抵扣比例在 `comeoften.points.exchange-rate`（默认 100 分抵 1 元），且抵扣后订单至少保留 0.01 元，避免 0 元支付。

**Q: 等级什么时候变？为什么后台把门槛调高了会员等级没掉？**
A: 等级在「订单完成」消息的消费者里算，按本自然年已支付且未取消 / 未退款的实付总额与 `points_account.total_earned` 双条件判定，取同时达标的最高档。规则只升不降：降级会牵涉已发权益，计划未定义，所以调高门槛后已有等级不会回退。等级折扣率当前只作权益展示，未参与订单金额计算（见 `deploy/init.md` 差异 67）。

**Q: 手动重投同一条订单完成消息，会不会重复发积分？**
A: 不会。消费端先按 `messageId` 走 Redis 去重，最终判据是 `points_record.uk_points_idempotent(member_id, biz_type, biz_id)` 唯一索引，`biz_id` 为 `{orderNo}#EARN`。`verify-m6.ps1` 每次重投前会先删掉 Redis 幂等键，专门验证数据库这一层，重投 3 次流水仍是 1 条。

**Q: 小程序里预约时段全是空的怎么办？**
A: 时段是运行时数据，`init.cmd` 不会生成。现在由 `reservation-slot-generate` 兜底任务每日 00:00 按未来 N 天滚动预生成（cron 可用 `JOB_RESERVATION_SLOT_GENERATE_CRON` 覆盖），不需要人工点按钮。新增门店、调整桌型或任务漏跑时可手动补跑：`POST /api/admin/job/reservation-slot-generate/run`；只补单店用 PC 后台「预约管理 → 生成时段库存」（`POST /api/admin/reservation/slot/generate`）。生成走 `uk_slot` 幂等 upsert，重复执行不会重置已占用容量。

**Q: 并发抢同一个时段会不会超订？Redis 与 DB 不一致时以谁为准？**
A: 不会。Lua `tryOccupy` 先原子判 `booked + n <= capacity`，DB 再用 `booked + 1 <= capacity` 的条件更新兜底，任一失败立即回补 Redis 并返回 30041。DB 的 `reservation_slot.booked` 是最终事实源；Redis 键缺失（重启 / 过期）时会按 DB booked 重建，`POST /api/admin/reservation/slot/rebuild` 可全量对齐。

**Q: 预约改期后，旧的超时消息会不会把新预约置成未到店？**
A: 不会。延迟消息里带投递时的 `reserveAtMillis`，消费者比对当前预约时刻，不一致就直接丢弃；改期会同时投新的超时与提醒消息。延迟插件不支持撤回消息，所以靠这个字段而不是撤回。

**Q: 搜索为什么搜不到菜名中间的字？为什么不直接上 MySQL FULLTEXT？**
A: 按 `db-spec` 与已定口径，搜索只做右模糊（`LIKE 'kw%'`），命中菜名、副标题、描述与标签，禁止 `LIKE '%kw%'` 全模糊——那类查询用不上索引，数据量一大就拖垮库。所以输入「烧肉」搜不到「红烧肉」，要搜词中或词尾只能等换 Elasticsearch。查询条件全部收在 `DishSearchService` 实现里，Controller 与页面只依赖接口和 `PageResult<DishListVO>`，换实现时不动契约。

**Q: 评价图为什么只有 3 张？宽 320 是服务端裁的吗？**
A: 接口与页面都限制 3 张、单张 3MB。服务端**不做图片处理**，只校验 `review/` 前缀、图片类型与对象是否存在；端上先用 `wx.compressImage`（quality 80）压一次再 `wx.uploadFile`，所以桶里的图不一定精确 320 宽。要把压缩强制放到服务端，需另接图片处理管线，M8 刻意没做。

**Q: 商家端扫码要选「券核销」还是「签到」吗？三码怎么区分？**
A: 不用选。商家端只有一个扫码按钮，`POST /api/merchant/scan/resolve` 按码串分流：`C` + 6 位短序号 + 10 位签名是券码、`R` + 预约单号 + 10 位签名是签到码、`A001`~`D999` 是取餐 / 到店核销码。计划 3.12 写的 `P` 前缀没有采用——M3 已按 3.3 生成 `A###`（自提）与 `D###`（到店），再造一个 `P` 等于多一种不存在的码。失败也是 HTTP 200 + `success=false`，附 `failReason` 与可直接展示的文案。

**Q: 真机上商家扫顾客的券码扫不出来？**
A: 顾客端券码页目前只显示分组文本码，没有渲染二维码（M5 差异 52 留到 M9，M9 也未补：二维码需要二维码库或后端出图，属新增依赖）。验收走接口直传码串，PC 后台「核销台」手输仍是可用主路径。要给真机演示补二维码，加渲染即可，不用改后端接口。

**Q: 商家端退到后台后收不到新订单提醒？**
A: 订阅消息是**一次性订阅**，必须员工在点「接单」时授权一次；没有模板 ID 时后端只落 `message_record(MERCHANT_NEW_ORDER)` 并打日志（`comeoften.merchant.subscribe-template-id` 留空即此路径）。前台则靠 10 秒轮询 + 震动 + 顶部提示条，退到后台只能靠订阅消息，这是平台硬约束，M11 再接真实发送。

**Q: 兜底任务会不会在两个实例上同时跑？停掉 RabbitMQ 期间下的单会丢吗？**
A: 都不会。任务方法标 `@JobLock`，锁是 Redis `SETNX + TTL`（键 `comeoften:job:lock:{任务名}`），抢不到锁**直接跳过**、不排队；cron 与手动补跑共用同一把锁，并发触发时只有一个真正执行（单测 `JobLockAspectIntegrationTest` 用 8 路并发验证）。Redis 整个不可用时按 fail-open 处理——任务照常执行，因为它们都按 DB 条件幂等（状态 CAS、唯一索引、比对后写入），一次缓存抖动不该让兜底能力整体停摆。

MQ 停机期间下单：业务事务照常提交，本地消息表里的记录停在 `PENDING`（付款接口也不会失败），`publisher-returns` / confirm 拿不到确认就交给每分钟的补偿任务；broker 恢复后重发至 `SENT`。`verify-m11.ps1` 用真实的 `docker stop/start rabbitmq` 跑这条链路：停机期间 4 条消息全 `PENDING` 且业务成功，恢复后全部 `SENT`、无 `FAILED`/`DEAD`。

**Q: 死信和投递失败的告警在哪儿看？**
A: 落 `message_record(MQ_ALARM)`，`GET /api/admin/mq/message/alarm`（`order:manage`）分页查，只暴露告警类型；消息本身的状态在 `GET /api/admin/mq/message?status=DEAD|FAILED`，可对 `messageId` 人工重放。M11 修了两个会让告警失真的问题：死信消费者此前用的是 JSON 容器工厂，无法反序列化的毒消息在调用监听器之前就抛异常，告警根本没落库；延迟交换机在消息到期前的 returned 回调（replyCode 312）被当成投递失败，导致每条延迟消息都多一条假 FAILED。现在死信走 `SimpleMessageConverter` 原始字节通道，延迟消息的 returned 只记 warn、不改状态（差异 155、157、171）。

**Q: 报表净营收和 M6 的年度消费额、M9 工作台的今日营收为什么对不上？**
A: 三套口径是刻意分开的。报表现行口径是**净额**（已支付 − 已退款，退款按原订单 `paid_time` 冲减），M6 年度消费额与 M9 工作台营收仍按 `pay_amount` 全额汇总、不扣部分退款（见 `deploy/init.md` 差异 67 与 M6 已知局限）。改动营收口径会牵动等级判定与已经验收的商家端数字，所以只在报表侧收敛。

**Q: 为什么报表按 `paid_time` 的自然日分桶，而不是取餐码用的 `biz_date`？**
A: 取餐码的 `biz_date` 是**营业日**，用来保证「同店同营业日取餐码不重复」，跨零点仍算前一天的生意；报表是**资金口径**，一笔 23:59 支付的单应该记在支付当天，否则跨零点当天的营收会忽然变负。两者服务不同目的，刻意不统一，差异见 `deploy/init.md` 第 138 条。
