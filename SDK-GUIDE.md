# qqbot-java-sdk 完全指南

> 适用版本：**1.1.7**（JDK 17+；2026-12-29 对齐官方 API v2 至 2026-12-25）
>
> 目标：从整体结构、核心类、方法、收发流程，到实际接入方式，完整说明这个 SDK。

---

## 1. SDK 是什么

`qqbot-java-sdk` 是 QQ 官方机器人 API v2 的 **Java 客户端**，不是完整 Bot 框架。

它负责：

- 获取 / 刷新 `access_token`
- 调用官方 OpenAPI（消息、群管、频道、素材、菜单等）
- WebSocket 网关：心跳、Resume、重连、分片、close code 决策
- Webhook：Ed25519 验签、防重放、op=13 验证、op=12 ACK
- 事件解码、去重、本地订阅、线程池分发、拦截器
- 统一错误码、中文提示、分型异常、重试
- 多机器人、Spring Boot 自动装配、Redis 跨实例
- 测试工具 `FakeTransport` / `PayloadFixtures`

它**不负责**：

- 指令路由框架（除 Spring 的轻量 `@Command`）
- 对话状态机、ORM、业务数据库
- 多 IM 平台抽象
- 完整后台/控制台

---

## 2. Maven 坐标与依赖

```xml
<dependency>
    <groupId>io.github.xianlinb</groupId>
    <artifactId>qqbot-java-sdk</artifactId>
    <version>1.1.7</version>
</dependency>
```

要求：

| 项 | 要求 |
|---|---|
| JDK | 17+ |
| Spring Boot（可选） | 3.x / 4.x；仓库 CI 覆盖 3.5.0 / 4.0.10 |
| 核心依赖 | Jackson、SLF4J；JDK HttpClient / WebSocket |
| 可选 | Spring Boot Autoconfigure、Actuator、Micrometer、Jedis |

单 artifact，所有能力都在 `com.xuanji.qqbot` 下。

---

## 3. 目录与分层

源码约 **222 个主源文件、59 个测试源文件**。

```text
com.xuanji.qqbot
├── Bot / QqBot / AsyncBot / QuickStart / QqBotOptions
├── api/          官方 OpenAPI 端点
├── auth/         Credentials / AccessToken
├── event/        Event、EventType、EventCatalog、Events、Subscriptions、去重、拦截器
├── exception/    ApiException 及分型异常、ErrorCodes
├── facade/       场景门面
├── http/         ApiCall、Transport、RetryPolicy、TokenSource、TokenStore
├── json/         Json / Jsons（宽松解析）
├── log/          SdkLog、LogRecord、SdkLogSink、LogConfig
├── model/        record 模型（消息/媒体/群/频道/菜单/面板/用户/id）
├── redis/        RedisTokenStore/Dedup/MsgSeq/Quota/Replay
├── reply/        ReplyRouter（被动回复路由）
├── runtime/      BotRuntime（连接生命周期）
├── spring/       @Xuanji、事件注解、BotRegistry、Webhook、Actuator
├── test/         FakeTransport、PayloadFixtures
├── throttle/     ProactiveThrottle（主动消息本地削峰）
├── util/         Page / PageIterator
├── webhook/      Ed25519 / ReplayStore / WebhookCodec
└── ws/           GatewaySupervisor / GatewayConnection / ConnectState
```

架构守卫（ArchUnit）：

- `facade` 不依赖 `Bot`
- `api` 不依赖 `spring`
- `http` 不依赖 `event`

---

## 4. 核心类

### 4.1 入口与装配

| 类 | 作用 |
|---|---|
| `Bot` | 主入口；装配 API/门面/事件/连接；`AutoCloseable` |
| `Bot.Builder` | `appId/appSecret/options/transport/eventExecutor/connectListener/logSink/logConfig/clusterStores/asyncPoolSize/build` |
| `QqBot` | 旧兼容别名，已废弃；`unwrap()` 取 Bot |
| `QqBotOptions` | 不可变配置：凭证、baseUri、连接/请求超时、token 刷新窗口、事件线程池、分片、媒体配置、连接监听 |
| `QuickStart` | 纯 Java 极简启动器；`onC2c/onGroupAt/onGroupMessage/.../await` |
| `AsyncBot` | 异步门面，返回 `CompletableFuture` |

`QqBotOptions.defaults(credentials)` 默认：

