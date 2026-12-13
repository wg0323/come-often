# 规范整改偏差台账

按 `springboot-spec`、`backend-stack`、`doc-writing`、`wx-miniapp-spec` 整改后仍存在的已知偏差，均为有意保留或待单独立项，不是遗漏。本文从项目自述文件中迁出，集中记录这类取舍，改动相关模块时按需回看。

| 项 | 现状 | 原因与后续 |
| --- | --- | --- |
| 数据库脚本位置 | 仍在 `docs/db/`，未迁到仓库根 `db/` | 本轮明确不做；`docs/` 也不在 `.gitignore` 白名单，脚本暂未纳入版本库 |
| `docs/`、`deploy/` 未被版本控制 | `.gitignore` 白名单式忽略根目录，只放行四个代码模块 | 需补 `!/db/`、`!/docs/`、`!/deploy/` 三条后才可提交，本轮未做 |
| `deploy/` 含运行产物 | `*.out`、`*.err`、`*.tmp.json` 与验收脚本混放 | 运行产物应移入 `logs/` 或删除，本轮未做 |
| `docs/菜品/` | 中文目录，存菜品 Excel 与图片 | 图片素材应归 `assets/`，目录名应英文，本轮未做 |
| `ErrorCode`、`ClientType` | 未按 `*Enum` 后缀改名 | 分别被 64 / 14 处引用，且语义为错误码与客户端类型，保留原名 |
| `ops/job`、`message/listener` 子包 | 规范固定子包清单里没有 `job`、`listener` | 定时任务依赖各业务 Service、监听器跨域编排，均无法下沉 framework，保留为模块子包 |
| 认证体系 | 已接入自研 auth-starter（`com.example.auth:auth-web`）：access 30m + 不透明 refresh 轮换、会话上限、限流与审计；业务只实现 `PrincipalLoader`/`AuthStateProvider`/`WeChatAuthClient` 并桥接 `LoginUserHolder` | 门店归属不在 token 中，由 `StoreResolver` 按 userId 缓存解析；`@RequirePerm` 与 122 处注解保持不变 |
| 日志目录 | `logback-spring.xml` 用相对路径 `logs/` | 从仓库根启动落 `logs/`，从 `come-often-parent/` 启动落 `come-often-parent/logs/`，未固定路径 |
| 模块工具包命名 | 阶段 2 新建的 13 个 `utils` 包已合并为 `util` | `springboot-spec` 写 `utils`、`java-spec` 要求包名单数，按单数收敛；与存量和 common/framework 对齐 |
| 核销渠道文案 | 券与订单两份 `VerifyChannel` 合并后，`ADMIN_INPUT` 文案统一为「PC 后台确认」 | 展示文案统一，落库编码未变；原券侧为「PC 后台输码」 |
| 评价内容安全 | 已接本地 DFA 词库（BLOCK/REVIEW/ALLOW + 发布热更新），未接微信 `msgSecCheck` / 图片审核 | 本地词库只能兜住常见违规与变体；UGC 上线仍需接微信内容安全（需公网回调与 access_token） |
| 待审评价的积分 | 命中 REVIEW 转 `PENDING` 后积分照发，审核拒绝不扣回 | 保持既有积分口径不变，避免因审核状态改变发放规则；如需扣回另立项 |
