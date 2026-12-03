# 1.2.0 交付计划与状态（2026-11-30）

本文件把「全面评估」得出的改进项与本次实际交付对齐，作为发版检查表。

## 一、本次已完成

| # | 事项 | 状态 | 说明 |
|---|------|------|------|
| 1 | LICENSE / NOTICE | ✅ | 根目录新增 `LICENSE`（MIT 全文）与 `NOTICE`（第三方依赖 + 商标声明）；pom 的 `<licenses>` 与文件一致 |
| 2 | README 重构 | ✅ | 首屏 15 行内回答「给谁用 / 凭什么选」；新增目录锚点、核心概念、能力矩阵、事件与订阅、配置参考、日志与排错、开发者指引；保留交流群/环境要求/快速开始/第一个插件 |
| 3 | 频道域能力 | ✅ | 新增 `api/ChannelApi` + `model/channel`：频道、子频道、消息、成员、身份组、子频道权限、禁言、公告、精华、表态、日程、私信、论坛、音频、接口权限 |
| 4 | 事件拦截器 | ✅ | `EventInterceptor` + `EventContext`：before 升序、after 逆序、中断、异常隔离；上层不再需要抢 `Events` 注册器 |
| 5 | 可观测性 | ✅ | `QqbotHealthIndicator`（`/actuator/health` 每台机器人状态）+ Micrometer 指标（连接状态 gauge、事件量/耗时/错误/中断）+ 事件链路 MDC |
| 6 | 发送侧重试 | ✅ | `RetryPolicy`：默认 2 次、指数退避 + 抖动、只重试幂等语义（**POST 默认不重试**）；可用 `xuanji.retry.*` 配置 |
| 7 | 异步 API | ✅ | `AsyncBot`（`bot.async()`）：独立有界池，覆盖回复/主动发送/上传，`close()` 回收 |
| 8 | CI / 发布工程 | ✅ | `.github/workflows/ci.yml`（JDK 17/21/25 + Boot 兼容性 + javadoc Pages）、`release.yml`（tag 触发签名发布 + GitHub Release）、`dependabot.yml` |
| 9 | 崩溃兜底增强 | ✅ | 事件链路整体 try/catch、线程池拒绝内联兜底、webhook 分发异常仍回 ACK、事件解析移出收包线程的关键路径已加日志与耗时 |
| 10 | 开发者指南 | ✅ | `docs/guide/10-开发者指南.md`：个人 30 分钟路径 + 企业可观测/弹性/安全/上线检查清单 |
| 11 | 事件目录 / 运行时订阅 | ✅ | `EventCatalog` + `Subscriptions` + `bot.subscriptions()`，支持单选/批量开关与两层语义（协议 intents vs 本地分发） |
| 12 | WS 层可测性 | ⚠️ 部分 | 现有 `GatewaySupervisorTest` 覆盖重连退避；**协议帧构造/close code 决策尚未抽成纯函数**，列为 1.2.0 收尾项 |
| 13 | 启动期并行拉昵称 | ⚠️ 未做 | 现在是逐台串行 `GET /users/@me`；多台时冷启动变慢 |
| 14 | 优雅停机 | ⚠️ 未做 | `Bot.close()` 直接断连并关池，不等待 in-flight 请求 |
| 15 | 重连抖动 / close code 表驱动 | ⚠️ 未做 | 抖动仍 ±300ms，多台同时重连可能撞限 |

## 二、1.3.0 规划（架构收敛，含兜底方案）

| 事项 | 目标 | 兜底方案（在改造完成前） |
|------|------|--------------------------|
| A1 拆分 `Bot` | `Bot` 只做装配与生命周期，能力拆为 `messaging()/media()/groups()/menus()/channel()/connection()/subscriptions()` | 旧方法全部保留为 `@Deprecated` 转发，至少一个次版本内不删；新代码走子门面 |
| A2 静态状态实例化 | `SdkLog` 的 sink/阈值/截断改为 Bot 级 `LogConfig`，静态仅作默认 | 多 Bot 场景当前可通过「不同 Bot 注册不同 sink 后立即切换」勉强隔离，不推荐；单 Bot 无影响 |
| A5 配置对象化 | `BotConfig` builder，Spring 只做绑定 | 纯 Java 用户暂用 `QqbotOptions` + 各 Api 的 setter（如 `apiCall().setRetryPolicy`） |
| C4 WS 协议层测试 | 抽 `GatewayFrames`（Identify/Resume/Heartbeat payload + close code 决策）做纯函数测试 | 现有集成式测试 + 线上日志 `[WS]` 观察 |

## 三、发版前检查

- [x] `./mvnw verify` 全绿（当前 246 用例；GPG 仅在 `-Prelease` 生效）
- [ ] README 的版本号与 pom 一致
- [ ] 打 tag 前确认 `LICENSE` / `NOTICE` 已在仓库根目录（GitHub 会显示 MIT）
- [ ] Release workflow secrets 已配置（GPG / Central）
- [ ] 关闭/更新本轮 `@Deprecated` 清单说明