```text
baseUri          https://api.bot.qq.com
connectTimeout   10s
requestTimeout   30s
tokenRefreshMargin 90s
shard            [0,1]
```

### 4.2 API 类

| 类 | 方法数 | 负责 |
|---|---:|---|
| `ChannelApi` | 103 | 频道/子频道、消息、成员、身份组、权限、公告、精华、表态、日程、私信、论坛、音频、API 权限 |
| `MenuPanelApi` | 21 | 菜单、指令面板、投放、分享链接 |
| `GroupAdminApi` | 25 | 群信息/成员/黑名单/禁言/入群申请/审批 |
| `MessageApi` | 17 | 单聊/群聊消息、流式、撤回、上传 |
| `MediaApi` | 11 | URL / Base64（`uploadBase64`，走 `file_data`）/ 本地文件 / 分片上传 |
| `JoinApprovalStrategyApi` | 9 | 入群自动审批策略 |
| `GatewayApi` | 8 | 网关地址、分片、机器人详情 |
| `InteractionApi` | 3 | 按钮互动响应 |
| `UserApi` | 1 | 用户信息 |

### 4.3 场景门面

| 门面 | 入口 | 内容 |
|---|---|---|
| `Messaging` | `bot.messaging()` | 跨场景 reply/proactive/passive/stream/typing/recall |
| `GroupActions` | `bot.groups()` | 群消息、禁言、踢人、成员、黑名单、审批、群信息 |
| `C2cActions` | `bot.c2c()` | 单聊发送/回复/输入中/撤回/召回/流式 |
| `ChannelActions` | `bot.channels()` | 频道全部常用动作 |
| `DmActions` | `bot.dm()` | 频道私信 |
| `MediaActions` | `bot.mediaActions()` | 上传、发送、素材库 |
| `MenuActions` | `bot.menus()` | 菜单/面板 |
| `ConnectionActions` | `bot.connection()` | 连接/状态/关闭 |

### 4.4 事件核心

| 类 | 作用 |
|---|---|
| `Event` | 事件根接口：`eventId/type/messageId/groupOpenid/userOpenid/memberOpenid/channelId/guildId/authorId` |
| `EventType` | 55 个事件名常量（含 2 个已下线兼容事件） |
| `EventCatalog` | 55 个描述符（53 可订阅 + READY/RESUMED；当前有效订阅 51） |
| `Events` | 事件总线：`on/onC2cMessageCreate/onGroupAt.../onAny/dispatch/dispatchEnvelope/interceptors/awaitIdle` |
| `Subscriptions` | 本地事件开关：`list/get/enable/disable/enableAll/disableAll/shouldProcess` |
| `Intents` | 协议级位标记：`recommended/groupC2cAndInteraction/allSupported/defaultOpen/needsApplication` |
| `EventInterceptor` | `before/after/onError` 通用拦截 |
| `EventDeduplicator` | 重复事件去重 |
| `EventContext` | 拦截器上下文 |

### 4.5 连接与传输

| 类 | 作用 |
|---|---|
| `GatewaySupervisor` | WS 生命周期、重连、Resume/Identify 决策 |
| `GatewayConnection` | 单条 WebSocket 连接 |
| `ConnectState` | `NOT_STARTED/CONNECTING/CONNECTED/RECONNECTING/WEBHOOK/CLOSED` |
| `ConnectionInfo` | 状态 + 模式 + 最后 close code + 重连倒计时 + 中文说明 |
| `Transport` | HTTP 抽象；默认 JDK HttpClient |
| `ApiCall` | 统一鉴权、日志、重试、错误映射 |
| `TokenSource` | token 获取/缓存/刷新 |
| `TokenStore` | token 存储 SPI |
| `RetryPolicy` | 重试策略 |

### 4.6 消息模型

