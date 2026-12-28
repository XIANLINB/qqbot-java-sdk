# 更新日志

本项目遵循 [语义化版本](https://semver.org/lang/zh-CN/)。

## 1.1.7 — 2026-12-29

本版对齐官方 API v2 至 **2026-12-25**，补齐戳一戳事件字段。官方变更记录本轮仅写
“优化错误码描述”，但单聊、群 @、群全量三个消息事件页面在 2026-12-25 新增了
`message_type=104`（戳一戳）、`content` 戳一戳文案与 `nudge` 对象。

### 新增

- **戳一戳模型**：新增 `Nudge`（`from`、`to`、`action`）与 `NudgeUser`
  （`id`、`username`、`user_openid`、`member_openid`、`member_nickname`、
  `union_openid`、`bot`、`is_you`）；`Nudge.MESSAGE_TYPE=104`。
- **三个消息事件**：`C2cMessageCreate`、`GroupMessageCreate`、`GroupAtMessageCreate`
  新增 `nudge` 字段，并补充 `isNudge()`、`nudgeFrom()`、`nudgeTo()`、`nudgeAction()`。
  内部 `MessagePayload` 同步透传 `nudge`。
- **用户辅助**：`NudgeUser` 提供 `isBot()`、`isSelf()`、`displayName()`、`openid()`；
  `displayName()` 群昵称优先，`openid()` 群聊优先 `member_openid`、单聊使用 `user_openid`。
- **事件日志**：`message_type=104` 的消息预览标记为 `[戳一戳]`。

### 兼容

- 保留 `C2cMessageCreate` 10 参数旧构造器和群消息 14 参数旧构造器，旧代码无需修改。
- `isNudge()` 在 `message_type==104` 或 `nudge` 存在时为 `true`；非戳一戳消息各便捷方法返回 `null`。
- 官方目前只在事件接收侧提供戳一戳字段，没有机器人主动发送戳一戳的 REST 接口；
  SDK 仅提供接收识别，不新增回戳 API。

### 页面级复核

- 2026-12-25 同步更新的错误码、API 调用指南与群管理 API 页面：错误码描述、重试规则和重点错误
  场景说明已在 1.1.6 对齐；发送群聊消息、群成员、群黑名单、群信息、机器人群内状态、群公告
  的响应字段与 SDK 现有模型一致，无需新增字段。
- 官方 API v2 页面（sitemap）当前最新更新日期仍为 2026-12-25。

### 文档与验证

- README、SDK-GUIDE、examples 和 pom 版本更新为 1.1.7；README 补充戳一戳专项说明和示例，
  SDK-GUIDE 补充 `Nudge` / `NudgeUser` 模型与用法。
- 新增官方三个事件页面示例的解析回归测试，覆盖群/单聊 OpenID、昵称、`bot` / `is_you`、
  非戳一戳消息、旧构造器兼容和缺失字段。
- 全量测试 **360** 项，0 失败；Maven 打包、sources、javadoc 全部成功。

## 1.1.6 — 2026-12-29

本版对齐官方 API v2 至 **2026-12-25**。官方在 2026-12-23 下线频道日程接口，并在
2026-12-25 优化当前有效错误码描述；本版只标记废弃、保持 1.x 调用兼容，不删除旧 API。

### 对齐

- **频道日程接口下线**：官方 2026-12-23 下线获取日程列表、获取日程详情、创建日程、
  修改日程、删除日程。`ChannelApi` 和 `ChannelActions` 对应方法保留并标记 `@Deprecated`；
  `ChannelModels.Schedule` 保留供旧调用编译。
- **错误码描述**：按官方 2026-12-25 当前有效错误码表同步 41 条业务错误描述，并更新
  `40034105`、`40034106`、`40034108`、`40034109`、`40011028`、`40034101`、
  `40054004`、`40054013` 等排查提示。
- **关键错误码补齐**：新增 `40011023`、`40011036`、`40034145`、`40034146` 的中文说明；
  当前内置错误码表共 306 条。

### 文档与兼容

- README 改为版本信息表、文档目录、场景门面速览和统一门面分节排版；单聊/群聊/频道均使用
  勾选清单展示事件与能力。
- README 不再直接删除已下线内容，使用删除线保留历史记录，并新增“已下线能力记录”章节。
- SDK-GUIDE、CHANGELOG、examples 和 README 的版本更新为 1.1.6；适配日期更新为 2026-12-25。
- 1.x 兼容不变：旧方法、旧事件、旧构造器保留；官方下线能力仅标记 `@Deprecated`，
  仍具备旧调用或旧事件解码路径。

### 验证

- 全量测试 **354** 项，0 失败。

## 1.1.5 — 2026-12-23

本版对齐官方 API v2 至 **2026-12-18**，并补充 1.1.4 发布后的增量能力。1.x 公共方法、构造器、
默认事件投递语义和默认重试策略保持兼容；官方下线能力只标记废弃，不直接删除。

### 新增

- **单聊自动建议**：新增 `SuggestPrompt`、`PostMessage.withSuggestPrompt/withSuggestions`、
  `OutgoingMessage` 自动建议重载、`StreamMessage.finishWithSuggestions` 和门面
  `streamText(..., suggestions)`；支持官方 2026-12-18 的单聊文本、Markdown、
  流式消息 `suggest_prompt`，最多 3 项、每项最多 20 个字符。
- **流式状态 11/20**：新增 `STATE_SUGGESTIONS_GENERATING=11`、`STATE_COMPLETED=20`
  和对应构造器；带自动建议的结束消息使用状态 20，不发送状态 10。
- **未知事件**：新增 `UnknownEvent` 与 `Events.onUnknown(...)`；未建模的事件不再静默丢弃，
  会保留官方原始 `d` 载荷。
- **官方严格重试模式**：新增 `RetryPolicy.official()`、`Bot.Builder.retryPolicy(...)` 和
  Spring 配置 `xuanji.retry.mode`（`legacy` 默认 / `official` 可选）。
- **新错误码**：补充 `40011027` AccessToken 无效或过期、`50015001` 系统繁忙的中文提示；
  `40011027` 已进入 token 失效判定。

### 修复

- **流式 Markdown 分片**：按换行边界切分并保证分片以 `\n` 结束，避免触发官方
  `40034017`；没有可用换行时按最大长度硬切并补协议换行；`Messaging` 与 `C2cActions`
  使用同一分片器。
- **Token 失效**：官方当前 `40011027` 与旧的 `11243`/`11244` 都可触发 token 缓存失效；
  `official` 重试模式会在刷新 token 后重试。
- **官方下线能力**：`GROUP_MSG_RECEIVE`、`GROUP_MSG_REJECT` 标记为已下线并保留旧解码兼容；
  `EventCatalog.isOffline(...)` 可查询；频道公告创建/删除旧方法标记 `@Deprecated`。
- **流式兼容**：`PostMessage`、`StreamMessage` 和 `RetryPolicy` 保留 1.1.x 旧构造器；
  新增字段不会移除旧方法签名。

### 文档

- 重写根目录 `README.md` 为正式发布文档：按单聊、群聊、频道三个门面分别展示事件与能力清单，
  以勾选列表覆盖消息、群管理、频道管理、流式、自动建议、富媒体、重试和兼容策略。
- README 移除测试、示例和演示内容；事件以官方 2026-12-18 口径为准。
- `SDK-GUIDE.md` 更新适用版本、日期和 Base64/自动建议说明。

### 验证

- 全量测试 **354** 项，0 失败。
- 新增自动建议、流式状态、分片边界、官方重试矩阵、`40011027` 刷新重试和未知事件回归。

## 1.1.4 — 2026-12-14

本版对齐 QQ 官方 API v2 至 **2026-12-11**，并修正 1.1.x 暴露的频道域、流式消息和上传契约错误。
旧的公开方法和构造器尽量保留；真正删除旧接口留到 2.0.0。

### 新增

- **群公告列表**：`GET /v2/groups/{group_openid}/announces`，新增 `GroupAnnouncement` /
  `GroupAnnouncementPage`、`GroupAdminApi.listAnnounces`、`GroupActions.announcements` 与分页迭代。
  官方标注该接口需白名单（11253），未授权机器人无法真机验证。
- **4 个群状态/权限事件**：`GROUP_BOT_PROACTIVE_MSG_CHANGE`、`GROUP_BOT_RECV_SCOPE_CHANGE`、
  `GROUP_MEMBER_ROLE_CHANGE`、`GROUP_BOT_PERMISSION_CHANGE`，包含 EventType/EventCatalog/
  解码器/Spring 注解/类型化订阅和解析测试。
- **2026-12-11 字段**：`GroupInfo.owner_openid/owner_union_openid`、
  `GroupBotState.admin_permissions`、`FileInfo.file_uuid/raw_url`、`BotProfile.bot` 等。
- **官方二进制直传与 Base64 兼容**：`file_data` 直传（≤5MB）；官方 `files` 接口没有 `base64` 字段，
  但 SDK 保留 `uploadBase64(byte[]/String)` 方法名和 Base64 上传能力：`byte[]` 按 Base64 编码，
  `String` 先解码再编码，最终都写入官方 `file_data`；`uploadData(byte[])` 是同一能力的显式入口，
  超过 5MB 自动走分片上传。
- **Markdown 校验开关**：`Markdown.of(content, forceVerify)`、`PostMessage.markdown(content, true)`、
  `OutgoingMessage.markdown(content, true)`。
- 频道新增 `event_id` 被动回复重载、身份组权限读写、批量禁言、消息频率设置、音频控制、
  表态分页、`myGuilds` 分页、角色 5 的子频道参数。

### 修复

- **频道契约**：Markdown 改为 `{"markdown":{"content":...}}`；日程改走
  `/channels/{channel_id}/schedules` 并使用 `{"schedule":...}`、毫秒时间戳；
  子频道权限改走成员/身份组路径并返回 `ChannelPermissions`；
  上/下麦改走 `/mic`，`POST /audio` 作为音频控制。
- **流式消息**：`input_state=10` 与 `input_mode` 解耦；结束片改为合法的 append 增量或
  replace 全量，修复短文本/整块边界清空或 40007 的问题。
- **分片上传**：按分片累计前缀计算偏移，修复非整块倍数文件末片错位；分片索引按官方 0 基回退。
- **网关**：`op=9 Invalid Session` 强制清空 session 并重新 Identify，避免永久 Resume 循环；
  心跳 ACK 改序号确认，避免 ACK 与发送竞争误判断线。
- **集群**：Redis 去重/msg_seq/主动配额故障时回退本地内存，事件不再因去重存储故障被静默丢弃。
- **鉴权**：只对确实失效的 token 失效缓存，保留刷新失败退避，避免旧 token 的 401 清掉新 token。
- **Spring/Webhook**：事件池拒绝改为抛异常让 Events 同步兜底；CGLIB 代理插件按目标类扫描注解；
  Webhook 限流移到验签之后并为 429 返回 `Retry-After`。
- **事件字段**：`C2C_MSG_RECEIVE/REJECT`、`GROUP_MSG_RECEIVE/REJECT`、`FRIEND_ADD`、
  `GROUP_JOIN_REQUEST`、`GROUP_MEMBER_REMOVE`、`SUBSCRIBE_MESSAGE_STATUS` 按当前官方字段补齐；
  `GROUP_JOIN_REQUEST` intent 改为 `GROUP_MEMBER_EVENT (1<<24)`。
- **去重键**：表态事件纳入触发者与表情 id，论坛主题更新优先用信封 `event_id`，避免合法事件被误丢。
- **频道回复细节**：频道私信引用消息改走 `/dms/{guild_id}/messages`；无可回复 `msg_id/event_id` 时明确报错；
  补齐 `sendDmArkByEvent`，`ReplyRouter` 不再把私信 Ark 的 `event_id` 误填到 `msg_id`；
  `muteGuild` 的 `op` 兼容参数标记废弃；批量移除旧重载保留历史字段行为。
- **Webhook**：op=13 验证增加独立的 60 次/分钟/机器人限流，避免无签名验证被无限触发。

### 测试与文档

- 测试从 252 增至 **341**，新增频道契约、官方事件载荷、流式边界、分片偏移、op=9、
  Redis 降级、token、Webhook、CGLIB 代理等回归。
- 群公告列表与 `GroupBotState` 接口需平台白名单（11253）；4 个新群状态事件的真实推送也应在
  已授权机器人上验证。代码与离线契约测试已加，真机验证需平台审批后再执行。
- README/SDK-GUIDE 更新事件数 **55 个（53 可订阅）**、频道方法、Base64 上传入口与
  `GROUP_JOIN_REQUEST` 默认订阅说明；事件池队列满时明确为同步兜底而非丢弃。

## 1.1.3 — 2026-12-07

### 修复

- 素材管理 `MediaLibraryApi` 直传后未去除 COS `ETag` 的双引号，导致
  `/v2/media-images/complete` 的 `md5` 变成 `"574a...d2"`，服务端返回 40035003。
- 新增 `normalizeEtag`：去掉 `W/` 弱校验前缀、首尾双引号、空白并统一小写；
  `complete(uploadId, md5)` 也做同样的容错。
- 新增回归测试覆盖带引号 ETag、`W/"..."`、无引号三种情况。

### 文档

- 移除仓库内 `docs/` 目录，不再随源码发布内部设计/评审/分册文档。
- 新增根目录 [SDK-GUIDE.md](SDK-GUIDE.md)，集中说明结构、核心类、方法、流程、配置和用法。
- README 的入门链接统一指向根目录指南。

### 测试

- 全量测试 **252 个**，0 失败。

### 升级提示

- 1.1.2 的素材管理上传会在 `complete` 阶段带引号提交 md5，建议直接升级 1.1.3；
- 若暂时无法升级，调用 `complete(uploadId, etag.replace("\"", ""))` 规避。

## 1.1.2 — 2026-12-03

围绕「频道域补齐 + 场景门面全面对齐」：

### 修复

- `ChannelApi.createDm` 增加官方必填 `source_guild_id`，返回 `Dms` 对象；
  旧 `createDm(recipientId)` 标记 `@Deprecated`。
- 新增 `recallDm`，支持 `hidetip`。
- `recallMessage` 增加 `hidetip` 重载。
- 新增 `onlineNums(channelId)`（`/channels/{id}/online_nums`）。
- 新增 `roleMembers(guildId, roleId, startIndex, limit)`（身份组成员列表）。
- 新增 `AUDIO_OR_LIVE_CHANNEL_MEMBER_ENTER/EXIT` 事件与 `AudioChannelMemberEvent`。

### 场景门面

- `bot.groups()`：补齐 info/botState/members/member/blacklist/restrict/join request/approval/
  join approval strategy/recall/sendMarkdown/sendMedia/replyMarkdown/replyMedia。
- `bot.c2c()`：补齐 stream/wakeup/sendMarkdown/sendMedia/replyMarkdown/replyMedia。
- `bot.channels()`：补齐频道/子频道 CRUD、成员/在线人数、身份组/身份组成员、权限、禁言、公告、
  精华、表态、日程、论坛、音频、API 权限、`hidetip` 撤回、图片/Embed 被动重载。
- 新增 `bot.dm()` / `bot.channels().dm()`：频道私信创建、文本/Markdown/图片/Embed、撤回。
- `bot.menuActions()`：补齐菜单/面板/投放/分享链接快捷方法。

### 事件

- 事件目录增至 **51 个描述符（49 可订阅）**。
- Spring 新增 `@AudioOrLiveChannelMemberEvent`。

### 测试

- 测试增至 **250 个**，新增频道私信、hidetip、在线人数、身份组成员、音视频成员事件用例。

## 1.1.1 — 2026-12-03

围绕「安全边界、断线恢复、Spring 装配、发布工程」做的归档加固。默认行为有三处变化：
`xuanji.debug.raw-payload` 默认关闭；`subscribe-all: true` 改为推荐集合（不再默认带需申请的私域位）；
未知事件名由「WARN 后订阅全部」改为启动失败。其余保持向后兼容。

### 安全

- **修复 Webhook op=13 签名预言机**：此前任意能访问回调地址的人都能让服务端为「任意事件 JSON」
  签名，再伪造 op=0 事件。现在 `plain_token` 只接受 8~128 位安全字符、`event_ts` 必须新鲜，
  op=13 必须显式带 `X-Bot-Appid` 并受 `xuanji.webhook.allow-validation` 控制；
  webhook 请求体限制 1MB。
- **原始报文默认关闭**：避免消息正文、openid、msg_id 默认以 INFO 落盘；开启时仍受截断保护。
- **Webhook 入口硬化**：验签窗口内防重放（`verifyOnce`）、每机器人回调限流、IP 白名单、
  Content-Type/UA 校验、1MB 请求体上限。
- **HTTP 响应体上限**：普通 OpenAPI 响应限制 2MB，防止异常/恶意响应打满堆；`baseUri` 强制 HTTPS。

### 修复

- **4006/4007 无限 Resume**：IDENTIFY 分支不再被死亡连接的旧 session 快照覆盖；
  握手期断开立即完成 `ready` 异常（不再固定等 30s）；`ConnectListener` 异常不再中断重连；
  首连失败不再遗留孤儿 supervisor。
- **事件去重键加入事件类型**：同一消息的删除、表态、论坛主题变更不会再被误判为重复。
- **TokenSource**：401 主动失效缓存；刷新失败改为单飞 + 退避，等待线程不再各自重试；
  `expires_in` 钳制到 60s~7 天。
- **Spring 装配**：Webhook 自动配置增加 Servlet 条件（WebFlux/非 Web 不再启动崩溃）；
  多个 `ExecutorService` Bean 不再导致 `NoUniqueBeanDefinitionException`；
  registry/executor/controller/health/metrics 补齐 `@ConditionalOnMissingBean`；
  启动期校验 name/appId 唯一、mode 枚举、webhook path；未知事件名改为 fail-fast。
- **频道 Markdown**：`bot.reply(event, OutgoingMessage.markdown(...))` 改用 `markdown` 字段，
  不再静默降级成 `content` 纯文本。
- **Builder**：`options + media/connectListener` 组合不再把 `eventExecutor` 重置为 null。
- **事件拦截器**：业务 handler 异常现在会触发 `onError`（指标/告警可用）。
- **监听注册**：`@Command(at=...)` 在非群事件上真正关闭过滤（此前 handler 永不触发）；
  父类/子类重写方法不再注册两次；`@XuanjiListener` 补齐实现，不再是死 API。
- **429 退避**：解析 `Retry-After` / `retry_after`，优先按服务端建议等待（上限 60s）。
- **素材直传超时**：`MediaLibraryApi` 的连接/请求超时真正生效；直传通道按需创建，避免空跑 client。
- **优雅停机**：`Events.awaitIdle` 增加排队/执行中事件 drain；`Bot.close()` 先停收包再等待 5s，
  `AsyncBot.close()` 改为 shutdown + awaitTermination。
- **就绪检查**：新增 `qqbotReadiness`（Boot 3/4 双分支）；建连/重连返回 `OUT_OF_SERVICE`，
  永久 CLOSED 返回 `DOWN`；主健康检查只要有一台 CLOSED 也不再报 UP。
- **能力门面**：新增 `bot.messaging() / mediaActions() / groups() / channels() / menus() / connection()`，
  旧方法保留兼容；新增 `LogConfig`，Bot 级成功开关/慢阈值/raw 截断/sink 不再只能全局配置。

### 资源与性能

- `MsgSeqAllocator`、`ProactiveThrottle` 改为 TTL/容量上限，长跑不再无界增长。
- `AsyncBot` 改有界队列（1000），队列满明确失败；新增带超时的 `supply(call, timeout)`。
- 本地文件分片上传改为流式读取 + 流式摘要（不再 `readAllBytes` 200MB）。
- 主通道与媒体通道共享一个 `HttpClient`；WS 网关跨重连复用 client，并尽力关闭。

### 构建与发布

- `mvnw` 补执行位；GPG 签名与 Central 发布移入 `release` profile，
  日常 `verify`/CI 不再需要私钥；发布命令改为 `./mvnw -Prelease clean deploy`。
- 固定 Boot 3 actuator 编译版本，Boot 4 用 `spring-boot-health`，修复 Boot 4 矩阵编译失败。
- CI 增加 `-Dgpg.skip=true`，Boot 兼容矩阵仍为 3.5.0 / 4.0.10。
- CI 增加 `coverage`（JaCoCo）、`quality`（Enforcer）与 `sbom`（CycloneDX）profile，
  以及 PR dependency-review；默认本地构建不受影响。

### 新增

- **真实报文 fixture 测试库**：`src/test/resources/fixtures/` 存放真机抓到的平台原始响应
  （分享链接两层结构、身份组包装、精华 message_ids、论坛富文本两种形态、分片 1 起始序号等），
  `RealPayloadFixturesTest` 逐份校验解析结果。发现平台结构异常时把报文存进 fixtures 即可固化回归。
- **响应宽松解析** `com.xuanji.qqbot.json.Jsons`：取数组剥包装、取文本跳空、取不到返回空不抛异常，
  各处解析统一走这里，平台换包装结构不再 NPE。
- **intents 权限前置校验**：`Intents.defaultOpen()` / `needsApplication()` / `maskDefaultOpen()`；
  启动时若订阅了需申请的位（如 `GUILD_MESSAGES`、`FORUMS_EVENT`）给出 WARN 并列出位名。
- **4014 自动降级**：Identify 被拒（无权限 intents）时自动裁剪为官方默认开放位
  （`GUILDS` / `GUILD_MEMBERS` / `PUBLIC_GUILD_MESSAGES`）重连，只降一次并日志说明；
  服务从「彻底连不上」变为「部分事件缺失但可运行」。
- **统一发消息模型** `OutgoingMessage`：`text / markdown / media / ark / card / image / embed`
  一套字段覆盖群聊 / 单聊 / 频道 / 频道私信，`bot.reply(event, OutgoingMessage)` 单入口。
- **测试工具随主 jar 发布**（`com.xuanji.qqbot.test`）：
  `FakeTransport`（记录型假传输，拦截含预签名直传 PUT 的全部 HTTP）与
  `PayloadFixtures`（真实报文加载器），接入方不接真机器人即可写契约测试。

### 变更

- **`Bot` 拆分**：回复路由拆到 `com.xuanji.qqbot.reply.ReplyRouter`（含四域分流规则与单测），
  连接生命周期拆到 `com.xuanji.qqbot.runtime.BotRuntime`；`Bot` 公开 API 保持不变（新增若干重载）。
- **`ErrorCodes` 资源化**：错误码表从代码文本块搬到 `src/main/resources/qqbot-error-codes.txt`
  （300 条，行数钉死断言），新增 `entries()` 便于导出与版本 diff。
- **媒体直传走 `Transport`**：`MediaApi` / `MediaLibraryApi` 的预签名 PUT 不再自建 `HttpClient`，
  与 OpenAPI 同通道；测试可统一拦截，`ApiCall` 新增 `transport()` 访问器。
- **消息事件防腐层试点**：群/单聊三类消息先解析到内部 `MessagePayload`，再映射为公共事件 record；
  平台字段变化只改内部模型与映射，不再直接冲击公共 API。
- **扩展点**：`DedupStore`（跨实例事件去重）、`MsgSeqStore`（跨实例 msg_seq）、
  `ProactiveQuotaStore`（跨实例主动配额）、`Page` / `PageIterator`（统一分页，
  已接线群成员/黑名单/入群申请）、`model.id` 强类型 ID。
- **场景门面**：`bot.groups()` / `bot.c2c()` / `bot.channels()` 直接提供 `send` / `reply`；
  群场景新增 `muteMembers` / `muteMentioned` / `unmuteMembers` / `kickMembers` / `kickMentioned`。
- **QuickStart**：`Bot.start(appId, secret).onC2c(...).onGroupAt(...).await()`，
  纯 Java 五到八行即可运行，自动保持进程与优雅退出。
- **类型安全监听**：`Events.onC2cMessageCreate` / `onGroupAtMessageCreate` / `onGroupMessageCreate`。
- **注解简化**：`@Xuanji` 已含 `@Component`；`@Command` 默认 EXACT；正则启动期校验。
- **GitHub 协作**：新增 CONTRIBUTING、SECURITY、CODE_OF_CONDUCT、Issue/PR 模板与
  `docs/guide/12-GitHub协作与赞助.md`。
- **能力门面继续下沉**：回复、被动/主动消息、流式、输入中、富媒体已迁移到 `Messaging` / `MediaActions`；
  门面不再依赖 `Bot`，`Bot` 旧动作方法标记 `@Deprecated(forRemoval = true)` 并保留兼容委托。
- **事件解码注册表**：`Events.parse` 的巨型 switch 改为 `EventDecoder` 注册表，插件可 `Events.register(...)`。
- **跨实例存储**：新增 `ClusterStores`、`TokenStore`、`ReplayStore` 与 `com.xuanji.qqbot.redis`
  的 Redis 实现（Dedup/MsgSeq/Quota/Token/Replay）；Spring 的 `xuanji.cluster.enabled` 自动装配。
- **架构守卫**：新增 ArchUnit 规则（facade 不依赖 Bot、api 不依赖 spring、http 不依赖 event）。
- **消息/成员域防腐层**：群/单聊消息与群成员事件先解析到内部 payload，再映射公共 record。
- `Json.copyMapper()`：需要自定义 Jackson 时不再修改全局 mapper。
- **CI**：Spring Boot 兼容矩阵 `3.5.0 / 4.0.10`；本轮修复 mvnw 执行位、GPG 误签名与 Boot 4 编译问题。

### 测试与文档

- 测试增至 **246 个**：新增 Webhook 签名预言机回归、4006/4007 会话清理、握手期 ready、
  TokenSource 刷新失败单飞、去重跨类型/外部存储、频道 Markdown、Builder executor、MsgSeq 有界、
  非 Servlet Spring 上下文、多 `ExecutorService` 装配、事件 drain、429 Retry-After、
  readiness 状态映射、Bot 级日志配置、分页迭代器、Webhook 重放拒绝等用例。
- README 修正：版本号、49 类事件、`subscribe-all` 推荐集合、raw payload 默认关闭、
  `allow-validation` 与 retry/observability 配置。

## 1.1.0 — 2026-11-30

从「群聊能用」扩到「群聊 + 单聊 + 频道 + 论坛事件」全覆盖，并在真机上把每个能力域跑通了一遍。
**新增频道域整套 OpenAPI 与事件**，同时修掉 8 个真机暴露的 Bug（其中两个是必现故障）。

### 新增

**频道域（`bot.channel()`）**

- `ChannelApi`：频道 / 子频道 / 频道消息 / 成员 / 身份组 / 权限覆盖 / 禁言 / 公告 / 精华 /
  表情表态 / 日程 / 私信 / 论坛帖子 / 音频 / 接口权限，共 54 个方法。
- `ChannelModels`：`Guild` / `Channel` / `Member` / `User` / `Role` / `ChannelMessage` /
  `PermissionOverwrite` / `Schedule` / `Cursor`。
- 频道域的列表接口返回结构不统一（数组 / `{"roles":[…]}` / `{"message_ids":[…]}`），
  `list()` 统一剥一层包装，取不到时返回空列表而不是抛反序列化异常。

**频道事件**

- 事件模型：`ChannelMessageEvent`（`AT_MESSAGE_CREATE` / `MESSAGE_CREATE` / `DIRECT_MESSAGE_CREATE`）与
  `ChannelMessageDelete`（`MESSAGE_DELETE` / `DIRECT_MESSAGE_DELETE` / `PUBLIC_MESSAGE_DELETE`）。
- `Event` 接口新增 `channelId()` / `guildId()` / `authorId()`。
- `bot.reply(event, …)` 支持频道路由：普通频道走 `POST /channels/{id}/messages`，
  频道私信走 `POST /dms/{guild_id}/messages`。

**论坛（帖子广场）事件**

- `ForumEvent`：`FORUM_THREAD_*` / `FORUM_POST_*` / `FORUM_REPLY_*` / `FORUM_PUBLISH_AUDIT_RESULT` 共 8 类共用，
  暴露 `threadId / postId / replyId / title / content / timestamp / raw`。
- 富文本解析兼容两种平台形态：官方文档的数组结构（`text_info` / `url_info` / `emoji_info` / `channel_info`）
  与实测的字符串化 `{"paragraphs":[{"elems":[…]}]}`。

**其余频道事件**

- `ChannelRawEvent` + `@ChannelEventReceived`：频道生命周期（GUILD_CREATE/UPDATE/DELETE、
  CHANNEL_CREATE/UPDATE/DELETE）、频道成员（GUILD_MEMBER_ADD/UPDATE/REMOVE）、
  表情表态（MESSAGE_REACTION_ADD/REMOVE）、音频（AUDIO_START/FINISH/ON_MIC/OFF_MIC）、
  消息审核（MESSAGE_AUDIT_PASS/REJECT）共 17 类。结构差异大且常变，SDK 只抽
  guildId / channelId / userId / targetId，其余字段从 
aw() 取。

**频道图片与 Embed**

- `ChannelApi.sendImage(channelId, imageUrl, msgId)` / `sendDmImage(...)`：`image` 字段传公网图片 URL，
  平台负责转存。频道消息接口没有 `msg_type`，消息类型由用了哪个字段决定。
- `Embed` 模型（`title` / `prompt` / `thumbnail` / `fields`）+ `ChannelApi.sendEmbed(...)` / `sendDmEmbed(...)`；
  事件驱动场景用 `bot.replyEmbed(event, embed)`（自动带 msg_id 并区分频道/私信），主动发送用
  `bot.sendChannelEmbed(channelId, embed)`。Embed 是频道与频道私信专有能力，单聊/群聊不支持、机器人也收不到。

**订阅与配置**

- `Intents.allSupported()` 现在覆盖官方 intents 表全部 12 位：`GUILDS`、`GUILD_MEMBERS`、
  `GUILD_MESSAGES`、`GUILD_MESSAGE_REACTIONS`、`DIRECT_MESSAGE`、`GROUP_MEMBER_EVENT`、
  `GROUP_AND_C2C_EVENT`、`INTERACTION`、`MESSAGE_AUDIT`、`FORUMS_EVENT`、`AUDIO_ACTION`、
  `PUBLIC_GUILD_MESSAGES`。
- `EventCatalog` 扩到 49 个描述符（含中文名与所属 intent），频道生命周期、成员、表态、论坛、音频、审核都有条目。
- `events` 配置既接受 intent 名（`PUBLIC_GUILD_MESSAGES`），也接受事件名（`AT_MESSAGE_CREATE`），
  后者按事件目录换算成所属 intent 位。
- Spring 注解新增：`@ChannelAtMessageCreateEvent`、`@ChannelMessageCreateEvent`、
  `@ChannelDirectMessageCreateEvent`、`@ForumEventReceived`（8 类论坛事件共用一个 handler）。

**其它**

- `Bot.botId()` / `Bot.isSelfEvent(event)`：机器人自身 id 懒加载缓存，用于过滤「自己触发的事件」。
- `ChannelApi.createForumThread(channelId, title, content[, format])` + `FORMAT_TEXT/HTML/MARKDOWN/JSON` 常量，
  返回 `ForumTask(taskId, createTime)`。
- 可观测：健康检查适配 Spring Boot 4（`org.springframework.boot.health.contributor`），Boot 3 分支保持不变。

### 修复

- **分片上传偏移算错（必现）**：平台 `upload_prepare` 返回的 `parts[].index` 是 1 起始，
  旧实现拿它直接乘 block_size，唯一一块会算出 `from = block_size` 被判越界跳过，
  一个分片都不传，合并时报 `40093006 请求参数错误`。改为按「parts 列表位置」算偏移、
  `part_index` 回传平台原值。
- **`files` 接口的 `base64` 字段平台不接受**：`uploadBase64` / 阈值内的 `uploadFile` 改为走官方分片链路
  （`upload_prepare → 分片 PUT → upload_part_finish → files 合并`），签名不变。
- **分享链接解析不到 url**：平台返回两层结构 `{"retcode":0,"data":{"url":…}}`，
  旧实现只认顶层 `url_link`。`ShareUrlLink` 两种结构都兼容，新增 `url()`。
- **频道身份组 / 精华消息反序列化失败**：平台返回包装对象，旧实现按数组解析。
  精华消息同时纠正语义——平台只回 `message_ids`，`pins()` 返回 `List<String>`。
- **Spring Boot 4 下无法启动**：Boot 4 把健康接口迁到 `org.springframework.boot.health.contributor`，
  旧实现引用 `org.springframework.boot.actuate.health` 导致 `NoClassDefFoundError`，整个上下文崩溃。
  现在两个分支各自用字符串 `@ConditionalOnClass` 守卫，只有匹配的那一支会被加载。
- **错误码表缺条目**：补 `40011030`（机器人不是群管理员）、`40012010`（应用无接口访问权限）、
  `40093007`（富媒体文件下载失败）、`40011002`（不支持的调用），并归类到 `PERMISSION` / `MESSAGE`。
- **日志内容段误标**：所有 Map 型请求体（禁言、权限、日程、面板等）都被打成 `[内容=[富媒体]]`，
  现在只有真带 `file_type` 的请求才打该标签。
- **私信日志动作名**：`/dms/{id}/messages` 也含 `/messages`，判定顺序导致私信被标成「发送子频道消息」，
  改为 `/dms` 优先判断，标为「发送私信消息」。
- **`release.yml` 引用了不存在的 `-Prelease` profile**，导致发布流水线的 `clean deploy` 会失败。

### 变更（可能有破坏性）

- `ChannelApi.pins(channelId)` 返回类型由 `List<ChannelMessage>` 改为 `List<String>`
  （平台只返回 message_id；要内容再逐条 `message()` 查）。
- `Intents.allSupported()` 语义变更：以前只含群/单聊三位，现在含全部 12 位。
  如果业务依赖「订阅全部 = 群/单聊」，请改用显式 `events` 列表，或注意平台权限不足时会出现 4014 断连。
- `QqbotHealthIndicator` 只负责 Boot 3；Boot 4 用户拿到的是 `QqbotHealthContributor`（自动装配，无需改代码）。

### 已知限制

- 频道消息接口没有 `msg_type` / `media` 字段，所以 `bot.reply(channel, PostMessage.media(...))` 会抛异常；
  图片请用 `sendImage(图片URL)`，需要 `file_info` 的场景只有群聊/单聊支持。
- 频道不支持「文件」类型；结构化卡片（ark）在频道场景发不出去（平台限制）。
- 频道全量消息（`MESSAGE_CREATE`）与表态、音频、审核事件需要平台授权对应 intents，未授权时网关不推送。
- 论坛没有「评论/回复」接口（官方只有发表帖子），`bot.reply(forumEvent, …)` 会抛
  `UnsupportedOperationException` 并提示改用 `createForumThread`；
  不过官方「发送子频道消息」文档列出的被动回复支持事件里包含 `FORUM_*`，
  需要「以子频道消息形式回复」时可以自己用 `sendMessage(cid, Map.of("content", …, "event_id", …))` 试。
- 群成员列表、部分群管理接口需要平台单独授权，未授权时按 `PermissionException` 抛出。

## 1.0.1

- 修复若干日志与错误码细节，无接口变更。

## 1.0.0

- 首个版本：WebSocket/Webhook 接入、单聊与群聊消息、富媒体上传、群管理、菜单面板、事件订阅、
  可选 Spring Boot 自动配置。
