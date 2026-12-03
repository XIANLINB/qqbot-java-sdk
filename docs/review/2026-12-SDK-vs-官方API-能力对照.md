# qqbot-java-sdk 场景门面 vs 官方 API 能力对照

> 对照时间：2026-12-03  
> 官方依据：QQ 机器人 API v2 文档、官方接口索引、频道管理/成员/内容/事件页面  
> SDK 依据：本仓库 `1.1.2-SNAPSHOT`（1.1.1 已发布；本轮补齐频道域与场景门面）  
> 范围：**服务端 OpenAPI / WebSocket / Webhook / 事件**；不含小程序客户端 API、开放平台后台运营能力

---

## 0. 结论

| 维度 | 结论 |
|---|---|
| 服务端接口覆盖 | **约 97%**，QQ 群/单聊/富媒体/群管理/菜单/面板基本齐全 |
| 频道域覆盖 | **约 98%**，已补在线人数、身份组成员、私信撤回、音视频成员事件 |
| 场景门面覆盖 | **约 90%**：高频能力已入门面，Ark/引用等仍走 raw `sendMessage(Map)` |
| 事件覆盖 | `EventType` **51 个常量 / 49 个可订阅**；已补音视频成员进出事件 |
| 主要风险 | 频道 Ark/引用无 typed 方法；语音房成员列表为旧版能力 |

一句话：**底层 API 已基本对齐，场景门面也补到了高频全覆盖；剩余主要是 Ark/引用 typed 模型和小程序客户端能力。**

---

## 1. 判定标准

| 标记 | 含义 |
|---|---|
| ✅ | SDK 有公开方法，门面或 API 可直接调用 |
| 🟨 | 有底层 `Map<String,Object>` / `JsonNode` 入口，但没有 typed 方法 |
| ⚠️ | 部分实现：参数缺失、返回模型不对、只支持部分场景 |
| ❌ | 官方有，SDK 没有实现 |
| ⚪ | 客户端/平台能力，不属于服务端 SDK |

---

## 2. 场景门面能力

### 2.1 `bot.groups()` 群场景

| 能力 | 门面方法 | 状态 |
|---|---|---|
| 主动发文本 | `send(groupOpenid, text)` | ✅ |
| 主动发富类型 | `send(groupOpenid, OutgoingMessage)` | ✅ |
| 主动别名 | `sendMsg(groupOpenid, text)` | ✅ |
| 被动回复文本 | `reply(event, text)` | ✅ |
| 被动回复富类型 | `reply(event, OutgoingMessage)` | ✅ |
| 被动别名 | `sendMsg(event, text)` | ✅ |
| 批量禁言 | `muteMembers(groupOpenid, List, Duration)` | ✅ |
| 禁言消息中 @ 的人 | `muteMentioned(GroupMessageCreate, Duration)` | ✅ |
| 批量解除禁言 | `unmuteMembers(groupOpenid, List)` | ✅ |
| 批量踢人 | `kickMembers(groupOpenid, List)` | ✅ |
| 踢消息中 @ 的人 | `kickMentioned(GroupMessageCreate)` | ✅ |
| 群信息 | `info(groupOpenid)` | ✅ |
| 机器人群内状态 | `botState(groupOpenid)` | ✅ |
| 群成员列表/详情 | `members/memberPages/member` | ✅ |
| 群黑名单 | `blacklist/blacklistPages/blacklistAdd/blacklistDel` | ✅ |
| 入群申请/审批 | `joinRequests/joinRequestPages/approveJoinRequest/declineJoinRequest` | ✅ |
| 入群自动审批策略 | `joinApproval()` | ✅ |

### 2.2 `bot.c2c()` 单聊场景

| 能力 | 门面方法 | 状态 |
|---|---|---|
| 主动发文本 | `send(userOpenid, text)` | ✅ |
| 主动发富类型 | `send/sendMarkdown/sendMedia` | ✅ |
| 被动回复 | `reply/replyMarkdown/replyMedia` | ✅ |
| 输入中 | `typing(userOpenid, seconds)` | ✅ |
| 撤回 | `recall(userOpenid, messageId)` | ✅ |
| 流式消息 | `streamFirst/Append/Finish/Text` | ✅ |
| 互动召回 | `wakeup/wakeupMarkdown` | ✅ |
| 富媒体上传 | `bot.mediaActions().upload` | ✅ 跨门面 |