| 类 | 作用 |
|---|---|
| `PostMessage` | 单聊/群聊请求体：msg_type、content、markdown、keyboard、msg_id、event_id、msg_seq、media、reference、wakeup、input_notify、ark、card |
| `OutgoingMessage` | 四场景统一消息：text/markdown/image/embed/of(post) |
| `MsgType` | TEXT(0)/MARKDOWN(2)/ARK(3)/INPUT_NOTIFY(6)/MEDIA(7)/CARD(8) |
| `Reply` | 被动回复辅助：`Reply.to(msgId)` / `Reply.toEvent(eventId)` / `.seq(n)` |
| `ReplyTarget` | 回复目标 |
| `MessageIdResult` | `id/timestamp/ext_info.ref_idx` |
| `StreamMessage` / `StreamMessageResult` | 单聊流式 |
| `MediaInfo` | `file_info` |
| `MessageReference` | 引用回复 |
| `Keyboard` | 内嵌键盘 |
| `Markdown` / `MarkdownBuilder` / `MarkdownTags` / `MarkdownImages` | Markdown 与内嵌标签 |
| `ArkMsg` / `ImageTextCard` | Ark/图文卡片 |
| `MessageAttachment` | 接收侧附件：图片/语音/视频/文件、尺寸、`voice_wav_url`、`asr_refer_text` |
| `FaceTags` / `User` / `MessageScene` | 表情、用户、场景 |
| `Nudge` / `NudgeUser` | 戳一戳：`from`、`to`、`action` 与用户字段（`message_type=104`） |

### 4.7 媒体/群/频道模型

| 包 | 主要类 |
|---|---|
| `model.media` | `FileInfo`、`FileType`、`Scope`、`MediaImage`、`MediaUploadResult` |
| `model.group` | `GroupInfo`、`GroupMember`、`GroupMemberPage`、`BlacklistPage`、`JoinRequestPage`、`JoinApprovalModels`、`RestrictChatSetting`、`GroupBotState` |
| `model.channel` | `Guild`、`Channel`、`Member`、`Role`、`ChannelMessage`、`PermissionOverwrite`、`Schedule`、`Dms`、`OnlineNums`、`RoleMemberPage` |
| `model.id` | `GroupOpenid`、`UserOpenid`、`ChannelId`、`GuildId` |
| `model.menu/panel` | `MenuConfig`、`PanelModels` |

---

## 5. 核心概念

### 5.1 主动消息 vs 被动回复

| | 触发 | 时效/次数 | 配额 |
|---|---|---|---|
| 被动回复 | 带 `msg_id` 或 `event_id` | 群 60 分钟/5 次（群主/管理员 50 次）；单聊 60 分钟/4 次；频道 5 分钟 | 不占主动配额 |
| 主动消息 | 不带两者 | 无时效 | 群 20 qpm + 1000/群/天；单聊 20 qpm + 1000/用户/天 |

### 5.2 三个 ID

| ID | 来源 | 用途 |
|---|---|---|
| `msg_id` | 事件 `d.id` | 被动回复 |
| `msg_seq` | SDK 自动递增 | 同 msg_id 多次回复 |
| `event_id` | 信封最外层 `id` | 交互/进群等系统事件回复 |

### 5.3 openid 隔离

同一个群/用户，对两个 AppID 的 openid **不同**。不能跨机器人混用。

- 群：`group_openid`、`member_openid`
- 单聊：`user_openid`
- 频道：数字 `guild_id/channel_id/user_id`

### 5.4 两层订阅

| 层 | 决定 | 生效 |
|---|---|---|
| `intents` / `subscribe-all` | 平台推什么 | 需重连 |
| `bot.subscriptions()` | 已收到的事件是否分发 | 即时 |

`subscribe-all: true` 默认使用 `Intents.recommended()`：
`GUILDS | GUILD_MEMBERS | PUBLIC_GUILD_MESSAGES | GROUP_AND_C2C_EVENT | INTERACTION`。

**不包含** `GROUP_MEMBER_EVENT`，要群成员进/退事件必须显式加：

```yaml
events:
  - GROUP_AND_C2C_EVENT
  - GROUP_MEMBER_EVENT
  - INTERACTION
```

### 5.5 富媒体三段式

```text
上传拿 file_info → 发送 msg_type=7 + media.file_info
```

`Scope.C2C` / `Scope.GROUP` 的上传端点不互通。

---

## 6. 启动流程

### 6.1 纯 Java

```java
try (Bot bot = Bot.builder()
        .appId(System.getenv("QQBOT_APP_ID"))
        .appSecret(System.getenv("QQBOT_APP_SECRET"))
        .build()) {

    bot.events().onGroupAtMessageCreate(msg ->
            bot.groups().reply(msg, "echo: " + msg.contentAsText()));

    bot.connectGateway(Intents.recommended()); // 阻塞至 READY
    new java.util.concurrent.CountDownLatch(1).await(); // 保持进程运行
}
```

