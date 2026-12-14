<div align="center">

# qqbot-java-sdk

[![CI](https://github.com/XIANLINB/qqbot-java-sdk/actions/workflows/ci.yml/badge.svg)](https://github.com/XIANLINB/qqbot-java-sdk/actions/workflows/ci.yml)
[![Maven Central](https://img.shields.io/maven-central/v/io.github.xianlinb/qqbot-java-sdk)](https://central.sonatype.com/artifact/io.github.xianlinb/qqbot-java-sdk)
[![License](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
[![Java](https://img.shields.io/badge/Java-17%2B-orange.svg)](https://adoptium.net/)

[API 文档](https://xianlinb.github.io/qqbot-java-sdk/) · [示例目录](examples/) · [Releases](https://github.com/XIANLINB/qqbot-java-sdk/releases)

**让 Java 开发者在 10 分钟内接上 QQ 官方机器人** — 轻量、中文排错、断线自愈

`Java 17+` · `Spring Boot 3.x / 4.x` · `纯 Java 也能用` · `MIT`

**QQ官方机器人开发交流群：[1019955788](https://qm.qq.com/q/2ERc6bVTNS)**

</div>

**给谁用**：用 Java / Spring Boot 开发 QQ 群机器人、单聊机器人的个人和团队——不想被 WebSocket 重连、富媒体上传、错误码翻译这些底层细节拖住的人。

**凭什么选它**

- **只依赖 3 个库**（Jackson、slf4j、BouncyCastle），Spring 相关全部 `optional`，纯 Java 工程也能直接用
- **核心域完整**：群/单聊消息全类型、流式、素材管理、群管理全套、菜单与指令面板、55 类事件
- **排错不用猜**：内置 300 条官方错误码 + 中文修复建议；全链路 `[IN]/[OUT]/[SLOW]` 日志带耗时；`PermissionException` 直接告诉你缺哪个权限
- **断线自愈**：Resume 补发遗漏事件，按官方 close code 决策「续传 / 重鉴权 / 停机」，状态与原因可查

## 30 秒极简：纯 Java 五到八行

不写 Spring、不写 yml，直接 `main`：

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

- 返回值是 `String` / `PostMessage` / `OutgoingMessage` 时自动回复；
- `await()` 负责连接网关并保持非 daemon 运行，Ctrl+C 优雅退出；
- Spring 用户继续使用下面的注解方式，两种方式可以混用。

## 示例目录

[`examples/`](examples/) 里是可直接复制的单文件示例：

| 示例 | 内容 |
|---|---|
| [EchoBot.java](examples/EchoBot.java) | 单聊 + 群 @ 回声 |
| [GroupAdminBot.java](examples/GroupAdminBot.java) | 禁言 @ 的人、撤回群消息、查群信息 |
| [SpringEchoPlugin.java](examples/SpringEchoPlugin.java) | Spring Boot 注解版插件 |

```java
Bot.start(System.getenv("QQBOT_APP_ID"), System.getenv("QQBOT_APP_SECRET"))
   .onC2c("你好", (msg, bot) -> "你也好")
   .onGroupAt("你好", (msg, bot) -> "你也好")
   .await();
```

## 目录

| 想了解 | 跳转 |
|--------|------|
| 最快跑通 | [快速开始](#快速开始) |
| 直接复制示例 | [示例目录](examples/)（回声/禁言/撤回/群信息） |
| 单聊/群聊/私聊方法 | [SDK 完全指南](SDK-GUIDE.md) |
| 几个必须先搞懂的概念 | [核心概念](#核心概念) |
| 支持哪些官方能力 | [能力矩阵](#能力矩阵) |
| 订阅 / 开关事件 | [事件与订阅](#事件与订阅) |
| 全部配置项 | [配置参考](#配置参考) |
| 出问题怎么查 | [日志与排错](#日志与排错) |
| 同时跑多台机器人 | [多机器人](#多机器人) |
| 参与贡献 / 赞助 | [贡献指南](CONTRIBUTING.md) |
| 个人 / 企业怎么选 | [开发者指引](#开发者指引) |
| 许可证与合规 | [License](#license) |

> **QQ 机器人官方文档**：https://bot.q.qq.com/wiki/develop/api-v2/
>
> 使用本 SDK 默认你熟悉 **Java 基本语法**与 **Spring Boot** 开发体系。

## 环境要求

| 依赖 | 版本 |
|------|------|
| JDK | 17+ |
| Spring Boot | 3.x / 4.x（CI 矩阵 3.5.0 / 4.0.10；Boot 4 健康检查用独立适配类，spring-boot-health 以 optional 引入仅编译期） |
| Maven | 3.8+ |

```xml
<dependency>
    <groupId>io.github.xianlinb</groupId>
    <artifactId>qqbot-java-sdk</artifactId>
    <version>1.1.4</version>
</dependency>
```

> 1.1.4 已发布到 Maven Central，可直接使用上述依赖。

## 快速开始

### 第一步：配置 yml

支持**多机器人混排**（websocket / webhook 数量不限，也可只配一台）。所有节点均可不配置，不配即用默认值：

```yaml
xuanji:
  # ---- WebSocket 机器人（推荐，无需公网）----
  bots:
    - name: 机器人A                  # 本地标识；平台昵称连上网后自动获取
      mode: websocket
      app-id: 你的AppID
      app-secret: 你的AppSecret
      subscribe-all: true            # 默认：推荐集合（群/单聊 + 互动 + 官方默认开放位）
      # subscribe-all: false         # false 时必须填 events
      # events: [GROUP_AND_C2C_EVENT, GROUP_MEMBER_EVENT, INTERACTION]
      # event-pool-size: 4           # 该机器人独立事件线程池；不配则用共享池

  # ---- 追加 Webhook 机器人（需公网 HTTPS，端口限 80/443/8080/8443）----
  #   - name: 机器人B
  #     mode: webhook
  #     app-id: xxx
  #     app-secret: yyy
  #     path: /xuanji/webhook          # webhook 方式必须配置回调路径

  # 事件回调线程池（全部机器人共享，默认 8 线程 / 队列 2000）
  # event:
  #   pool-size: 8
  #   queue-capacity: 2000

  # 富媒体上传（可不配，默认 60s 连接 / 60s 请求 / 网络失败重试 1 次）
  # media:
  #   connect-timeout: 60s
  #   request-timeout: 60s
  #   retry: 1

  # 日志（默认：成功日志开、慢处理阈值 1000ms）
  # log:
  #   success: true
  #   slow-handler-ms: 1000

  # 原始报文（默认关闭；单条超过 4000 字符截断；开启前请确认日志合规）
  # debug:
  #   raw-payload: false
  #   raw-max-length: 4000
```

单机器人也可以用更短的旧写法（`xuanji.websocket.enable: true` + app-id/app-secret），两种写法等价。
WebSocket 首连失败默认终止应用启动，可加 `xuanji.websocket.fail-fast: false` 改为后台退避重试。

### 第二步：写第一个插件

创建一个类，加上 `@Xuanji`（已含 `@Component`），用事件注解标记方法即可。
单聊收到「你好」回复「你也好」，群聊被 @「你好」也回复「你也好」：

```java
@Xuanji // 已包含 @Component，无需再写
public class HelloPlugin {

    /** 单聊：收到「你好」回复「你也好」 */
    @C2cMessageCreateEvent
    @Command("你好")
    public void onC2cHello(C2cMessageCreate msg, Bot bot) {
        bot.c2c().reply(msg, "你也好");
    }

    /** 群聊：@机器人 说「你好」回复「你也好」 */
    @GroupAtMessageCreateEvent
    @Command(value = "你好", at = At.REQUIRED)
    public String onGroupHello(GroupAtMessageCreate msg) {
        return "你也好";
    }

    /** 群聊：@机器人 禁言 @张三 1（需要群全量消息权限） */
    @GroupMessageCreateEvent
    @Command(value = "\\s*禁言\\s*\\d+\\s*",
             type = CommandMatchType.REGEX, at = At.REQUIRED)
    public String onMute(GroupMessageCreate msg, Bot bot) {
        int minutes = Integer.parseInt(msg.contentWithoutMentions().replaceAll("\\D", ""));
        try {
            int n = bot.groups().muteMentioned(msg, Duration.ofMinutes(minutes));
            return "已禁言 " + n + " 人";
        } catch (PermissionException e) {
            return "需要群管理员权限";
        }
    }
}
```

`@Command("你好")` 默认就是 EXACT，不用再写 `type`。
旧写法 `@Xuanji @Component` 仍然有效。
回声用 `@GroupAtMessageCreateEvent` 即可；禁言命令依赖 `GROUP_MESSAGE_CREATE`（接收所有群消息），需要平台权限。

启动 Spring Boot 应用，日志出现 `[xuanji][websocket][{bot}] 网关已连接` 即接入成功。

> 群聊里记得 **@机器人** 再发「你好」；未 @ 的普通群消息不会触发带 `at = At.REQUIRED` 的指令。

### 场景门面：群 / 单聊 / 频道

新代码统一从场景入口走，不必记 `proactiveMsg*` / `passiveMsg*`：

| 场景 | 主动 | 被动 | 场景专属 |
|---|---|---|---|
| 群 | `bot.groups().send(groupOpenid, "文本")` | `bot.groups().reply(event, "文本")` | `muteMembers` / `muteMentioned` / `kickMembers` / `kickMentioned` |
| 单聊 | `bot.c2c().send(userOpenid, "文本")` | `bot.c2c().reply(event, "文本")` | `typing` / `recall` |
| 频道 | `bot.channels().sendText(channelId, "文本")` | `bot.channels().reply(event, "文本")` | Embed / Markdown / 论坛 / 音频 |

```java
// 主动
bot.groups().send("GROUP_OPENID", "公告");
bot.c2c().send("USER_OPENID", "在吗");

// 被动：自动带 msg_id + msg_seq
bot.groups().reply(msg, "收到");
bot.channels().reply(msg, OutgoingMessage.markdown("**收到**"));

// 批量禁言 / 禁言消息里 @ 的人
bot.groups().muteMembers("GROUP_OPENID", List.of("A", "B"), Duration.ofMinutes(1));
bot.groups().muteMentioned(msg, Duration.ofMinutes(1));
```

富类型统一用 `OutgoingMessage`：`text / markdown / image / media / ark / card / embed`。
旧 `replyMarkdown / replyArk / ...` 仍兼容，但新代码建议用 `reply(event, OutgoingMessage.xxx(...))`。

单聊/群聊/私聊的完整方法表见 [SDK 完全指南](SDK-GUIDE.md)。

### 语法糖速览

```java
/** 内容参数注入：String 参数直接拿到去掉 @ 后的正文 */
@GroupMessageCreateEvent
@Command(type = CommandMatchType.REGEX, value = "签到\\d+", at = At.REQUIRED)
public String onSign(GroupMessageCreate msg, String content) {
    return "签到成功：" + content;
}

/** at = At.NOT：仅未 @ 时触发（免打扰记录等场景） */
@GroupMessageCreateEvent
@Command(type = CommandMatchType.REGEX, value = ".*", at = At.NOT)
public void onNoAt(GroupMessageCreate msg) {
    log.info("[未@我] {}", msg.contentWithoutMentions());
}
```

- **返回值即回复**：方法返回 `String`（或 `PostMessage`）自动作为被动回复发送
- **content 注入**：方法参数声明 `String` 直接拿到匹配正文；声明 `Bot` 自动绑定为收到事件的那台
- **`@Order`**：插件类与方法都可标注，值小的先触发（Spring 语义）

### Webhook 方式

1. yml 切换：机器人 `mode: webhook` 并配置 `path`（每台各自配置，必须配置）
2. 开放平台配置回调地址：`https://你的域名:端口/xuanji/webhook`
3. 验签（Ed25519）、回调地址验证（op=13）、事件分发全部自动处理

## 核心概念

搞清这 5 件事，后面基本不会踩坑：

**1. 主动消息 vs 被动回复**

| | 触发方式 | 时效 / 次数 | 配额 |
|---|---|---|---|
| 被动回复 | 携带事件的 `msg_id`（或 `event_id`） | 群 **60 分钟 / 5 次**（开发者为群主或管理员时 50 次）；单聊 60 分钟 / 4 次 | 不占主动配额 |
| 主动消息 | 不带 `msg_id` | 无时效 | 单关系 **20 qpm + 1000 条/天**；Bot 维度按认证等级 |

被动额度用完后想继续对话，可以用 **群消息的 `msg_id` 私聊回复**该发送者（`replyC2cToGroupSender`），它走的是被动额度。

**2. 三个 ID 别混**

| 字段 | 从哪来 | 用途 |
|---|---|---|
| `msg_id` | 事件 `d.id` | 被动回复；同一 `msg_id` 多次回复要递增 `msg_seq` |
| `msg_seq` | SDK 自动递增 | 防「同 msg_id + msg_seq 重复发送失败」 |
| `event_id` | 事件信封最外层 `id` | 回复交互/进群等系统事件（与 msg_id 二选一） |

**3. openid 按 appid 隔离**

同一个群、同一个用户，对两台机器人是**不同的 openid**。A 机器人的 `group_openid` 给 B 用会报「无效或越权」。群场景还有 `member_openid`（群成员维度）、`user_openid`（单聊维度），别互相替换。

**4. 订阅有两层**

| 层 | 决定什么 | 生效方式 |
|---|---|---|
| `subscribe-all / events`（yml） | 平台推什么（WebSocket Identify 的 intents） | 改完需重连 |
| `bot.subscriptions()`（代码） | 已收到的事件是否分发给业务 | 即时生效，不影响平台推送 |

**5. 富媒体是三段式**

`上传拿 file_info → 带上 msg_type=7 和 media.file_info 发送`。
要平台托管图片（如 Markdown 里长期可用的图）走另一条：`mediaLibrary().upload(...)` 换 `qqbot-media://` 引用。

## 能力矩阵

| 能力域 | 覆盖 | 说明 |
|--------|------|------|
| 鉴权 | ✅ | token 获取/提前刷新/失败降级复用 |
| 群聊消息 | ✅ | 文本 / Markdown / 富媒体 / 图文卡片 / Ark / 引用 / 撤回 |
| 单聊消息 | ✅ | 同上 + 流式 / 输入中 / 互动召回 |
| 跨场景 | ✅ | 群消息 `msg_id` 私聊回复发送者 |
| 富媒体 | ✅ | URL / Base64（`uploadBase64`，走官方 `file_data`）/ 分片上传，独立超时与重试 |
| 素材管理 | ✅ | `qqbot-media://` 引用（10MB、100 张、90 天滑动） |
| 群管理 | ✅ | 信息 / 成员 / 黑名单 / 禁言 / 入群申请与审批 / 自动审批策略 / 群公告列表（需白名单） |
| 菜单与面板 | ✅ | 自定义菜单、指令面板 CRUD 与投放 |
| 机器人信息 | ✅ | 详情 / 分享链接 / 用户信息 |
| 事件 | ✅ | 55 类事件（53 可订阅）+ 目录 + 运行时订阅 |
| WebSocket | ✅ | 心跳、Resume、分片、close code 决策、状态快照 |
| Webhook | ✅ | Ed25519 验签、op=13、op=12 ACK |
| 错误码 | ✅ | 300 条 + 中文建议 + 异常分型 |
| **频道域**（guild/channel） | ✅ 已对齐 2026-12 文档 | 频道 / 子频道 / 消息 / 成员 / 身份组 / 权限 / 公告 / 精华 / 日程 / 表态 / 私信 / 论坛 / 音频，见 `bot.channels()` |

> **Base64 上传入口保留**：官方 `files` 接口没有 `base64` 字段，二进制直传字段是 `file_data`
> （内容为 Base64 字符串）。SDK 的 `uploadBase64(byte[]/String)` 方法名和用法不变，内部仍按
> Base64 写入 `file_data`；`uploadData(...)` 是同一能力的显式命名。≤5MB 直传，超过自动走分片上传。

## 事件与订阅

```yaml
bots:
  - name: botA
    subscribe-all: true        # 默认：推荐集合（群/单聊 + 互动 + 官方默认开放的频道位）
    # subscribe-all: false
    # events: [GROUP_AT_MESSAGE_CREATE, C2C_MESSAGE_CREATE, INTERACTION]   # 只订这几个
```

> `subscribe-all: true` 默认使用**推荐集合**：`GUILDS`、`GUILD_MEMBERS`、`PUBLIC_GUILD_MESSAGES`、
> `GROUP_AND_C2C_EVENT`、`INTERACTION`。刻意不默认带上需要申请的私域位（`GUILD_MESSAGES`、
> `FORUMS_EVENT`、`AUDIO_ACTION`、`MESSAGE_AUDIT` 等），避免新机器人一启动就 4014。
> 需要全部已知位时，用 `subscribe-all: false` + `events` 显式列出；事件名拼错会启动失败（不再回退到全部）。
> 若群/单聊位未获授权，网关仍会 4014，SDK 会降级为官方默认开放位并 WARN，此时群消息不会推送。
>
> **群成员/入群申请**：`recommended()` 刻意不含 `GROUP_MEMBER_EVENT (1<<24)`，群成员进/退和 `GROUP_JOIN_REQUEST` 需要显式加入该 intent；不要为了“全开”强行把私域位塞进默认值。

```java
// 查看全部事件：事件名 / 中文名 / intent / 可订阅 / 是否启用
List<Subscriptions.State> all = bot.subscriptions().list();

// 单个或批量开关（即时生效，不重连）
bot.subscriptions().disable("GROUP_MESSAGE_CREATE");
bot.subscriptions().disableAll(List.of("FRIEND_ADD", "FRIEND_DEL"));
bot.subscriptions().enableAll();

// 协议级 intents（决定平台推什么，改动需重连）
long bits = bot.intents();
```

可选 intent：`GROUP_AND_C2C_EVENT`、`GROUP_MEMBER_EVENT`（**群成员事件与入群申请是独立 intent，最容易漏**）、`INTERACTION`、`PUBLIC_GUILD_MESSAGES` 等。名称大小写不敏感，`-`/空格均可；未知名称会在启动期失败，不会回退到「订阅全部」。

注解一览见 [注解表](#注解表)，事件字段见 [SDK 完全指南](SDK-GUIDE.md)。

## 多机器人

- 全部机器人共用同一套插件代码；注入的 `Bot` 参数自动指向收到事件的那台，`bot.reply` 天然路由正确
- **openid 按 appid 隔离**，不能跨机器人混用
- `bot.platformName()` 是平台侧昵称（连上后自动获取），配置里的 `name` 只是本地标识
- `bot.connectionInfo()` 查状态：状态、接入方式、最后断开原因与 close code、距下次重连时间
- 重业务机器人可给它单独开事件线程池（`event-pool-size`），避免挤占其他机器人

## 配置参考

| 配置项 | 默认 | 说明 |
|--------|------|------|
| `xuanji.bots[].name` | app-id | **本地标识**；平台昵称连上后自动获取 |
| `xuanji.bots[].mode` | `websocket` | `websocket` / `webhook` |
| `xuanji.bots[].app-id` | 环境变量 `QQBOT_APP_ID` | AppID |
| `xuanji.bots[].app-secret` | 环境变量 `QQBOT_APP_SECRET` | AppSecret |
| `xuanji.bots[].subscribe-all` | `true` | 推荐集合；`false` 时必须配 `events` |
| `xuanji.bots[].events` | — | 指定 intent 名（`subscribe-all: false` 生效） |
| `xuanji.bots[].intents` | — | 旧字段，等价 `events` |
| `xuanji.bots[].event-pool-size` | 共享池 | 该机器人独立事件线程池 |
| `xuanji.bots[].path` | — | webhook 回调路径，`mode: webhook` 必配 |
| `xuanji.webhook.path` | — | 全局回调路径兜底（旧单机器人写法默认 `/xuanji/webhook`） |
| `xuanji.webhook.allow-validation` | `true` | 是否应答 op=13 地址验证；配置完成后可关 |
| `xuanji.webhook.rate-limit-qpm` | `0` | 每机器人每分钟回调上限；0=不限 |
| `xuanji.webhook.allowed-ips` | 空 | 回调来源 IP 白名单；空=不限 |
| `xuanji.webhook.require-json-content-type` | `true` | 是否要求 `application/json` |
| `xuanji.webhook.require-callback-ua` | `false` | 是否要求 `User-Agent: QQBot-Callback` |
| `xuanji.event.pool-size` | `8` | 共享事件池线程数；`0`=收包线程同步执行 |
| `xuanji.event.queue-capacity` | `2000` | 排队上限；满则回退到收包线程同步执行并告警，不丢事件 |
| `xuanji.media.connect-timeout` | `60s` | 富媒体上传连接超时 |
| `xuanji.media.request-timeout` | `60s` | 富媒体上传请求超时 |
| `xuanji.media.retry` | `1` | 网络类失败重试次数（业务错误不重试） |
| `xuanji.retry.max-retries` | `2` | API 重试次数（默认不重试 POST） |
| `xuanji.retry.retry-post` | `false` | 是否允许重试 POST（仅幂等场景开启） |
| `xuanji.observability.enable` | `true` | 有 Actuator/Micrometer 时启用健康与指标 |
| `xuanji.cluster.enabled` | `false` | 启用 Redis 跨实例 token/去重/msg_seq/配额/重放 |
| `xuanji.cluster.host` | `localhost` | Redis 主机 |
| `xuanji.cluster.port` | `6379` | Redis 端口 |
| `xuanji.cluster.prefix` | `qqbot` | Redis key 前缀 |
| `xuanji.log.success` | `true` | 成功日志开关 |
| `xuanji.log.slow-handler-ms` | `1000` | 慢处理阈值；`0`=关闭 |
| `xuanji.debug.raw-payload` | `false` | 打印原始报文与请求/响应体（生产建议关闭） |
| `xuanji.debug.raw-max-length` | `4000` | 原始报文单条截断长度；`0`=不截断 |
| `xuanji.websocket.enable` / `app-id` / `app-secret` | — | 旧单机器人写法 |
| `xuanji.websocket.subscribe-all` / `events` / `fail-fast` | `true` / — / `true` | 旧写法订阅与启动策略 |
| `xuanji.webhook.enable` / `app-id` / `app-secret` / `path` | — | 旧单机器人 webhook 写法 |

### 跨实例（Redis）

多副本部署时，把 `xuanji.cluster.enabled` 设为 `true`，并引入 Jedis（SDK 中是 optional 依赖）：

```xml
<dependency>
    <groupId>redis.clients</groupId>
    <artifactId>jedis</artifactId>
    <version>5.2.0</version>
</dependency>
```

```yaml
xuanji:
  cluster:
    enabled: true
    host: redis.internal
    port: 6379
    prefix: qqbot:prod
```

启用后自动替换：access_token 共享、事件去重、被动 msg_seq、主动配额、Webhook 防重放。
Redis 故障时 token/去重/seq/配额回退本地内存，防重放按安全优先拒绝；key 都带
`prefix`，便于多环境隔离。纯 Java 用户可用 `RedisStores.create(...)` +
`Bot.builder().clusterStores(...)` 手动装配。

## 日志与排错

统一格式，域 + 结局 + 字段 + 耗时：

```
[websocket/1905][OUT] 发送群消息 成功 [群=G1][msg_id=ROBOT1.0_...][http=200][cost=134ms]
[websocket/1905][OUT] 发送群消息 失败 [群=G1][err_code=40054003][message=机器人不是群成员][hint=请先将机器人加入群聊]
[websocket/1905][IN] 群聊艾特消息 [群ID=G1][消息ID=M1][内容=你好]
[websocket/1905][SLOW] 事件处理 慢 [cost=1200ms] 超过阈值 1000ms
```

排查顺序：**有没有连上**（`[WS]` 网关就绪/安排重连）→ **收到没有**（`[IN]`）→ **处理没有**（`[IN] 事件处理` + `[SLOW]`）→ **发出没有**（`[OUT]` 成功/失败带 `err_code`/`hint`）。

| 层级 | 开关 |
|---|---|
| 开发调试 | `logging.level.com.xuanji.qqbot: DEBUG` |
| 只看异常 | `logging.level.com.xuanji.qqbot: WARN` |
| 原始报文 | `xuanji.debug.raw-payload: true`（默认关闭，单条 4000 字符截断） |

完整排查说明见 [SDK 完全指南](SDK-GUIDE.md)。

## 消息类型一览

| 类型 | msg_type | 主动 | 被动 |
|------|----------|------|------|
| 文本 | 0 | `proactiveMsgGroup/C2c` | `reply` |
| Markdown（可挂内嵌键盘） | 2 | `proactiveMsg*Markdown(+Keyboard)` | `replyMarkdown(+Keyboard)` |
| Ark 卡片（23/24/37 模板） | 3 | `proactiveMsg*Ark` | `replyArk` |
| 输入中状态（仅单聊） | 6 | `typingC2c` | — |
| 富媒体（图片/语音/视频/文件） | 7 | `proactiveMsg*Media` | `replyMedia` |
| 图文卡片 | 8 | `proactiveMsg*Card` | `replyCard` |

被动时效（官方 2026-11-17 起）：单聊 60 分钟 / 4 次；**群聊 60 分钟 / 5 次**（开发者为该群群主或管理员时 50 次）。

Markdown / 文本内可嵌入：

- `<@member_openid>` 旧协议 @（实测可用）
- `<qqbot-at-user id="openid" />` 新协议 @
- `<qqbot-at-everyone />` @全体（需群管理员，每群每天 1 次）
- `<qqbot-cmd-enter/>` 回车指令、`<qqbot-cmd-input/>` 参数指令

对应 `MarkdownTags.at / atUser / atEveryone / cmdEnter / cmdInput`；图片用
`MarkdownImages.image(url, alt, 宽, 高)`，url 支持公网地址与 `qqbot-media://` 引用。

## Bot 能力表（动作方法）

| 方法 | 说明 |
|------|------|
| `bot.groups() / bot.c2c() / bot.channels() / bot.dm()` | **场景门面（最推荐）**：发消息、回复、禁言/踢人/频道动作/私信 |
| `bot.messaging() / mediaActions() / menus() / connection()` | 跨场景/富媒体/菜单/连接门面 |
| `group()` / `channel()` | 底层 API 兼容入口；新代码用 `groups().api()` / `channels().api()` |
| `getBotInfo()` | 获取机器人详情 |
| `getUserInfo(userOpenid)` | 用户基本信息（昵称/头像/union_openid/是否接受主动） |
| `generateShareUrl(callbackData?)` | 生成机器人分享/添加链接 |
| `proactiveMsgGroup / C2c(...)` | 主动发文本 |
| `proactiveMsg*Markdown / Ark / Card / Media` | 主动发其它类型 |
| `reply(event, content/body)` | 被动回复（自动带 msg_id/event_id，msg_seq 自增） |
| `replyMarkdown / replyArk / replyCard / replyMedia` | 被动回其它类型 |
| `replyC2cToGroupSender(userOpenid, groupMsgId, content)` | 用群消息 msg_id 私聊回复发送者（走被动额度） |
| `wakeupMsgC2c(...)` | 互动召回（30 天 4 周期） |
| `typingC2c(userOpenid, seconds)` | 「正在输入」 |
| `streamC2cFirst/Append/Finish/Text(...)` | 单聊流式消息 |
| `recallGroupMsg / recallC2cMsg(...)` | 撤回（2 分钟内，已撤回幂等） |
| `uploadMedia / uploadGroupMediaUrl / sendMedia(...)` | 富媒体上传与发送 |
| `mediaLibrary()` | 素材管理（平台托管图片，换 `qqbot-media://`） |
| `passiveMsgGroupWithReference(...)` | 引用回复 |
| `respondInteraction(id/event, code)` | 响应按钮互动（3 秒内） |
| `groups().api()` | 群管理底层 API |
| `groups().announcements(gid)` | 群公告列表（需平台白名单） |
| `c2c()` | 单聊场景（发送/回复/输入中/撤回） |
| `channels()` | 频道域（频道/子频道/消息/成员/身份组/权限/公告/精华/日程/表态/私信/论坛/音频） |
| `async()` | 异步门面（CompletableFuture），适合并行编排 |
| `joinApproval()` | 入群自动审批策略 |
| `menuPanel()` | 自定义菜单、指令面板 |
| `proactiveThrottle()` | 主动消息本地削峰（可选） |
| `subscriptions()` | 运行时事件订阅开关 |
| `connectionInfo()` / `connectState()` | 连接状态快照 / 枚举 |
| `platformName()` | 平台侧机器人昵称 |
| `events()` | 事件总线 |

`bot.groups().api()` 群管理能力：`getGroupInfo` / `getBotState` / `listMembers` / `getMember` / `batchRemoveMembers` /
`listBlacklist` / `blacklistAdd` / `blacklistDel` / `getRestrictChatSetting` / `muteMember` / `unmuteMember` /
`listJoinRequests` / `approveJoinRequest` / `declineJoinRequest`。

## 注解表

| 注解 | 作用 |
|------|------|
| `@Xuanji` | 标记插件类；已含 `@Component`，无需再写 |
| `@C2cMessageCreateEvent` | 单聊消息 |
| `@GroupAtMessageCreateEvent` | 群 @ 机器人消息（未开全量时） |
| `@GroupMessageCreateEvent` | 群消息（全量模式，含 @） |
| `@GroupAddRobotEvent` / `@GroupDelRobotEvent` | 机器人进群 / 退群 |
| `@GroupMemberAddEvent` / `@GroupMemberRemoveEvent` | 群成员加入 / 退出 |
| `@GroupMsgReceiveEvent` / `@GroupMsgRejectEvent` | 群推送开启 / 关闭 |
| `@C2cMsgReceiveEvent` / `@C2cMsgRejectEvent` | 单聊推送开启 / 关闭 |
| `@FriendAddEvent` / `@FriendDelEvent` | 添加 / 删除好友 |
| `@GroupJoinRequestEvent` | 用户申请加群 |
| `@SubscribeMessageStatusEvent` | 订阅消息授权变更 |
| `@InteractionCreateEvent` | 按钮等互动回调 |
| `@AnyEvent` | 接收全部事件，自行按 `event.type()` 细分 |
| `@ChannelMessageDeleteEvent` | 频道消息删除（MESSAGE_DELETE / PUBLIC_MESSAGE_DELETE / DIRECT_MESSAGE_DELETE） |
| `@AudioOrLiveChannelMemberEvent` | 音视频/直播子频道成员进出 |
| `@XuanjiListener("事件名")` | 旧版事件名绑定（仍可用；新代码建议用上面的具体注解） |
| `@Command` | 内容过滤与 @ 语义：`type`（默认 EXACT，可 PREFIX/SUFFIX/REGEX）、`at`（REQUIRED/ANY/NOT） |
| `@Order` | 插件类 / 监听方法执行顺序，值小的先触发 |

## 可靠性说明

- **错误码可查**：`ApiException` 带 `errCode / traceId / httpStatus / detail`，可用 `category()`、`hint()`、`describe()` 拿分类与中文建议；内置 300 条
- **异常按动作分型**：`RateLimitException`（退避）、`AuthException`（凭据）、`PermissionException`（权限，含 `requiredRole()`）、`MessageStateException`（过期/超次/去重/已撤回）、`MediaException`，全部继承 `ApiException`
- **日志统一格式**：`[bot][域] 动作 结局 [字段][err_code][http][cost]`，域含 `BOOT/AUTH/WS/HOOK/IN/OUT/MEDIA/ACT/SLOW`
- **结构化日志可选**：`SdkLog.setSink(...)` 或 `Bot.builder().logSink(...)`，实现须非阻塞
- WebSocket 断线自动重连：优先 Resume 补发遗漏事件；按官方错误码表决策（连接过期续传 / 会话失效重鉴权 / 下架封禁停止重连并告警）
- 心跳超时自动判死重连；重连退避 1s→60s 带抖动
- 事件重复推送按「事件类型 + messageId/eventId」去重，表态事件还带触发者；语义为 at-most-once（handler 失败不自动重放）
- Webhook：Ed25519 验签失败返回 401，`X-Bot-Appid` 路由；op=13 只接受安全格式的 `plain_token` 与新鲜 `event_ts`，配置完成后建议 `xuanji.webhook.allow-validation: false`
- **Spring 装配下**事件回调默认运行在有界线程池（`xuanji.event.pool-size`，默认 8，队列 2000），慢 handler 不阻塞收包；队列满时会回退到收包线程同步执行并告警，保证事件不丢；纯 Java 默认在收包线程同步执行，可用 `QqBotOptions.eventExecutor` 显式传入线程池
- access_token 自动刷新；刷新瞬时失败且旧 token 未真过期时继续复用

## 响应解析约定

平台文档与实际返回经常不一致，SDK 统一走 `com.xuanji.qqbot.json.Jsons` 做「宽松解析」，
调用方不会因为平台换了包装结构而 NPE：

| 规则 | 说明 |
|------|------|
| 取数组 | 节点本身是数组就用它；是对象就依次尝试 `data` / `list` / `roles` / `message_ids`…（剥一层包装） |
| 取文本 | 依次尝试候选键，跳过空值 |
| 取对象 | 只在候选键里找，找不到返回 null，不会把整个载荷当成子对象 |
| 取不到 | 返回空列表 / null，绝不抛解析异常给调用方 |

已知的结构差异都固化成了回归测试：`src/test/resources/fixtures/` 存放**真机抓到的原始响应**，
`RealPayloadFixturesTest` 逐份校验解析结果（分享链接两层结构、身份组包装、精华消息 message_ids、
论坛富文本两种形态、分片序号 1 起始…）。
**发现新的平台结构异常时：把原始报文存进 fixtures/ 并补一条断言**，下次平台再改会在 CI 里炸出来。

## 写你自己的契约测试

`com.xuanji.qqbot.test` 包随主 jar 提供两件测试工具，接入方不用真实机器人就能回归：

- **`FakeTransport`**：记录型假传输，拦截全部 HTTP（含预签名直传的 PUT），按路径返回预设响应；
- **`PayloadFixtures`**：加载真实报文（classPath 或文件），SDK 仓库 `src/test/resources/fixtures/` 里有联调抓到的样本可直接拷贝。

```java
FakeTransport fake = new FakeTransport()
        .withAccessToken()
        .respond("/v2/groups/G1/messages", "{\"id\":\"M1\"}")
        .respond("/v2/groups/G1/info", PayloadFixtures.read("/fixtures/group-info.json"));
Bot bot = Bot.builder().appId("1").appSecret("s").transport(fake).build();

bot.proactiveMsgGroup("G1", "hi");
assertEquals("/v2/groups/G1/messages", fake.last().uri().getPath());
```

`fake.apiRequests()` 剔除 token 获取与直传 PUT，`fake.putRequests()` 单独看直传；
`fake.clear()` 在断言之间清记录。真实报文回归的做法见 `RealPayloadFixturesTest`。

## 开发者指引

| 你是谁 | 建议路线 |
|--------|----------|
| 个人 / 小团队 | 直接按本文快速开始；先跑通单机器人，再考虑多机器人；出错先看 `[OUT] ... 失败` 里的 `hint` |
| 企业 / 平台方 | 关注可观测（健康检查 / 指标 / MDC）、异步与重试、跨实例限流、密钥管理、发布工程——详见 [SDK 完全指南](SDK-GUIDE.md) |

## K8s 探针建议

SDK 额外注册了就绪指标 `qqbotReadiness`（Bean 名）：

```yaml
management:
  endpoint:
    health:
      group:
        liveness:
          include: ping            # 进程活着即可，不要把机器人连接放进 liveness
        readiness:
          include: qqbotReadiness  # CONNECTED/WEBHOOK=UP；建连/重连=OUT_OF_SERVICE(503)；CLOSED=DOWN
```

主健康检查 `qqbot` 适合给人看（含每台机器人的 close code、重连倒计时）；
`qqbotReadiness` 适合 K8s readiness，避免网络抖动时被 liveness 误杀重启。

## 参与贡献

- 使用问题：QQ 群 [1019955788](https://qm.qq.com/q/1019955788) 或 GitHub Discussions
- Bug / 功能建议：按 [Issue 模板](.github/ISSUE_TEMPLATE/) 提交
- PR：先读 [CONTRIBUTING.md](CONTRIBUTING.md)
- 安全漏洞：走私密报告，见 [SECURITY.md](SECURITY.md)
- 行为准则：[CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md)
- 邮箱：`3078267160@qq.com`
- 赞助与多人维护路线：[贡献指南](CONTRIBUTING.md)

## License

本项目使用 **MIT License**，完整文本见仓库根目录 [LICENSE](LICENSE)；第三方依赖与商标声明见 [NOTICE](NOTICE)。

> "QQ" 与 "QQ 机器人" 为腾讯商标。本项目是基于官方公开文档（api-v2）的独立非官方客户端，
> 与腾讯无隶属、背书或赞助关系。


