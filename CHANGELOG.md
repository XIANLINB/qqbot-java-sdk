# 更新日志

本项目遵循 [语义化版本](https://semver.org/lang/zh-CN/)。

## 1.1.1 — 2026-11-30

围绕「平台契约漂移」与「可维护性」做的加固，均为增量改进，无破坏性变更。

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
- **CI**：Spring Boot 兼容矩阵 `3.5.0 / 4.0.10`，`boot-compat` 改为硬门禁（原先允许失败）。

### 测试与文档

- **补齐测试缺口**：`WebhookCodecTest`（8 条：地址验证 op=13、Ed25519 验签与篡改/过期拒绝、
  事件分发到总线、信封 id 透传、ACK 形状）与 `MsgSeqAllocatorTest`（4 条：按 msg_id 自增、
  并发下序号 1..N 连续无重复）——webhook 分发与被动回复序号是两条线上故障高发链路，此前无测试。
- **README 修正**：错误码条目数 296 → 300；Spring Boot 支持矩阵与 CI 实际矩阵
  （3.5.0 / 4.0.10，硬门禁）对齐；补 Boot 4 健康检查适配的 provided 依赖说明。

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