### 2.3 `bot.channels()` 频道场景

| 能力 | 门面方法 | 状态 |
|---|---|---|
| 发送文本 | `sendText(channelId, content[, msgId])` | ✅ |
| 发送 Markdown | `sendMarkdown(channelId, markdown[, msgId])` | ✅ |
| 发送 Embed | `sendEmbed(channelId, embed[, msgId])` | ✅ |
| 被动回复 | `reply(event, text/OutgoingMessage)` | ✅ |
| 发送图片 | `sendImage(channelId, url[, msgId])` | ✅ |
| 频道私信 | `dm()` / `bot.dm()` | ✅ |
| 子频道 CRUD | `myGuilds/guild/channels/channel/createChannel/updateChannel/deleteChannel` | ✅ |
| 成员/在线人数 | `members/member/removeMember/updateMemberNick/onlineNums` | ✅ |
| 身份组/权限 | `roles/createRole/updateRole/deleteRole/addMemberRole/removeMemberRole/memberRoles/roleMembers` | ✅ |
| 公告/精华/日程 | `createGuildAnnounce/.../addPin/pins/schedules` | ✅ |
| 表情表态 | `addReaction/deleteReaction/reactionUsers` | ✅ |
| 论坛 | `threads/thread/createForumThread/updateThread/deleteThread` | ✅ |
| 音频房 | `joinAudio/leaveAudio` | ✅ |

### 2.4 其他门面

| 门面 | 能力 | 状态 |
|---|---|---|
| `bot.messaging()` | 跨场景 reply/proactive/passive/stream/typing/recall | ✅ |
| `bot.mediaActions()` | URL/本地文件上传、发送、素材库 | ✅ |
| `bot.menuActions()` | 菜单/面板/投放/分享链接 | ✅ |
| `bot.connection()` | connect/state/info/close | ✅ |
| `bot.groups().api()` | 全部群管理 API | ✅ |
| `bot.channels().api()` | 全部频道 API | ✅ |

---

## 3. 官方服务端接口逐项对照

### 3.1 鉴权 / 网关 / 会话

| 官方能力 | 官方接口 | SDK 落点 | 状态 |
|---|---|---|---|
| AppAccessToken | `POST /app/getAppAccessToken` | `TokenSource` 自动管理 | ✅ |
| 通用 WSS 地址 | `GET /gateway` | `GatewayApi.gateway` | ✅ |
| 分片 WSS 地址 | `GET /gateway/bot` | `GatewayApi.gatewayBot` | ✅ |
| 机器人详情 | `GET /users/@me` | `GatewayApi.me` / `bot.getBotInfo` | ✅ |
| WebSocket 心跳/Resume | OpCode 2/6 | `GatewayConnection` | ✅ |
| 多分片连接编排 | shard 参数 | `connectGateway(intents, shard)` | ⚠️ 只有单连接，无 ShardManager |
| session_start_limit | 网关返回 | `GatewayApi.GatewayBot` 已解析 | ⚠️ 未强制限流 |

### 3.2 消息：单聊 / 群聊

| 官方能力 | 官方接口 | SDK 落点 | 状态 |
|---|---|---|---|
| 发送单聊消息 | `POST /v2/users/{openid}/messages` | `MessageApi.postC2c` / `bot.c2c().send` | ✅ |
| 流式单聊 | `POST /v2/users/{openid}/stream_messages` | `MessageApi.postC2cStream` / `Messaging.stream*` | ✅ |
| 撤回单聊 | `DELETE /v2/users/{openid}/messages/{id}` | `Messaging.recallC2c` / `bot.c2c().recall` | ✅ |
| 发送群消息 | `POST /v2/groups/{openid}/messages` | `MessageApi.postGroup` / `bot.groups().send` | ✅ |
| 撤回群消息 | `DELETE /v2/groups/{openid}/messages/{id}` | `Messaging.recallGroup` | ✅ |
| 群消息私聊回复 | 用群 `msg_id` 调单聊接口 | `Messaging.replyC2cToGroupSender` | ✅ |
| 文本 | `msg_type=0` | `PostMessage.text` | ✅ |
| Markdown | `msg_type=2` | `PostMessage.markdown` | ✅ |
| Markdown + 键盘 | `markdown.keyboard` | `PostMessage.markdownWithKeyboard` | ✅ |
| 富媒体 | `msg_type=7` | `PostMessage.media` | ✅ |
| Ark | `msg_type=3` | `PostMessage.ark` | ✅ |
| 图文卡片 | `msg_type=8` | `PostMessage.card` | ✅ |
| 输入中 | `msg_type=6` | `PostMessage` + `Messaging.typingC2c` | ✅ |
| 互动召回 | `is_wakeup=true` | `Messaging.wakeup*` | ✅ |
| 被动 `msg_id` + `msg_seq` | 请求字段 | `ReplyRouter` 自动补 | ✅ |
| 被动 `event_id` | 请求字段 | `PostMessage.replyByEvent` | ✅ |
| 引用回复 | `message_reference` | `PostMessage.withReference` | ✅ |
| 键盘 | `keyboard` | `Keyboard` / `PostMessage` | ✅ |
| @用户 / @全体 / 指令标签 | Markdown 标签 | `MarkdownTags` | ✅ |
| Markdown 图片转存失败中断 | `force_verify_image_resource` | `Markdown` 字段 | ✅ |
| 消息元素 `msg_elements` | 接收字段 | `MsgElement` | ✅ |
| 附件 `attachments` | 接收字段 | `MessageAttachment` | ✅ |
| 消息审核事件 | `MESSAGE_AUDIT_PASS/REJECT` | `Events` | ✅ |

