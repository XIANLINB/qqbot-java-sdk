# QQ 机器人开放平台 · 开发文档

> 信息来源：[官方文档 api-v2](https://bot.q.qq.com/wiki/develop/api-v2/)  
> 整理时间：2026-09-10（对应官方近期更新至 20260903 变更）  
> 用途：本仓库 Java SDK 开发与业务机器人对接时的内部查阅手册

官方仅有 Python / Go / Node.js SDK，本项目目标是补齐 **Java SDK**。文档中凡标注「SDK 落点」的内容，均对应 `docs/design/JAVA-SDK-DESIGN.md` 中的模块划分。

## 官方 SDK 参考

| 语言 | 仓库 | 说明 |
|------|------|------|
| Python | [tencent-connect/botpy](https://github.com/tencent-connect/botpy) | 装饰器/继承 Client + 异步事件 |
| Go | [tencent-connect/botgo](https://github.com/tencent-connect/botgo) | 插件式 middleware + 分片 |
| Node.js | [tencent-connect/bot-node-sdk](https://github.com/tencent-connect/bot-node-sdk) | 声明式 API 封装 + WSS |

> 官方声明：SDK 仅提供接入参考，能力边界**以官方文档为准**。

## 文档索引

### 起步

| 文档 | 内容 |
|------|------|
| [01 · 快速开始](guide/01-快速开始.md) | 注册、票据、域名、调用方式、响应结构 |
| [02 · 鉴权与凭证](guide/02-鉴权与凭证.md) | `access_token` 获取 / 刷新 / 使用 |
| [03 · 事件订阅](guide/03-事件订阅.md) | WebSocket / Webhook / Intents / OpCode |
| [04 · 消息收发](guide/04-消息收发.md) | 单聊 / 群聊 / 频道、主动被动、频控、去重 |
| [05 · 富媒体](guide/05-富媒体.md) | 上传、分片、file_info、类型限制 |
| [06 · 消息类型与交互](guide/06-消息类型与交互.md) | Markdown、Keyboard、流式消息 |
| [07 · 群管理](guide/07-群管理.md) | 群成员 / 禁言 / 入群审批 / 黑名单 |
| [08 · 错误码速查](guide/08-错误码速查.md) | HTTP 状态码、公共错误码、业务错误码 |
| [11 · 架构与集群](guide/11-架构与集群.md) | 分层、收发流程、Bot/门面、Redis 跨实例 |
| [12 · GitHub 协作与赞助](guide/12-GitHub协作与赞助.md) | Issue/PR、多人维护、发布、赞助 |
| [13 · 场景能力与用法](guide/13-场景能力与用法.md) | 单聊/群聊/私聊、频道能力与方法速查 |

### 设计

| 文档 | 内容 |
|------|------|
| [Java SDK 设计方案](design/JAVA-SDK-DESIGN.md) | 模块划分、技术选型、API 设计、里程碑 |

### 评审与对照

| 文档 | 内容 |
|------|------|
| [SDK vs 官方 API 能力对照](review/2026-12-SDK-vs-官方API-能力对照.md) | 场景门面、官方接口、事件、缺口清单 |

## 一分钟速览

```
1. 在开放平台创建机器人 → 拿到 AppID + AppSecret
2. POST /app/getAppAccessToken → access_token（7200s，需自行刷新）
3. 调 OpenAPI：Base = https://api.bot.qq.com
   Header: Authorization: QQBot {ACCESS_TOKEN}
4. 收事件：
   - WebSocket：GET /gateway → 连 wss → Identify → 心跳 → Resume
   - Webhook：管理端配回调地址（80/443/8080/8443）+ Ed25519 签名校验
5. 收到消息事件 → 用 msg_id / event_id 做被动回复（有有效期与次数限制）
```

## 三大场景对照

| 场景 | 发送 | 接收事件 | 被动有效期 | 被动次数 |
|------|------|----------|------------|----------|
| QQ 单聊 | `POST /v2/users/{user_openid}/messages` | `C2C_MESSAGE_CREATE` | 60 分钟 | 4 次 |
| QQ 群聊 | `POST /v2/groups/{group_openid}/messages` | `GROUP_AT_MESSAGE_CREATE` / `GROUP_MESSAGE_CREATE` | 60 分钟 | 5 次（群主/管理员 50 次） |
| 频道 | 子频道消息 / 频道私信 | `AT_MESSAGE_CREATE` 等 | 5 分钟 | — |

## 身份 ID 体系（重要）

不同 AppID 下 **openid 互不相通**：

| 名称 | 场景 | 说明 |
|------|------|------|
| `user_openid` | 单聊 | 用户对该机器人的唯一标识 |
| `group_openid` | 群聊 | 群对该机器人的唯一标识 |
| `member_openid` | 群聊 | 群成员在该群+机器人下的标识 |
| 频道 `openid` | 频道 | 频道场景另一套 ID |

跨业务关联需等待平台未来的 `unionid` 类机制；当前 `union_openid` / `union_user_account` 可能为空。

## 近期变更要点（2026）

- **20260903**：新增群成员管理（列表 / 详情 / 批量移除 / 黑名单）
- **20260812**：自定义菜单（全局菜单查询/修改）、指令面板管理
- **20260810**：所有 OpenAPI 域名统一为 `api.bot.qq.com`；群/C2C Markdown 新增 `force_verify_image_resource`；群禁言、入群审批、入群自动策略、入群申请事件
- **2026/04/23**：单聊/群聊自定义 Markdown 对所有机器人开放（频道场景仍需内邀）

---

**免责**：本文档为内部开发摘要，字段与频控可能随官方更新变化；上线前请对照 [官方文档](https://bot.q.qq.com/wiki/develop/api-v2/) 核实。
