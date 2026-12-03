# QQ 机器人 Java SDK · 设计方案（轻量 / 纯 SDK）

> **本文为初始设计文档（立项时的方案快照），实现细节可能与代码/用户 README 存在偏差，请以代码与根目录 `README.md` 为准。**

> **定位一句话**：用 Java 语言本身的能力，薄封装 QQ 官方 OpenAPI + 事件通道；**只提供 SDK 能力，不做 Bot 框架**。  
> 不做：指令路由、对话状态机、ORM、DI 容器绑定、多 IM 抽象。  
> 对标物是官方三个 SDK 的「客户端 + 事件循环」层，不是 Spring Boot 应用模板。

---

## 0. 为什么是单模块

**单模块足够，且是正确答案。**

| 担心 | 实际 |
|------|------|
| 核心是否要和 Spring 拆开 | 核心 **完全不依赖 Spring**；谁要用 Spring，自己 `new` 一个 Bean 即可 |
| starter 是否必须单独 jar | 不必须。需要时在业务工程里写 10 行装配，或以后再加可选模块 |
| 频道/群接口变多要不要拆 | 包分层即可；Maven 多模块是发布与依赖治理问题，0.x 阶段收益低 |

**结论**：一个 artifact `com.xuanji:qqbot-sdk`，一组包，零框架绑架。

```
qqbot-sdk (single jar)
└── com.xuanji.qqbot.*
```

依赖面（目标）：

| 依赖 | 必需？ | 说明 |
|------|--------|------|
| Jackson (`jackson-databind`) | 是（默认） | JSON；若愿意可做成可选 SPI，默认仍建议带上 |
| SLF4J API | 是 | 只打日志，不绑实现 |
| JDK HttpClient | 是（内置） | HTTP + WebSocket |
| JDK Ed25519 | 是（内置） | Webhook 验签 |
| Spring / Lombok / OkHttp / Netty | **否** | 一律不进 core |

运行时足迹：1 个业务 jar + Jackson + 自己的 slf4j 绑定。

---

## 1. 设计原则（Java 味，而不是把 botpy 译成 Java）

| 原则 | 落地 |
|------|------|
| 不可变优先 | 请求体 / 事件用 `record` + 静态工厂 / builder |
| 类型收窄 | `sealed` 表示消息类型、事件大类；避免到处 `int msg_type` |
| 少魔法 | 不用注解扫描、不用 classpath 自动「注册全世界」；显式 `on(...)` |
| 同步 API 为主，异步可选 | OpenAPI 调用默认同步（服务端线程池友好）；WS 回调可同步或投递 `Executor` |
| 失败显式 | `err_code` → 带字段的检查异常/非检查异常约定统一；不靠 message 字符串 |
| 零全局状态 | 不搞隐式单例 Client；一切经 `QqBot` 实例 |
| 资源可关 | `QqBot` 实现 `AutoCloseable`，关 WS、关 HttpClient、停调度器 |

### 1.1 会用到的 Java 特性（对应实现点）

| Java 特性 | 用途 |
|-----------|------|
| `record` | API 响应、事件负载、配置 |
| `sealed interface` | `MessageBody` / `Event` 分层 |
| `switch` 模式匹配 | 按 `t` / `msg_type` 分发与反序列化 |
| `sealed` + 穷尽 | 编译期逼业务处理全部事件子类（若选用 sealed 事件树） |
| `java.net.http.HttpClient` | 零三方 HTTP；`send` / `sendAsync` |
| `HttpClient.WebSocket` | 长连接，无 Netty |
| `CompletableFuture` | 可选异步 API 与 WS 内部状态 |
| `Executor` / 虚拟线程（可配） | 事件回调；Java 21+ 可 `Executors.newVirtualThreadPerTaskExecutor()` |
| `Optional` | 可选字段（对外 API 边界适度使用，模型内部可用 nullable + 注释） |
| `AutoCloseable` | 生命周期 |
| `ServiceLoader`（可选） | 自定义 `HttpTransport` / `JsonCodec` 插件点 |
| 模式匹配 `instanceof` | Webhook/WS payload 归一化 |
| 文本块 / stripIndent | 错误说明、示例 |

**刻意不用**：

- Spring `@Configuration` 进核心
- 字节码增强、AOP
- 注解驱动的事件总线（可用极轻量 `on(EventType, Consumer)`；若加注解，也只做可选运行时反射，不依赖 Spring）

---

## 2. 模块与包（单模块内）