构造 `Bot` 只装配对象，**不会连接**；`connectGateway()` 才连接。

### 6.2 QuickStart

```java
public static void main(String[] args) {
    Bot.start(System.getenv("QQBOT_APP_ID"), System.getenv("QQBOT_APP_SECRET"))
        .onC2c("你好", (msg, bot) -> "你也好")
        .onGroupAt("你好", (msg, bot) -> "你也好")
        .onGroupMessageRegex("禁言\\s*(\\d+)", (msg, bot) -> {
            bot.groups().muteMentioned(msg, Duration.ofMinutes(1));
            return "已禁言";
        })
        .await();
}
```

`await()` 内部 `connectGateway(Intents.recommended())`，并注册 shutdown hook。

### 6.3 Spring Boot

```yaml
xuanji:
  bots:
    - name: botA
      mode: websocket
      app-id: ${QQBOT_APP_ID}
      app-secret: ${QQBOT_APP_SECRET}
      subscribe-all: false
      events:
        - GROUP_AND_C2C_EVENT
        - GROUP_MEMBER_EVENT
        - INTERACTION
  event:
    pool-size: 8
    queue-capacity: 2000
  webhook:
    enable: false   # 纯 WS 时建议关闭，避免空 webhook servlet 抢占路径
```

启动后：

1. `XuanjiAutoConfiguration` 创建 `BotRegistry`
2. `XuanjiListenerRegistrar` 扫描 `@Xuanji`，把方法注册到所有 Bot
3. `XuanjiWsLifecycle` 对 websocket Bot 调 `connectGateway(intents)`
4. webhook Bot 由 `XuanjiWebhookController` 接包

### 6.4 一次 HTTP 调用的内部流程

```text
门面/API 方法
  → ApiCall
      ├─ TokenSource.accessToken()：缓存 / 双检 / 提前 90s 刷新
      ├─ 拼 URI + JSON body
      ├─ Header: Authorization: QQBot {ACCESS_TOKEN}
      ├─ Transport.exchange(...)（默认 JDK HttpClient）
      ├─ 2xx：反序列化为 record
      ├─ err_code：ErrorCodes → ApiException 子类
      └─ [OUT] 日志（动作/对象/err_code/hint/cost）
```

### 6.5 一次 WebSocket 连接

```text
GET /gateway/bot（可选，带分片信息）
  → WSS 连接
  → op=10 Hello（heartbeat_interval）
  → op=2 Identify { token: "QQBot ...", intents, shard }
  → op=0 READY { session_id, user, shard }
  → 定时 op=1 Heartbeat，收 op=11 ACK
  → 断线：优先 op=6 Resume（session_id + seq），失败再 Identify
  → close code：4009 续传 / 4006 重鉴权 / 4914/4915 停机
```

---

## 7. 事件机制

### 7.1 事件流

WS：

```text
GatewayConnection
  → Events.dispatchEnvelope(t,d,envelopeId)
  → EventDecoder
  → EventDeduplicator
  → Subscriptions.shouldProcess
  → eventExecutor（Spring 默认 8 线程有界队列；纯 Java 默认同步执行）
  → EventInterceptor.before
  → listener
  → EventInterceptor.after / onError
```

Webhook：

```text
XuanjiWebhookController
  → Ed25519 验签 / 时间窗 / ReplayStore
  → WebhookCodec
  → Events
```

### 7.2 注册方式

**显式（纯 Java）**

```java
bot.events()
   .onGroupAtMessageCreate(msg -> ...)
   .onC2cMessageCreate(msg -> ...)
   .onAny(event -> ...);
```

`Events` 还支持：

```java
on(String eventType, Consumer<Event>)
on(Class<T> type, Consumer<T>)
onGroupMessageCreate/onChannelMessageCreate/onAudioChannelMember
setDeduplicator(...)
addInterceptor(...)
awaitIdle(Duration)
```

**注解（Spring）**

```java
@Xuanji
public class EchoPlugin {

    @GroupAtMessageCreateEvent
    @Command("你好")
    public String hello(GroupAtMessageCreate msg, Bot bot) {
        return "你也好";
    }
}
```

Spring 会：

- 按注解找到事件类型
- `@Command` 过滤正文 / @
- 方法参数支持：事件、`Bot`、`String`（正文）
- 返回 `String` / `PostMessage` 时自动 `bot.reply(event, ...)`
- 其它返回类型需要自己调用 Bot