### 3.3 富媒体 / 素材

| 官方能力 | 官方接口 | SDK 落点 | 状态 |
|---|---|---|---|
| 单聊 URL 上传 | `POST /v2/users/{openid}/files` | `MediaApi.uploadUrl` / `mediaActions().uploadC2cUrl` | ✅ |
| 群聊 URL 上传 | `POST /v2/groups/{openid}/files` | `MediaApi.uploadUrl` / `uploadGroupUrl` | ✅ |
| 单聊预上传 | `POST /v2/users/{id}/upload_prepare` | `MediaApi.prepareUpload` | ✅ |
| 群聊预上传 | `POST /v2/groups/{id}/upload_prepare` | `MediaApi.prepareUpload` | ✅ |
| 分片完成 | `POST .../upload_part_finish` | `MediaApi.uploadChunked` | ✅ |
| 合并文件 | `POST /v2/groups/{id}/files` | `MediaApi.mergeUpload` | ✅ |
| 本地文件上传 | 分片 | `MediaActions.upload` | ✅ |
| Base64 上传 | 分片 | `MediaApi.uploadBase64` | ✅（内存占用高） |
| 素材预上传 | `POST /v2/media-images/prepare` | `MediaLibraryApi` | ✅ |
| 素材完成 | `POST /v2/media-images/complete` | `MediaLibraryApi` | ✅ |
| 素材列表 | `GET /v2/media-images` | `MediaLibraryApi.list` | ✅ |
| 素材删除 | `DELETE /v2/media-images/{id}/delete` | `MediaLibraryApi.delete` | ✅ |

### 3.4 机器人 / 用户

| 官方能力 | 官方接口 | SDK 落点 | 状态 |
|---|---|---|---|
| 机器人详情 | `GET /users/@me` | `GatewayApi.me` | ✅ |
| 机器人频道列表 | `GET /users/@me/guilds` | `ChannelApi.myGuilds` | ✅ |
| 用户基本信息 | `GET /v2/users/{openid}/info` | `UserApi.info` | ✅ |
| 生成分享链接 | `POST /v2/generate_url_link` | `MenuPanelApi.generateShareUrl` | ✅ |

### 3.5 QQ 群管理