```
com.xuanji.qqbot
├── QqBot                    # 门面，AutoCloseable
├── QqBotOptions             # record 配置
├── auth/
│   ├── Credentials          # record(appId, secret)
│   └── AccessToken          # record(token, expiresAt)
├── http/
│   ├── Transport            # 接口：exchange
│   ├── JdkTransport         # 默认实现
│   ├── HttpExchange         # request/response 原语
│   └── ApiCall              # 路径 + 序列化 + 鉴权 + 解错误码
├── json/
│   └── Json                 # Jackson 封装（可换 codec）
├── api/
│   ├── Api                  # 各分组入口，由 QqBot 暴露
│   ├── MessageApi           # 单聊+群聊（可再拆 C2c/Group）
│   ├── MediaApi
│   ├── UserApi
│   ├── GroupAdminApi        # 成员/禁言等，按需增长
│   └── GatewayApi
├── model/
│   ├── message/
│   ├── keyboard/
│   ├── media/
│   └── ids/                 # UserOpenid, GroupOpenid 强类型 id（可选）
├── event/
│   ├── Event                # sealed 根
│   ├── EventType            # 常量字符串 + Intents
│   ├── Intents              # 位运算
│   ├── Events               # 分发器（轻量）
│   └── payload/             # 具体事件 record
├── ws/
│   ├── GatewayClient
│   ├── Session              # session_id, seq
│   └── WsState              # enum 状态机
├── webhook/
│   ├── Ed25519
│   └── WebhookCodec         # 验签 + 解析 + ACK JSON
└── util/
```

---

## 3. 对外 API 形态（目标手感）

### 3.1 构建与关闭

```java
try (QqBot bot = QqBot.builder()
        .appId(appId)
        .appSecret(secret)
        .build()) {

    bot.api().message().postGroupText(groupOpenid, "hello");

    bot.events().on(EventType.GROUP_AT_MESSAGE_CREATE, e -> {
        // e: 已反序列化的 GroupAtMessage
        bot.api().message().postGroupText(e.groupOpenid(), "echo: " + e.content(),
                Reply.to(e.id()).seq(1));
    });

    bot.gateway().connect(bot.events(), Intents.groupAndC2c());
}
```

要点：

- **一个入口 `QqBot`**，不用先学 Client/Api/Service 三层名词
- 事件是 **`EventType` + 类型安全 payload**（泛型或 sealed）
- 关闭即停一切后台线程

### 3.2 同步 OpenAPI

```java
MessageRef ref = bot.api().message().postUserText(userOpenid, "你好", Reply.to(msgId));
bot.api().message().recallUser(userOpenid, ref.id());

FileInfo file = bot.api().media().uploadGroupUrl(groupOpenid, FileType.IMAGE, url);
bot.api().message().postGroupMedia(groupOpenid, file, Reply.to(msgId));
```

返回值用 `record`（如 `MessageRef(String id, String timestamp)`）。

### 3.3 配置（record，不可变）

```java
public record QqBotOptions(
        Credentials credentials,
        URI baseUri,                 // 默认 https://api.bot.qq.com
        Duration connectTimeout,
        Duration requestTimeout,
        Duration tokenRefreshMargin, // 默认 90s
        Executor eventExecutor,      // null = 调用线程直接跑
        boolean sandbox
) {
    public static QqBotOptions defaults(Credentials c) { ... }
}
```

Builder 只是语法糖，最终仍收到 immutable options。

### 3.4 Webhook（不绑 Spring）

```java
WebhookCodec codec = WebhookCodec.of(secret);

// 任意 HTTP 框架里：
if (codec.isValidation(body)) {                 // op == 13
    return codec.validationResponse(body);      // plain_token + signature
}
if (!codec.verify(signatureHeader, timestampHeader, rawBody)) {
    throw new Unauthorized();
}
Event e = codec.decode(rawBody);
events.dispatch(e);
return Map.of("op", 12);                        // HTTP Callback ACK
```

Spring / Javalin / Helidon / 裸 HttpServer 都能挂；SDK 不认识 Servlet。

### 3.5 WebSocket

内部状态机（不暴露成「框架生命周期钩子」）：

```
connect → Hello → Identify → Ready → Heartbeat*
                ↘ Resume ←─ 断线（有 session 时）
```

```java
GatewayConnection conn = bot.gateway().connect(intents);
// conn.session() -> Optional<Session>
// conn.close()
```

- 默认 `shard = [0,1]`
- `SessionStore` 接口：默认内存；用户可自备 Redis 实现（只存 `session_id` + `seq`）
- 事件投递：`eventExecutor == null` → 在 WS 读线程调 listener（文档警告勿阻塞）；否则丢进 Executor

---

## 4. 模型：record + sealed

### 4.1 请求