**戳一戳消息（`message_type=104`）**

单聊、群 @、群全量三个消息事件都在 `nudge` 中提供戳一戳信息。可用事件上的 `isNudge()` 判断，再读取 `nudge()` 或便捷方法：

```java
bot.events().onC2cMessageCreate(msg -> {
    if (!msg.isNudge()) {
        return;
    }
    String fromOpenid = msg.nudgeFrom().userOpenid();
    String fromName = msg.nudgeFrom().displayName();
    String action = msg.nudgeAction(); // 默认“戳一戳”
});
```

群聊中 `NudgeUser.memberOpenid()` / `memberNickname()` 有值；`isSelf()` 对应官方 `is_you`（仅群聊字段），表示接收者是否为当前机器人，单聊缺失时返回 `false`。`openid()` 会按群聊/单聊自动选择可用的 OpenID。官方未提供机器人主动戳一戳的 REST 接口，SDK 仅支持接收识别。

### 7.3 注解表

`@Xuanji`、`@C2cMessageCreateEvent`、`@GroupAtMessageCreateEvent`、`@GroupMessageCreateEvent`、`@GroupAddRobotEvent`、`@GroupDelRobotEvent`、`@GroupMemberAddEvent`、`@GroupMemberRemoveEvent`、`@GroupMsgReceiveEvent`、`@GroupMsgRejectEvent`、`@C2cMsgReceiveEvent`、`@C2cMsgRejectEvent`、`@FriendAddEvent`、`@FriendDelEvent`、`@GroupJoinRequestEvent`、`@SubscribeMessageStatusEvent`、`@InteractionCreateEvent`、`@AnyEvent`、`@ChannelMessageDeleteEvent`、`@AudioOrLiveChannelMemberEvent`、`@XuanjiListener`、`@Command`、`@Order`。

`@Command`：

```java
@Command(value = "签到\\s*\\d+", type = CommandMatchType.REGEX, at = At.REQUIRED)
```

- `type`：PREFIX / SUFFIX / EXACT（默认）/ REGEX
- `at`：REQUIRED / ANY（默认）/ NOT，仅群消息有效
- `ignoreCase` 默认 true
- 可重复，多个为“或”

### 7.4 事件目录

55 个常量 / 53 个可订阅（含 `GROUP_MSG_RECEIVE/REJECT` 两个官方已下线、仅保留解码兼容的事件；
当前有效订阅 51）。分组：

- 单聊：C2C_MESSAGE_CREATE、FRIEND_ADD/DEL、C2C_MSG_RECEIVE/REJECT
- 群聊：GROUP_AT_MESSAGE_CREATE、GROUP_MESSAGE_CREATE、GROUP_ADD/DEL_ROBOT、GROUP_MEMBER_ADD/REMOVE、GROUP_MSG_RECEIVE/REJECT、SUBSCRIBE_MESSAGE_STATUS、GROUP_JOIN_REQUEST、GROUP_BOT_PROACTIVE_MSG_CHANGE、GROUP_BOT_RECV_SCOPE_CHANGE、GROUP_MEMBER_ROLE_CHANGE、GROUP_BOT_PERMISSION_CHANGE
- 互动：INTERACTION_CREATE
- 频道：AT/MESSAGE/DIRECT_MESSAGE_CREATE、DELETE、GUILD/CHANNEL 生命周期、GUILD_MEMBER、REACTION
- 论坛：FORUM_THREAD/POST/REPLY/AUDIT
- 音频：AUDIO_START/FINISH/ON_MIC/OFF_MIC、AUDIO_OR_LIVE_CHANNEL_MEMBER_ENTER/EXIT
- 审核：MESSAGE_AUDIT_PASS/REJECT
- 系统：READY/RESUMED

### 7.5 运行时订阅

```java
List<Subscriptions.State> all = bot.subscriptions().list();
bot.subscriptions().disable("GROUP_MESSAGE_CREATE");
bot.subscriptions().enableAll();
boolean on = bot.subscriptions().shouldProcess("C2C_MESSAGE_CREATE");
long bits = bot.intents();
```

本地开关即时生效；协议 intents 改动需重连。

---

## 8. 发消息

### 8.1 被动回复

