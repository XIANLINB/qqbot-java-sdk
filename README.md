# qqbot-java-sdk

[![Maven Central](https://img.shields.io/maven-central/v/io.github.xianlinb/qqbot-java-sdk)](https://central.sonatype.com/artifact/io.github.xianlinb/qqbot-java-sdk)
[![License](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
[![Java](https://img.shields.io/badge/Java-17%2B-orange.svg)](https://adoptium.net/)

适用于 QQ 机器人开放平台 API v2 的 Java SDK。
覆盖 QQ 单聊、群聊、频道（含子频道/频道私信）三个场景，提供 WebSocket/Webhook 事件接入、消息发送、群管理、频道管理、富媒体上传、Token 管理和 Spring Boot 可选集成。

**当前版本：1.1.5**
对齐官方 API v2 文档至 **2026-12-18**。
接口说明与详细用法见 [SDK-GUIDE.md](SDK-GUIDE.md)，版本变更见 [CHANGELOG.md](CHANGELOG.md)。

---

## 环境要求

| 依赖 | 版本 |
|---|---|
| JDK | 17+ |
| Spring Boot（可选） | 3.x / 4.x |
| Maven | 3.8+ |

核心 SDK 仅依赖 Jackson、SLF4J、BouncyCastle；Redis、Spring Boot、Micrometer 依赖均为可选。

## 安装

```xml
<dependency>
    <groupId>io.github.xianlinb</groupId>
    <artifactId>qqbot-java-sdk</artifactId>
    <version>1.1.5</version>
</dependency>
```

## 设计约定

- **三套场景门面**：`bot.c2c()`、`bot.groups()`、`bot.channels()`。门面只负责场景动作，不反向依赖 `Bot`。
- **领域 API 可达**：每个门面提供 `api()` 访问底层 OpenAPI 客户端；需要原始字段或新接口时可继续使用 `ChannelApi`、`GroupAdminApi` 等。
- **事件优先使用类型化对象**：常用事件有独立 record 类型；未知事件通过 `UnknownEvent` 原样交付，不静默丢弃。
- **兼容优先**：1.x 保留旧方法和旧构造器；已下线能力只标记废弃并保留兼容，不直接删除。
- **凭证安全**：`Credentials`、Token、Webhook 签名和原始报文默认不进入日志；原始报文日志需显式开启并截断。
- **显式重试语义**：1.x 默认保留旧重试策略；官方当前严格重试规则通过 `RetryPolicy.official()` 或 `xuanji.retry.mode: official` 显式启用。

---

# 单聊门面

入口：`bot.c2c()`，底层 API：`bot.c2c().api()`。

## 单聊事件

- ✅ 单聊消息 `C2C_MESSAGE_CREATE`
- ✅ 添加好友 `FRIEND_ADD`
- ✅ 删除好友 `FRIEND_DEL`
- ✅ 接收机器人主动消息开启 `C2C_MSG_RECEIVE`
- ✅ 接收机器人主动消息关闭 `C2C_MSG_REJECT`
- ✅ 按钮、快捷菜单、反馈、授权等交互 `INTERACTION_CREATE`（跨场景）

## 单聊能力

- ✅ 主动消息：文本、Markdown、富媒体、Ark、图文卡片
- ✅ 被动回复：`msg_id`、`event_id`、`msg_seq`
- ✅ 引用回复 `message_reference`
- ✅ 发送输入中状态 `typing`
- ✅ 撤回机器人消息
- ✅ 互动召回 `wakeup` / `is_wakeup`
- ✅ 流式文本与 Markdown（`streamFirst`、`streamAppend`、`streamFinishAppend`、`streamFinish`、`streamText`）
- ✅ 自动建议 `suggest_prompt`（文本、Markdown、流式结束状态 20）
- ✅ 单聊富媒体上传：URL、本地文件、Base64、`file_data`、分片上传
- ✅ 单聊主动消息与被动回复配额保护
- ✅ 获取用户基本信息、机器人信息

## 自动建议

自动建议仅支持单聊文本、Markdown 和流式消息，一条消息最多 3 项，每项最多 20 个字符：

```java
List<SuggestPrompt> prompts = SuggestPrompt.list(
        "继续详细说明",
        "换一种更短的写法",
        "再举一个例子");

bot.c2c().send(userOpenid, OutgoingMessage.text("你好", prompts));
bot.c2c().send(userOpenid, OutgoingMessage.markdown("## 标题\n正文", prompts));
bot.c2c().streamText(userOpenid, msgId, markdown, prompts);
```

流式消息带自动建议时，正文分片使用 `input_state=1`，正文结束后使用 `input_state=20`；不能发送状态 10。SDK 提供 `streamFinishWithSuggestions(...)`、`StreamMessage.finishWithSuggestions(...)`，也可直接使用 `StreamMessage.withSuggestions(...)`。

---

# 群聊门面

入口：`bot.groups()`，底层 API：`bot.groups().api()`；群管理下层为 `GroupAdminApi`。

## 群聊事件

- ✅ 群聊 @ 消息 `GROUP_AT_MESSAGE_CREATE`
- ✅ 群聊全量消息 `GROUP_MESSAGE_CREATE`
- ✅ 机器人加群 `GROUP_ADD_ROBOT`
- ✅ 机器人退群 `GROUP_DEL_ROBOT`
- ✅ 机器人主动消息开关变更 `GROUP_BOT_PROACTIVE_MSG_CHANGE`
- ✅ 机器人接收消息范围变更 `GROUP_BOT_RECV_SCOPE_CHANGE`
- ✅ 群成员角色变更 `GROUP_MEMBER_ROLE_CHANGE`
- ✅ 机器人管理员权限变更 `GROUP_BOT_PERMISSION_CHANGE`
- ✅ 群成员加入 `GROUP_MEMBER_ADD`
- ✅ 群成员退出 `GROUP_MEMBER_REMOVE`
- ✅ 用户申请加群 `GROUP_JOIN_REQUEST`
- ✅ 订阅消息授权状态变更 `SUBSCRIBE_MESSAGE_STATUS`

> 官方 2026-12-18 已下线 `GROUP_MSG_RECEIVE` / `GROUP_MSG_REJECT`，合并为 `GROUP_BOT_RECV_SCOPE_CHANGE`。SDK 仅保留旧事件的解码与订阅兼容，新接入不应使用旧事件。

## 群聊能力

- ✅ 群消息主动发送与被动回复（`msg_id`、`event_id`）
- ✅ 文本、Markdown、富媒体、Ark、图文卡片、引用回复
- ✅ 群聊 @ 全体成员（依赖机器人群管理员权限）
- ✅ 机器人撤回自己在 2 分钟内发送的消息
- ✅ 群消息私聊回复发送者
- ✅ 获取群基本信息
- ✅ 获取机器人在群内状态
- ✅ 获取群公告列表
- ✅ 群成员列表、成员详情、批量移除成员
- ✅ 入群申请列表拉取、审批、拒绝
- ✅ 入群自动审批策略
- ✅ 查询群禁言状态、设置成员禁言、解除禁言
- ✅ 群黑名单查询、添加、移除
- ✅ 群禁言与全员禁言设置
- ✅ 发送群富媒体：URL、本地文件、Base64、`file_data`、分片上传
- ✅ 群主动消息与被动回复配额保护

> 群成员相关事件和 `GROUP_JOIN_REQUEST` 使用独立 intent `GROUP_MEMBER_EVENT (1<<24)`，不在默认推荐集合中；需要显式订阅。群公告列表、群内状态接口涉及平台白名单/权限，未授权时按官方错误码处理。

---

# 频道门面

入口：`bot.channels()`；频道私信入口 `bot.dm()` 或 `bot.channels().dm()`；底层 API：`bot.channels().api()`。

## 频道事件

### 频道消息

- ✅ 频道 @ 消息 `AT_MESSAGE_CREATE`
- ✅ 频道全量消息 `MESSAGE_CREATE`
- ✅ 频道消息删除 `PUBLIC_MESSAGE_DELETE`
- ✅ 频道消息删除 `MESSAGE_DELETE`
- ✅ 频道私信消息 `DIRECT_MESSAGE_CREATE`
- ✅ 频道私信删除 `DIRECT_MESSAGE_DELETE`

### 频道与子频道生命周期

- ✅ 加入频道 `GUILD_CREATE`
- ✅ 频道更新 `GUILD_UPDATE`
- ✅ 退出频道 `GUILD_DELETE`
- ✅ 子频道创建 `CHANNEL_CREATE`
- ✅ 子频道更新 `CHANNEL_UPDATE`
- ✅ 子频道删除 `CHANNEL_DELETE`

### 频道成员

- ✅ 成员加入 `GUILD_MEMBER_ADD`
- ✅ 成员更新 `GUILD_MEMBER_UPDATE`
- ✅ 成员移除 `GUILD_MEMBER_REMOVE`

### 表情表态

- ✅ 添加表态 `MESSAGE_REACTION_ADD`
- ✅ 移除表态 `MESSAGE_REACTION_REMOVE`

### 论坛

- ✅ 创建主题 `FORUM_THREAD_CREATE`
- ✅ 更新主题 `FORUM_THREAD_UPDATE`
- ✅ 删除主题 `FORUM_THREAD_DELETE`
- ✅ 创建帖子 `FORUM_POST_CREATE`
- ✅ 删除帖子 `FORUM_POST_DELETE`
- ✅ 帖子回复 `FORUM_REPLY_CREATE`
- ✅ 删除回复 `FORUM_REPLY_DELETE`
- ✅ 发帖审核结果 `FORUM_PUBLISH_AUDIT_RESULT`

### 音频与直播

- ✅ 音频开始 `AUDIO_START`
- ✅ 音频结束 `AUDIO_FINISH`
- ✅ 机器人上麦 `AUDIO_ON_MIC`
- ✅ 机器人下麦 `AUDIO_OFF_MIC`
- ✅ 音视频成员进入 `AUDIO_OR_LIVE_CHANNEL_MEMBER_ENTER`
- ✅ 音视频成员离开 `AUDIO_OR_LIVE_CHANNEL_MEMBER_EXIT`

### 消息审核

- ✅ 审核通过 `MESSAGE_AUDIT_PASS`
- ✅ 审核不通过 `MESSAGE_AUDIT_REJECT`

## 频道能力

- ✅ 当前机器人加入的频道列表
- ✅ 频道详情、子频道列表、子频道详情
- ✅ 子频道创建、修改、删除
- ✅ 文本、Markdown、图片、Embed、Ark、引用消息发送
- ✅ `msg_id` / `event_id` 被动回复
- ✅ 频道消息查询、撤回
- ✅ 频道成员查询、修改昵称、移除成员
- ✅ 身份组列表、创建、修改、删除
- ✅ 身份组成员查询、添加、移除（含身份组 5 的子频道参数）
- ✅ 子频道用户权限、身份组权限、权限项读写
- ✅ 频道全员禁言、成员禁言、批量禁言
- ✅ 频道消息频率设置查询
- ✅ 频道消息 Embed、Ark、图片、引用、自定义请求体
- ✅ 表情表态、表态用户分页
- ✅ 频道公告、精华消息
- ✅ 频道日程查询、创建、修改、删除
- ✅ 论坛主题、帖子查询、发帖、删除
- ✅ 音频控制、上麦、下麦
- ✅ 频道私信创建、发送、撤回
- ✅ 频道 API 权限查询与申请
- ✅ 频道消息事件与原始载荷（`raw`）保留
- ✅ 频道 `ChannelPermissions` 新响应模型、身份组包装响应解析、论坛任务结果解析

> 官方当前标注频道公告创建/删除接口已下线；SDK 保留旧方法并标记 `@Deprecated`，新接入应使用精华消息等现行能力。

---

# 公共事件与订阅

入口：`bot.events()`、`bot.subscriptions()`。支持 WebSocket 与 Webhook 两种接入方式。

## 事件订阅

```yaml
xuanji:
  bots:
    - name: bot-a
      mode: websocket
      app-id: your-app-id
      app-secret: your-app-secret
      subscribe-all: true
      events:
        - GROUP_AND_C2C_EVENT
        - GROUP_MEMBER_EVENT
        - INTERACTION
```

- `subscribe-all: true` 使用推荐 intent 集合。
- `GROUP_MEMBER_EVENT`、`GROUP_JOIN_REQUEST` 等成员/入群事件需要显式订阅。
- 未知 intent 名称启动失败；未知事件不会删除业务数据，会以 `UnknownEvent` 提供原始 JSON。
- 建议使用类型化事件监听；需要兼容旧代码时可使用 `@XuanjiListener("事件名")`。

## 事件投递

- 同一个事件默认按事件类型和事件标识去重；表态事件额外区分触发者与表情。
- 默认投递语义为 **at-most-once**：handler 抛异常时 SDK 记录错误，不自动重放。
- 需要 business retry 时由业务层自行持久化/重试；可替换 `EventDeduplicator` 或事件拦截器实现跨实例状态。
- Redis 降级本地内存时，跨实例去重、msg_seq 和配额只能提供尽力而为的语义；生产多实例部署应监控外置存储状态。

## 未知事件

```java
bot.events().onUnknown(event -> {
    // event.type() 为官方事件名，event.raw() 为原始 d 载荷
});
```

`UnknownEvent` 在 `dispatchEnvelope` 阶段生成，不改变已知事件类型；`READY`/`RESUMED` 仍为会话系统事件。

---

# 富媒体

富媒体使用官方 `file_data`/`upload_id` 机制；`uploadBase64` 入口保留，内部将字节按 Base64 写入 `file_data`。

```java
FileInfo info = bot.c2c().api().uploadBase64(
        Scope.C2C, userOpenid, FileType.IMAGE, base64, "image.png");
bot.c2c().send(userOpenid, OutgoingMessage.media(info.fileInfo()));

FileInfo big = bot.groups().api().uploadChunked(
        Scope.GROUP, groupOpenid, FileType.VIDEO, Path.of("video.mp4"));
```

- `uploadUrl(...)`：URL 上传。
- `uploadBase64(byte[]/String ...)`：Base64 兼容入口。
- `uploadData(byte[] ...)`：`file_data` 直传。
- `uploadFile(Path ...)`：本地文件，小文件自动直传，大文件分片。
- `uploadChunked(...)` / `uploadChunkedBytes(...)`：分片上传。
- `file_data` 原始二进制上限 5MB；超过自动走分片上传。
- `file_info` 有有效期；单聊与群聊上传的 `file_info` 不通用。

---

# 错误处理与重试

## 重试模式

1.1.5 新增官方严格重试模式：

```java
Bot bot = Bot.builder()
        .appId(appId)
        .appSecret(appSecret)
        .retryPolicy(RetryPolicy.official())
        .build();
```

Spring 配置：

```yaml
xuanji:
  retry:
    mode: official
```

官方当前规则：

- 可重试：`50000000~59999999` 服务端内部错误、`40011027` AccessToken 无效或过期。
- `40011027` 先刷新 Token 再重试；不会无限重试。
- 其他错误、限流和 HTTP 5xx 不自动重试。
- 被动回复重试必须复用同一个 `msg_id + msg_seq`。
- 主动消息等非幂等发送不应盲目重试。

为不影响现有调用，1.x 默认仍保留旧策略 `legacy`；生产环境建议显式启用 `official`。`RetryPolicy.official()` 默认最多重试 2 次，首次退避 1 秒、上限 8 秒、20% 抖动。

## 错误模型

- 业务错误依据响应体 `err_code` 判断，不依赖 `message` 文案。
- `ApiException` 提供 `errCode`、`httpStatus`、`traceId`、`detail`、`hint`。
- 常见错误码具有专门异常类型：`AuthException`、`PermissionException`、`RateLimitException`、`MessageStateException`、`MediaException`。
- `trace_id` / `X-Tps-trace-ID` 自动进入异常和日志上下文；日志默认关闭原始报文。

---

# 可靠性

- Token 自动获取、提前刷新、并发请求单例刷新；失败时保留退避窗口。
- WebSocket 自动重连、心跳、Resume、会话失效重新 Identify、close code 决策。
- Webhook 支持 Ed25519 验签、op=13 地址验证、防重放、IP/UA/Content-Type 校验、限流。
- WebSocket 支持 `shard [index, total]`；多分片由调用方按官方规则管理多个 Bot 连接。
- Redis 可选接入 token、去重、msg_seq、主动配额和 Webhook 防重放状态。
- 事件池满时回退到收包线程同步执行并告警，不会静默丢弃事件。

---

# 配置参考

完整配置与 Spring Boot 自动配置说明见 [SDK-GUIDE.md](SDK-GUIDE.md)。常用项：

| 配置项 | 默认 | 说明 |
|---|---|---|
| `xuanji.bots[].app-id` | — | AppID |
| `xuanji.bots[].app-secret` | — | AppSecret |
| `xuanji.bots[].mode` | `websocket` | `websocket` / `webhook` |
| `xuanji.bots[].subscribe-all` | `true` | 使用推荐 intent 集合 |
| `xuanji.bots[].events` | — | 显式 intent 名称 |
| `xuanji.retry.mode` | `legacy` | `legacy` / `official` |
| `xuanji.retry.max-retries` | `2` | 额外重试次数 |
| `xuanji.retry.retry-post` | `false` | 允许 POST 重试；仅幂等场景开启 |
| `xuanji.media.connect-timeout` | `60s` | 富媒体上传连接超时 |
| `xuanji.media.request-timeout` | `60s` | 富媒体上传请求超时 |
| `xuanji.media.retry` | `1` | 富媒体网络失败重试次数 |
| `xuanji.webhook.allow-validation` | `true` | 是否应答 op=13 验证 |
| `xuanji.webhook.rate-limit-qpm` | `0` | 每机器人每分钟回调上限 |
| `xuanji.debug.raw-payload` | `false` | 打印原始报文（建议仅在排错时开启） |

---

# 1.x 兼容策略

- 不修改当前发布坐标、Java 17 基线和公共包名。
- 现有方法、构造器、记录访问器不删除；已废弃能力保留兼容委托。
- 新能力通过新方法、新 record 或 overload 增加；不把破坏默认行为的变更塞进 minor 版本。
- 2026-12-18 下线的 `GROUP_MSG_RECEIVE` / `GROUP_MSG_REJECT` 和频道公告创建/删除接口仅标记废弃并保留兼容。
- 2.0.0 才集中移除废弃接口和切换大规模默认行为；迁移前请先固定版本并阅读 CHANGELOG。

## 许可

[MIT License](LICENSE)