```java
public record PostMessage(
        MsgType msgType,
        String content,
        Markdown markdown,
        Keyboard keyboard,
        String msgId,
        String eventId,
        Integer msgSeq,
        MediaInfo media,
        MessageReference messageReference,
        Boolean isWakeup,
        InputNotify inputNotify
) {
    public static PostMessage text(String content) { ... }
    public static PostMessage markdown(String content) { ... }
    public static PostMessage media(FileInfo fi) { ... }
    // with* 方法返回新实例（copy）
    public PostMessage reply(String msgId, int seq) { ... }
}
```

序列化：`@JsonProperty` 对齐官方 snake_case；`NON_NULL` 去掉空字段。

### 4.2 事件（sealed）

```java
public sealed interface Event permits MessageEvent, GuildEvent, InteractionEvent, ... {}

public sealed interface MessageEvent extends Event
        permits C2cMessageCreate, GroupAtMessageCreate, GroupMessageCreate, ... {}

public record GroupAtMessageCreate(
        String id,
        User author,
        String content,
        String groupOpenid,
        Integer messageType,
        MessageScene messageScene,
        List<MessageAttachment> attachments,
        ...
) implements MessageEvent {}
```

业务侧：

```java
bot.events().on(GroupAtMessageCreate.class, e -> { ... });
```

比「全靠字符串 + JsonNode」更 Java；比「继承 Client 重写 50 个空方法」更轻。

### 4.3 可选强类型 ID

```java
public record UserOpenid(String value) { }
public record GroupOpenid(String value) { }
```

避免单聊/群聊参数传反。0.1 可先 `String`，0.2 再收紧。

---

## 5. 鉴权与 HTTP（最小实现）

### 5.1 Token

- `AccessTokenSource`：同步获取当前 token
- 内部：内存缓存 + 过期前 margin 刷新 + 单飞（同一时刻只有一个线程去换票）
- **不**引入定时线程也可以：懒加载 + 90s margin 足够多数场景；可选 `ScheduledExecutorService`

### 5.2 Transport

```java
public interface Transport extends AutoCloseable {
    HttpExchange exchange(HttpExchange req) throws IOException, InterruptedException;
}
```

默认 `JdkTransport`：

- `HttpClient.newHttpClient()`（或 builder 超时）
- 每个 API 调用：拼 URL → 加 `Authorization: QQBot {token}` → 发 → 读 body
- `err_code != 0` → `ApiException(int errCode, String message, String traceId)`

重试：**默认不重试写操作**（防重复发消息）。读操作可选简单重试。

### 5.3 Webhook 签名（JDK 标准库）

```java
// 与官方算法一致：secret → repeat → 32B seed → Ed25519
// verify: msg = timestamp + rawBody
public static boolean verify(byte[] publicKey, String timestamp, byte[] body, byte[] sig)
```

单测钉死官方 DEMO 向量。

---

## 6. 线程模型（说清楚就行，不搞复杂）

| 场景 | 线程 |
|------|------|
| OpenAPI 同步调用 | 调用方线程（你的 Web 请求线程 / 主线程） |
| WS 读事件 | JDK 内部回调线程 |
| 事件 listener | 默认回调线程；可选传入 `Executor` |
| Token 刷新 | 触发调用的线程（带锁） |
| 心跳 | 单线程 `ScheduledExecutorService` |

Java 21+ 用户可自行：

```java
.eventExecutor(Executors.newVirtualThreadPerTaskExecutor())
```

SDK **不强制**虚拟线程（保持 17 兼容）；文档写明 21 推荐用法。

不引入结构化并发（preview/版本敏感）；接口留 `Executor` 即可扩展。

---

## 7. 明确不做的「框架味」

| 不做 | 替代 |
|------|------|
| `@BotApplication` 组件扫描 | 用户自己 `new QqBot` |
| 指令框架 `/help` 路由 | 业务 `switch (content)` |
| 插件市场、middleware 链 | 要 middleware 就自己包一层 `Transport` |
| 内嵌 Web 容器 | Webhook 只给纯函数 + 小工具类 |
| 全局 `BotFactory.getInstance()` | 禁止 |
| 注解 AOP 缓存/限流 | 可选极简 `RateLimiter` 工具，非必须 |

若用户要 Spring Boot，README 给一段 **15 行** 示例即可，不单独维护 starter 也行。

---

## 8. 与「重型 bot 框架」对比表

| 维度 | 本 SDK | 重型框架 |
|------|--------|----------|
| 职责 | 协议客户端 | 应用运行时 |
| 依赖 | Jackson + slf4j | Web 全家桶 + AOP + … |
| 学习 | 会 Java HTTP 就会 | 学插件/生命周期/DSL |
| 测试 | 可 mock Transport | 要起容器 |
| 体积 | 小 | 大 |

---

## 9. 实现范围（0.1）

**做**：