```java
bot.messaging().reply(event, "收到");
bot.messaging().reply(event, OutgoingMessage.markdown("**收到**"));
bot.messaging().replyMarkdown(event, "...");
bot.messaging().replyMedia(event, fileInfo);
bot.messaging().replyEmbed(event, embed); // 频道
```

`ReplyRouter` 按事件自动分流：

- 群 → `POST /v2/groups/{group_openid}/messages`
- 单聊 → `POST /v2/users/{user_openid}/messages`
- 频道 → `POST /channels/{channel_id}/messages`
- 频道私信 → `POST /dms/{guild_id}/messages`
- 论坛事件 → 不支持回复，抛 `UnsupportedOperationException`

自动补 `msg_id`/`event_id` + `msg_seq`。

### 8.2 主动消息

```java
bot.messaging().proactiveGroup(groupOpenid, "hello");
bot.messaging().proactiveC2c(userOpenid, "hello");
bot.messaging().proactiveGroupMarkdown(gid, "**hello**");
bot.messaging().proactiveGroupMedia(gid, fileInfo);
```

### 8.3 消息类型

| 类型 | 主动 | 被动 |
|---|---|---|
| 文本 | `proactive*` | `reply` |
| Markdown | `proactive*Markdown` | `replyMarkdown` |
| Markdown+键盘 | `proactive*Markdown(..., keyboard)` | `replyMarkdown(..., keyboard)` |
| Ark | `proactive*Ark` | `replyArk` |
| 图文卡片 | `proactive*Card` | `replyCard` |
| 富媒体 | `proactive*Media` | `replyMedia` |
| 输入中 | `typingC2c` | — |
| 流式（单聊） | `stream*` | — |

> Markdown 的 `force_verify_image_resource` 可用 `PostMessage.markdown(content, true)` /
> `OutgoingMessage.markdown(content, true)` 设置；默认 false。

### 8.4 其它回复能力

```java
bot.messaging().passiveGroupWithReference(gid, replyMsgId, 1, "引用回复");
bot.messaging().replyC2cToGroupSender(userOpenid, groupMsgId, "用群消息私聊回复");
bot.messaging().wakeupC2c(userOpenid, "回来看看");
bot.messaging().typingC2c(userOpenid, 5);
bot.messaging().streamText(userOpenid, msgId, "长 Markdown");
bot.messaging().streamText(userOpenid, msgId, "长 Markdown", SuggestPrompt.list("继续", "总结"));
```

> 单聊文本、Markdown 和流式消息支持 `suggest_prompt`（最多 3 项、每项最多 20 个字符）。
> 带自动建议的流式正文结束片使用 `input_state=20` 并携带 `suggest_prompt`，不发送状态 10。
> 静态模型可使用 `PostMessage.text("...").withSuggestions("继续", "总结")` 或
> `StreamMessage.finishWithSuggestions(...)`。

### 8.5 撤回

```java
bot.groups().recall(gid, messageId);
bot.c2c().recall(userOpenid, messageId);
```

2 分钟内；已撤回的 40064009/40064010 按幂等处理。

---

## 9. 富媒体

```java
FileInfo info = bot.mediaActions().upload(
        Scope.GROUP, groupOpenid, FileType.IMAGE, Path.of("cat.png"));

bot.groups().sendMedia(groupOpenid, info.fileInfo());
// 或被动
bot.groups().replyMedia(event, info.fileInfo());
```

`MediaApi`：

- `uploadUrl`
- `uploadData(byte[])`：官方 `file_data` 二进制直传（≤5MB）
- `uploadBase64(byte[]/String)`：Base64 上传兼容入口，内部走 `uploadData`/`file_data`
- `uploadFile(Path)`
- `uploadChunked(Path)`
- `uploadChunkedBytes`

`FileType`：IMAGE(1)、VIDEO(2)、AUDIO(3)、FILE(4)。

`MediaLibraryApi` 是另一条：平台托管图片，换 `qqbot-media://` 引用，用在 Markdown 图片。

---

## 10. 群管理