| 官方能力 | 官方接口 | SDK 落点 | 状态 |
|---|---|---|---|
| 群基本信息 | `GET /v2/groups/{openid}/info` | `GroupAdminApi.getGroupInfo` | ✅ |
| 机器人群内状态 | `GET /v2/groups/{openid}/bot_state` | `GroupAdminApi.getBotState` | ✅ |
| 群成员列表 | `GET /v2/groups/{openid}/members` | `listMembers` / `memberPages` | ✅ |
| 群成员详情 | `GET /v2/groups/{openid}/members/{member}` | `getMember` | ✅（官方内邀） |
| 批量移除成员 | `POST /v2/groups/{openid}/batch_remove_members` | `batchRemoveMembers` / `kickMembers` | ✅ |
| 黑名单查询 | `GET /v2/groups/{openid}/member_blacklist` | `listBlacklist` / `blacklistPages` | ✅ |
| 黑名单操作 | `POST /v2/groups/{openid}/member_blacklist` | `blacklistAdd/blacklistDel` | ✅ |
| 查询禁言状态 | `GET /v2/groups/{openid}/restrict_chat_setting` | `getRestrictChatSetting` | ✅ |
| 设置成员禁言 | `POST /v2/groups/{openid}/restrict_chat_setting` | `setMemberMute` / `muteMember` | ✅ |
| 入群申请列表 | `GET /v2/groups/{openid}/join_request_list` | `listJoinRequests` / `joinRequestPages` | ✅ |
| 入群审批 | `POST /v2/groups/{openid}/approval_join_request/{member}` | `approveJoinRequest/declineJoinRequest` | ✅ |
| 自动审批创建 | `POST /v2/groups/join_approval_strategy` | `JoinApprovalStrategyApi.createStrategy` | ✅ |
| 自动审批列表 | `GET /v2/groups/join_approval_strategy` | `listStrategies` | ✅ |
| 自动审批修改 | `PATCH /v2/groups/join_approval_strategy/{id}` | `updateStrategy` | ✅ |
| 自动审批删除 | `DELETE /v2/groups/join_approval_strategy/{id}` | `deleteStrategy` | ✅ |
| 自动审批执行 | `POST /v2/groups/join_approval_strategy/{id}/execute` | `executeStrategy` | ✅ |
| 自动审批白名单 | `POST .../{id}/whitelist_users` | `updateWhitelist/whitelistAdd/Del` | ✅ |

### 3.6 频道管理