1. `QqBot` / options / close  
2. Token 刷新  
3. `JdkTransport` + `ApiException`  
4. 单聊/群聊：文本、Markdown、Keyboard、撤回、被动回复参数  
5. URL 富媒体上传 +（可跟）分片上传  
6. `Intents` + 事件解析（至少 C2C / GROUP_AT / INTERACTION）  
7. WS 连接/心跳/Resume  
8. Webhook 验签 + decode + validation  
9. `on(EventType|Class, handler)` 分发  

**不做（0.1）**：

- 频道全量管理、论坛、音频  
- 流式单聊（可 0.2）  
- 分片多连接（接口预留）  
- Spring starter（示例代码代替）  
- 指令框架  

---

## 10. 包名与构建（对齐当前仓库）

```xml
<groupId>com.xuanji</groupId>
<artifactId>qqbot-sdk</artifactId>
<version>0.1.0-SNAPSHOT</version>
```

当前 `pom.xml` 是 Spring Boot parent + webmvc 脚手架。改为 **纯库** 时建议：

- parent 可改为无 parent 或仅保留简单 pom；或继续用 Spring Boot BOM 只为版本管理（**去掉** `spring-boot-starter-webmvc`）
- `packaging=jar`
- 依赖：`jackson-databind`、`slf4j-api`、测试用 `junit-jupiter` + `mockwebserver` 或手写 mock `Transport`
- `src/test` 保留；`QqBotSdkApplication` 启动类可删（那是应用模板残留）

---

## 11. 目标源码树（单模块）

```
qqbot-sdk/
├── pom.xml
├── docs/
├── src/main/java/com/xuanji/qqbot/
│   ├── QqBot.java
│   ├── QqBotOptions.java
│   ├── auth/
│   ├── http/
│   ├── json/
│   ├── api/
│   ├── model/
│   ├── event/
│   ├── ws/
│   ├── webhook/
│   └── util/
└── src/test/java/com/xuanji/qqbot/
```

---

## 12. 里程碑（缩到能落地）

| 阶段 | 交付 | 约估 |
|------|------|------|
| **S0** | 改 pom 为纯库；`QqBot`+Transport+Token+ApiException | 0.5d |
| **S1** | 发文本/Markdown、被动回复、撤回；单测 | 1–2d |
| **S2** | 事件 record + `on(Class)`；Intents；JSON 解码 | 1d |
| **S3** | WS 心跳 Identify Resume | 2d |
| **S4** | Webhook Ed25519 + validation + ACK | 1d |
| **S5** | 富媒体 URL/分片；examples 两个 main | 1–2d |

总计约 **一周内**可到可用 0.1，而不是先铺框架。

---

## 13. 示例（最终要长成这样）

```java
public final class EchoMain {
    public static void main(String[] args) throws Exception {
        try (QqBot bot = QqBot.builder()
                .appId(System.getenv("QQBOT_APP_ID"))
                .appSecret(System.getenv("QQBOT_APP_SECRET"))
                .build()) {

            bot.events().on(GroupAtMessageCreate.class, msg ->
                    bot.api().message().postGroupText(
                            msg.groupOpenid(),
                            "echo: " + msg.content(),
                            Reply.to(msg.id()).seq(1)));

            bot.gateway().connect(Intents.of(Intents.GROUP_AND_C2C_EVENT));
            Thread.currentThread().join();
        }
    }
}
```

---

## 14. 答你的两个问题

### 「是不是轻量 Java 独有特性 SDK？」

是。设计收敛为：

- 配置/事件/消息 **record + sealed**
- **JDK HttpClient / Ed25519 / WebSocket**，HTTP 与签名零三方
- 同步 API + 可选 Executor，不用 Spring 生命周期
- `AutoCloseable` 门面，无全局单例

### 「单模块不够吗？」

**单模块够了。** 多模块只在「core 与 starter 必须分开发版、分依赖树」时才有必要；本 SDK 核心不绑 Spring，starter 可有可无，因此 **保持单 jar**。以后若真要发 `qqbot-spring-boot-starter`，再从同一源码树加模块即可，不影响现在决策。

---

## 15. 待你点头后即可开工的默认决策

若无额外偏好，按下列默认开写 S0：

1. **单模块** `com.xuanji:qqbot-sdk`  
2. HTTP：**JDK HttpClient**  
3. JSON：**Jackson**  
4. 事件：**`on(Class, Consumer)` + 少量 `EventType` 字符串**（不搞注解扫描）  
5. 一期：**WS + Webhook 都做**（Webhook 很薄，验签即可）  
6. Java：**17**（与现 pom 一致）  
7. 清理 Spring Boot 应用骨架，改为纯库 pom  

确认或改任一条后，直接从 S0 动代码。