```java
bot.groups().info(gid);
bot.groups().botState(gid);
bot.groups().members(gid, cursor);
bot.groups().memberPages(gid);
bot.groups().member(gid, memberOpenid);

bot.groups().muteMember(gid, memberOpenid, Duration.ofMinutes(10));
bot.groups().muteMembers(gid, List.of("A","B"), Duration.ofMinutes(10));
bot.groups().muteMentioned(groupMsg, Duration.ofMinutes(10));

bot.groups().unmuteMember(gid, memberOpenid);
bot.groups().unmuteMembers(gid, List.of("A","B"));

bot.groups().kickMembers(gid, List.of("A","B"));
bot.groups().kickMentioned(groupMsg);

bot.groups().blacklist(gid, cursor, 20);
bot.groups().blacklistPages(gid);
bot.groups().blacklistAdd(gid, List.of("A"));
bot.groups().blacklistDel(gid, List.of("A"));

bot.groups().restrictSetting(gid);
bot.groups().joinRequests(gid, cursor, 20);
bot.groups().approveJoinRequest(gid, memberOpenid, requestId);
bot.groups().declineJoinRequest(gid, memberOpenid, requestId, "原因", false);
bot.groups().joinApproval().listStrategies(cursor, 20);
bot.groups().announcements(gid); // 群公告列表，需白名单；limit 默认 10/最大 50
```

底层：`bot.groups().api()`。

---

## 11. 频道域

`bot.channels()` 覆盖：

- 频道/子频道：`myGuilds/guild/channels/channel/createChannel/updateChannel/deleteChannel`
- 消息：`sendText/sendMarkdown/sendImage/sendArk/sendReference/sendEmbed/sendMessage/messages/message/recall`
- 成员：`members/member/removeMember/updateMemberNick/onlineNums`
- 身份组：`roles/createRole/updateRole/deleteRole/addMemberRole/removeMemberRole/memberRoles/roleMembers`
- 权限：`channelPermission/putChannelPermission/deleteChannelPermission`
- 禁言/公告/精华：`muteGuild/muteMember/createGuildAnnounce/.../addPin/pins`
- 表态：`addReaction/deleteReaction/reactionUsers`
- 日程：`schedules/schedule/createSchedule/updateSchedule/deleteSchedule`
- 私信：`dm().create/sendText/...`
- 论坛：`threads/thread/createThread/createForumThread/updateThread/deleteThread`
- 音频：`joinAudio/leaveAudio`
- API 权限：`apiPermissions/demandApiPermission`

---

## 12. 菜单 / 面板 / 用户 / 互动

```java
bot.menus().getMenu();
bot.menus().putMenu(menu);
bot.menus().shareUrl();
bot.menus().listPanels("group", cursor, 20);
bot.menus().createPanel(request);
```

```java
bot.getBotInfo();
bot.getUserInfo(userOpenid);
bot.generateShareUrl();
bot.respondInteractionSuccess(interactionId);
```

---

## 13. 错误与日志

### 13.1 异常

```text
QqBotException
└── ApiException
    ├── RateLimitException
    ├── AuthException
    ├── PermissionException
    ├── MessageStateException
    └── MediaException
```

`ApiException`：

```java
e.errCode();
e.traceId();
e.httpStatus();
e.detail();
e.category();
e.hint();       // 中文建议
e.retryable();
e.describe();
```

错误码以 `err_code` 为准，不看 message。内置约 300 条中文说明。

### 13.2 日志

统一格式：

```text
[websocket/1905][OUT] 发送群消息 成功 [群=G1][msg_id=...][http=200][cost=134ms]
[websocket/1905][IN] 群聊艾特消息 [群ID=G1][消息ID=M1][内容=你好]
[websocket/1905][SLOW] 事件处理 慢 [cost=1200ms] 超过阈值 1000ms
```

结构化日志：

```java
SdkLog.setSink(record -> ...);
Bot.builder().logSink(record -> ...);
```

`LogRecord` 含 bot/domain/outcome/action/fields/costMs/http/errCode/hint/error。

### 13.3 重试

- `xuanji.retry.max-retries` 默认 2
- POST **默认不重试**
- 只有幂等接口可 `retry-post: true`
- 媒体上传独立重试

---

## 14. 连接状态与 Webhook

```java
ConnectState state = bot.connectState();
ConnectionInfo info = bot.connectionInfo();

info.healthy();     // CONNECTED / WEBHOOK
info.recovering();  // CONNECTING / RECONNECTING
info.lastCloseCode();
info.nextRetryInMillis();
```

Webhook：

```yaml
xuanji:
  bots:
    - name: hook
      mode: webhook
      app-id: ...
      app-secret: ...
      path: /qqbot/webhook
```

要求 HTTPS、端口 80/443/8080/8443；SDK 处理 Ed25519、op=13、op=12、防重放、限流、IP/UA/Content-Type。