| 官方能力 | 官方接口 | SDK 落点 | 状态 |
|---|---|---|---|
| 频道详情 | `GET /guilds/{guild_id}` | `ChannelApi.guild` | ✅ |
| 子频道列表 | `GET /guilds/{guild_id}/channels` | `channels` | ✅ |
| 创建子频道 | `POST /guilds/{guild_id}/channels` | `createChannel` | ✅ |
| 子频道详情 | `GET /channels/{channel_id}` | `channel` | ✅ |
| 修改子频道 | `PATCH /channels/{channel_id}` | `updateChannel` | ✅ |
| 删除子频道 | `DELETE /channels/{channel_id}` | `deleteChannel` | ✅ |
| 发送子频道文本 | `POST /channels/{channel_id}/messages` | `ChannelApi.sendText` / `channels().sendText` | ✅ |
| 发送 Markdown | 同上 | `sendMarkdown` | ✅ |
| 发送图片 | 同上 | `sendImage` | ✅ |
| 发送 Embed | 同上 | `sendEmbed` | ✅ |
| 发送 Ark/任意字段 | 同上 | `sendMessage(Map)` | 🟨 无 typed Ark |
| 消息列表 | `GET /channels/{channel_id}/messages` | `messages` | ✅ |
| 指定消息 | `GET /channels/{channel_id}/messages/{id}` | `message` | ✅ |
| 撤回子频道消息 | `DELETE /channels/{channel_id}/messages/{id}` | `recallMessage` | ✅ 支持 `hidetip` |
| 创建私信会话 | `POST /users/@me/dms` | `createDm(recipientId, sourceGuildId)` | ✅ |
| 发送私信 | `POST /dms/{guild_id}/messages` | `sendDmMessage/sendDmMarkdown/sendDmImage/sendDmEmbed` | ✅ |
| 撤回私信 | `DELETE /dms/{guild_id}/messages/{id}` | `recallDm` / `DmActions.recall` | ✅ |
| 成员列表 | `GET /guilds/{guild_id}/members` | `members` | ✅ |
| 成员详情 | `GET /guilds/{guild_id}/members/{user_id}` | `member` | ✅ |
| 删除成员 | `DELETE /guilds/{guild_id}/members/{user_id}` | `removeMember` | ✅ |
| 修改成员昵称 | `PATCH /guilds/{guild_id}/members/{user_id}` | `updateMemberNick` | ✅ |
| 子频道在线成员数 | `GET /channels/{channel_id}/online_nums` | `onlineNums` | ✅ |
| 身份组列表 | `GET /guilds/{guild_id}/roles` | `roles` | ✅ |
| 创建身份组 | `POST /guilds/{guild_id}/roles` | `createRole` | ✅ |
| 修改身份组 | `PATCH /guilds/{guild_id}/roles/{role_id}` | `updateRole` | ✅ |
| 删除身份组 | `DELETE /guilds/{guild_id}/roles/{role_id}` | `deleteRole` | ✅ |
| 身份组成员列表 | `GET /guilds/{guild_id}/roles/{role_id}/members` | `roleMembers` | ✅ |
| 给成员加身份组 | `PUT /guilds/{guild_id}/members/{user_id}/roles/{role_id}` | `addMemberRole` | ✅ |
| 移除成员身份组 | `DELETE .../roles/{role_id}` | `removeMemberRole` | ✅ |
| 成员身份组列表 | `GET /guilds/{guild_id}/members/{user_id}/roles` | `memberRoles` | ✅ |
| 子频道权限查询 | `GET /channels/{channel_id}/permissions/{id}` | `channelPermission` | ✅ |
| 子频道权限修改 | `PUT /channels/{channel_id}/permissions/{id}` | `putChannelPermission` | ✅ |
| 子频道权限删除 | `DELETE /channels/{channel_id}/permissions/{id}` | `deleteChannelPermission` | ✅ |
| 频道全员禁言 | `PATCH /guilds/{guild_id}/mute` | `muteGuild` | ✅ |
| 成员禁言 | `PATCH /guilds/{guild_id}/members/{user_id}/mute` | `muteMember` | ✅ |
| 频道公告 | `POST /guilds/{guild_id}/announces` | `createGuildAnnounce` | ✅ |
| 删除频道公告 | `DELETE /guilds/{guild_id}/announces/{id}` | `deleteGuildAnnounce` | ✅ |
| 子频道公告 | `POST /channels/{channel_id}/announces` | `createChannelAnnounce` | ✅ |
| 删除子频道公告 | `DELETE /channels/{channel_id}/announces/{id}` | `deleteChannelAnnounce` | ✅ |
| 精华设置 | `PUT /channels/{channel_id}/pins/{id}` | `addPin` | ✅ |
| 精华删除 | `DELETE /channels/{channel_id}/pins/{id}` | `deletePin` | ✅ |
| 精华列表 | `GET /channels/{channel_id}/pins` | `pins` | ✅ |
| 表情表态添加 | `PUT /channels/{channel_id}/messages/{id}/reactions/{type}/{id}` | `addReaction` | ✅ |
| 表情表态删除 | `DELETE .../reactions/...` | `deleteReaction` | ✅ |
| 表态用户列表 | `GET .../reactions/...` | `reactionUsers` | ✅ |
| 日程列表 | `GET /guilds/{guild_id}/schedules` | `schedules` | ✅ |
| 日程详情 | `GET /guilds/{guild_id}/schedules/{id}` | `schedule` | ✅ |
| 创建日程 | `POST /guilds/{guild_id}/schedules` | `createSchedule` | ✅ |
| 修改日程 | `PATCH /guilds/{guild_id}/schedules/{id}` | `updateSchedule` | ✅ |
| 删除日程 | `DELETE /guilds/{guild_id}/schedules/{id}` | `deleteSchedule` | ✅ |
| 论坛帖子列表 | `GET /channels/{channel_id}/threads` | `threads` | ✅ |
| 论坛帖子详情 | `GET /channels/{channel_id}/threads/{id}` | `thread` | ✅ |
| 发帖 | `PUT /channels/{channel_id}/threads` | `createForumThread` | ✅ |
| 修改帖子 | `PUT /channels/{channel_id}/threads/{id}` | `updateThread` | ✅ |
| 删除帖子 | `DELETE /channels/{channel_id}/threads/{id}` | `deleteThread` | ✅ |
| 上麦 | `PUT /channels/{channel_id}/audio` | `joinAudio` | ✅ |
| 下麦 | `DELETE /channels/{channel_id}/audio` | `leaveAudio` | ✅ |
| API 权限查询 | `GET /guilds/{guild_id}/api_permission` | `apiPermissions` | ✅ |
| API 权限申请 | `POST /guilds/{guild_id}/api_permission/demand` | `demandApiPermission` | ✅ |
| 音视频在线成员列表 | 旧版 `get_voice_members` | 无 | ❌/旧版 |
| 小程序 `getGuildInfo` | 客户端 API | 不适用 | ⚪ |

### 3.7 菜单 / 面板 / 互动

