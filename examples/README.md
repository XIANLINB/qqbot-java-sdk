# 示例目录

这些示例都是**独立单文件**，复制到你的工程即可运行。依赖：

```xml
<dependency>
    <groupId>io.github.xianlinb</groupId>
    <artifactId>qqbot-java-sdk</artifactId>
    <version>1.1.2</version>
</dependency>
```

| 文件 | 说明 |
|---|---|
| [EchoBot.java](EchoBot.java) | 纯 Java 极简回声：单聊 + 群 @ |
| [GroupAdminBot.java](GroupAdminBot.java) | 群管理：禁言 @ 的人、撤回群消息、查群信息 |
| [SpringEchoPlugin.java](SpringEchoPlugin.java) | Spring Boot 注解版回声插件 |

运行前设置：

```powershell
$env:QQBOT_APP_ID="你的AppID"
$env:QQBOT_APP_SECRET="你的AppSecret"
```

> 群管理示例需要机器人是群管理员；`muteMentioned` 依赖 `GROUP_MESSAGE_CREATE`（接收所有群消息）权限。