---

## 15. 高级能力

### 15.1 异步

```java
bot.async().reply(event, "hello").thenAccept(System.out::println);
bot.async().supply(() -> bot.groups().info(gid), Duration.ofSeconds(3));
```

### 15.2 主动消息削峰

```java
bot.proactiveThrottle().acquire(Scope.GROUP, gid);
```

默认不参与发送流程；平台 `40034100` 仍是最终闸门。

### 15.3 Redis 跨实例

```yaml
xuanji:
  cluster:
    enabled: true
    host: redis.internal
    port: 6379
    prefix: qqbot:prod
```

自动替换 token/去重/msg_seq/主动配额/防重放；Redis 故障时前四者回退本地，防重放安全优先拒绝。

### 15.4 分页

```java
for (GroupMember m : bot.groups().memberPages(gid)) {
    ...
}
```

或 `PageIterator` + `Page`。

### 15.5 测试

```java
FakeTransport fake = new FakeTransport()
        .withAccessToken()
        .respond("/v2/groups/G1/messages", "{\"id\":\"M1\"}");

Bot bot = Bot.builder().appId("1").appSecret("s").transport(fake).build();
bot.proactiveMsgGroup("G1", "hi");
```

`PayloadFixtures` 加载真实报文。

---

## 16. 常见坑

1. **群成员进/退事件与 `GROUP_JOIN_REQUEST` 要单独加 `GROUP_MEMBER_EVENT`**，默认推荐集合没有；群公告接口需要白名单，未授权会返回 11253。
2. `GROUP_MESSAGE_CREATE` 需要全量消息权限；没有时只能用 `GROUP_AT_MESSAGE_CREATE`。
3. `msg_id` 群 60 分钟/5 次（管理员 50）；单聊 60 分钟/4 次；频道 5 分钟。
4. 同一 `msg_id` 多次回复必须递增 `msg_seq`；用 `bot.reply` 自动处理。
5. openid 按 AppID 隔离，不能拿 A 的 openid 给 B。
6. 群消息 `msg_id` 可以私聊回复发送者，但需要好友关系并共用次数。
7. 被动回复 `msg_id` 和 `event_id` 二选一。
8. 富媒体上传 `Scope` 不互通；先 upload 再 send。
9. 撤回 2 分钟；管理员可撤回普通成员消息，不能撤回群主/其他机器人。
10. Webhook 必须 HTTPS + 指定端口；`allow-validation` 配置完可关。
11. 纯 WS 且用 Spring MVC 时，建议 `xuanji.webhook.enable: false`，避免空 webhook servlet 注册 `/*` 拦截其他接口。
12. 主动消息有平台频控；本地 throttle 只是削峰。
13. `subscribe-all: true` 是推荐集合，不是“全部”；私域 intent 需要申请。
14. 4014 是 intent 无权限，不是 token 错。
15. 4914/4915 是下架/封禁，SDK 会停连并告警。
16. 戳一戳是 `message_type=104` 的入站消息，读取 `nudge`；官方没有主动回戳的 REST 接口。

---

## 17. 方法速查

| 目的 | 代码 |
|---|---|
| 回复文本 | `bot.messaging().reply(event, "hi")` |
| 群发文本 | `bot.groups().send(gid, "hi")` |
| 单聊发文本 | `bot.c2c().send(uid, "hi")` |
| 群禁言 | `bot.groups().muteMembers(gid, ids, duration)` |
| 禁言 @ 的人 | `bot.groups().muteMentioned(msg, duration)` |
| 踢人 | `bot.groups().kickMembers(gid, ids)` |
| 群信息 | `bot.groups().info(gid)` |
| 群成员 | `bot.groups().members(gid, cursor)` |
| 撤回群消息 | `bot.groups().recall(gid, msgId)` |
| 上传图片 | `bot.mediaActions().upload(Scope.GROUP,gid,FileType.IMAGE,path)` |
| 发图片 | `bot.groups().replyMedia(event, fileInfo)` |
| 频道发文本 | `bot.channels().sendText(cid, "hi")` |
| 频道私信 | `bot.dm().create(uid, sourceGuildId)` |
| 菜单 | `bot.menus().getMenu()` |
| 事件订阅 | `bot.subscriptions().disable(type)` |
| 连接状态 | `bot.connectionInfo()` |
| 关闭 | `bot.close()` |