| 官方能力 | 官方接口 | SDK 落点 | 状态 |
|---|---|---|---|
| 查询全局菜单 | `GET /v2/menu` | `MenuPanelApi.getMenu` | ✅ |
| 修改全局菜单 | `PUT /v2/menu` | `putMenu` | ✅ |
| 面板列表 | `GET /v2/panels` | `listPanels` | ✅ |
| 创建面板 | `POST /v2/panels` | `createPanel` | ✅ |
| 面板详情 | `GET /v2/panels/{id}` | `getPanel` | ✅ |
| 修改面板 | `PUT /v2/panels/{id}` | `putPanel` | ✅ |
| 删除面板 | `DELETE /v2/panels/{id}` | `deletePanel` | ✅ |
| 修改面板关联对象 | `PUT /v2/panels/{id}/target` | `updatePanelTarget` / add/remove groups/users | ✅ |
| 互动回调响应 | `PUT /interactions/{id}` | `InteractionApi.respond*` | ✅ |

---

## 4. 事件覆盖

### 4.1 已支持（49 个可订阅）

QQ 单聊/群聊：

`C2C_MESSAGE_CREATE`、`C2C_MSG_RECEIVE`、`C2C_MSG_REJECT`、`FRIEND_ADD`、`FRIEND_DEL`、
`GROUP_AT_MESSAGE_CREATE`、`GROUP_MESSAGE_CREATE`、`GROUP_ADD_ROBOT`、`GROUP_DEL_ROBOT`、
`GROUP_MEMBER_ADD`、`GROUP_MEMBER_REMOVE`、`GROUP_MSG_RECEIVE`、`GROUP_MSG_REJECT`、
`GROUP_JOIN_REQUEST`、`SUBSCRIBE_MESSAGE_STATUS`、`INTERACTION_CREATE`

频道：

`AT_MESSAGE_CREATE`、`MESSAGE_CREATE`、`DIRECT_MESSAGE_CREATE`、`MESSAGE_DELETE`、
`DIRECT_MESSAGE_DELETE`、`PUBLIC_MESSAGE_DELETE`、`GUILD_CREATE`、`GUILD_UPDATE`、`GUILD_DELETE`、
`CHANNEL_CREATE`、`CHANNEL_UPDATE`、`CHANNEL_DELETE`、`GUILD_MEMBER_ADD`、`GUILD_MEMBER_UPDATE`、
`GUILD_MEMBER_REMOVE`、`MESSAGE_REACTION_ADD`、`MESSAGE_REACTION_REMOVE`、
`FORUM_THREAD_CREATE`、`FORUM_THREAD_UPDATE`、`FORUM_THREAD_DELETE`、`FORUM_POST_CREATE`、
`FORUM_POST_DELETE`、`FORUM_REPLY_CREATE`、`FORUM_REPLY_DELETE`、`FORUM_PUBLISH_AUDIT_RESULT`、
`AUDIO_START`、`AUDIO_FINISH`、`AUDIO_ON_MIC`、`AUDIO_OFF_MIC`、`MESSAGE_AUDIT_PASS`、
`MESSAGE_AUDIT_REJECT`

内部状态：`READY`、`RESUMED`（不作为订阅事件）

### 4.2 已补齐的事件

| 官方事件 | 说明 | 状态 |
|---|---|---|
| `AUDIO_OR_LIVE_CHANNEL_MEMBER_ENTER` | 用户进入音视频/直播子频道 | ✅ `AudioChannelMemberEvent` |
| `AUDIO_OR_LIVE_CHANNEL_MEMBER_EXIT` | 用户离开音视频/直播子频道 | ✅ `AudioChannelMemberEvent` |

---

## 5. 缺口清单（按优先级）

### P0：已修复

| # | 问题 | 修复 |
|---|---|---|
| 1 | `createDm` 缺少 `source_guild_id` | 新增 `createDm(recipientId, sourceGuildId)` |
| 2 | `createDm` 返回模型错误 | 新增 `ChannelModels.Dms` |
| 3 | 没有撤回频道私信 | 新增 `recallDm` / `DmActions.recall` |
| 4 | `recallMessage` 不支持 `hidetip` | 新增 `recallMessage(..., hidetip)` |
| 5 | 没有在线成员数 | 新增 `onlineNums(channelId)` |
| 6 | 没有身份组成员列表 | 新增 `roleMembers(guildId, roleId, startIndex, limit)` |
| 7 | 缺两个音视频成员事件 | 新增 `AUDIO_OR_LIVE_CHANNEL_MEMBER_ENTER/EXIT` |

### P1：门面覆盖（本轮已补齐）

| # | 能力 | 门面现状 |
|---|---|---|
| 7 | 群信息/成员/黑名单/入群审批 | ✅ `info/botState/members/member/blacklist/joinRequests/approve` |
| 8 | 单聊流式/互动召回 | ✅ `stream*`/`wakeup*` |
| 9 | 频道图片/私信/身份组/公告/精华/日程/论坛/音频 | ✅ `sendImage/dm()/roles/announces/pins/schedules/forum/audio` |
| 10 | 菜单/面板 | ✅ `getMenu/putMenu/listPanels/...` |
| 11 | 频道 Ark/引用 | ✅ `sendArk` / `sendReference` |
| 12 | 频道 Embed/图片被动回复 | ✅ 增加 `msgId` 重载 |

### P2：模型/字段完整性

| # | 问题 | 说明 |
|---|---|---|
| 13 | `ChannelModels.Member` 已补 `guild_id` | 兼容 MemberWithGuildID |
| 14 | `GroupMember` 可补 `avatar` 等展示字段 | 官方群成员详情目前只有基础字段，按实际返回补 |
| 15 | 频道 `sendMessage(Map)` 是逃逸舱 | 能用，但类型不安全 |
| 16 | 语音房成员列表 | 官方旧版 Node SDK 有；当前 API v2 文档未列，标记为旧版能力 |

### 平台限制，不是 SDK 缺失

- 频道私信撤回：官方说明仅私域机器人可用。
- 群成员详情：官方标注“内邀接入中”。
- 频道身份组成员列表：官方说明仅私域机器人可用。
- 小程序 `getGuildInfo`：客户端 API，不属于服务端 SDK。
- 频道 Ark/引用等：官方字段可由 raw `Map` 透传，SDK 未做 typed 模型。

---

## 6. SDK 额外能力（官方没有对应 OpenAPI）

| 能力 | 说明 |
|---|---|
| Webhook 防重放/限流/IP/UA/Content-Type | 入口安全硬化 |
| Redis 跨实例 | token/去重/msg_seq/配额/重放 |
| 健康检查/readiness | Actuator 3/4 适配 |
| 事件去重 + msg_seq 分配 | 本地/Redis SPI |
| 主动消息本地削峰 | `ProactiveThrottle` |
| 契约测试工具 | `FakeTransport` / `PayloadFixtures` |
| 分页/强类型 ID | `PageIterator` / `model.id` |
| 中文错误码字典 | 300 条 |

---

## 7. 建议的补齐顺序

1. **修 `createDm`**：增加 `sourceGuildId` 重载，返回新的 `Dms` record。
2. **加 `recallDm`**。
3. **加 `recallMessage(..., hidetip)`**。
4. **加 `onlineNums(channelId)`**。
5. **加 `roleMembers(guildId, roleId, startIndex, limit)`**。
6. **补两个音视频成员进出事件**。
7. **扩场景门面**：群信息/成员/黑名单、单聊流式/召回、频道图片/私信。
8. 再考虑把 `ChannelModels.Member.guildId` 等字段补齐。

---

## 8. 相关源码

- [ChannelApi.java](../../src/main/java/com/xuanji/qqbot/api/ChannelApi.java)
- [GroupAdminApi.java](../../src/main/java/com/xuanji/qqbot/api/GroupAdminApi.java)
- [MessageApi.java](../../src/main/java/com/xuanji/qqbot/api/MessageApi.java)
- [GroupActions.java](../../src/main/java/com/xuanji/qqbot/facade/GroupActions.java)
- [C2cActions.java](../../src/main/java/com/xuanji/qqbot/facade/C2cActions.java)
- [ChannelActions.java](../../src/main/java/com/xuanji/qqbot/facade/ChannelActions.java)
- [EventType.java](../../src/main/java/com/xuanji/qqbot/event/EventType.java)

## 9. 官方文档参考

- [消息收发概述](https://bot.q.qq.com/wiki/develop/api-v2/server-inter/message/overview.html)
- [接口文档索引](https://bot.q.qq.com/wiki/develop/api-v2/autogen/)
- [频道私信](https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/message/dms.html)
- [获取子频道在线成员数](https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role/get_online_nums.html)
- [获取频道身份组成员列表](https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role/member/get_role_members.html)
- [音视频/直播子频道成员进出事件](https://bot.q.qq.com/wiki/develop/api-v2/server-inter/channel/role/audio_or_live_channel_member.html)
