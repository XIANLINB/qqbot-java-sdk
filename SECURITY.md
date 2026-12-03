# 安全策略

## 报告漏洞

请**不要**在公开 Issue 中披露安全问题。

发送邮件到：`3078267160@qq.com`，或优先使用 GitHub 的
[私密漏洞报告](https://github.com/XIANLINB/qqbot-java-sdk/security/advisories/new)。

请包含：

- 受影响版本
- 复现步骤
- 影响范围（签名绕过/重放/密钥泄漏/拒绝服务等）
- 你希望如何署名

## 响应

- 24 小时内确认
- 7 天内给出修复计划
- 修复后发布补丁版本，并在 Release Notes 中说明

## 范围

- Webhook 验签/重放
- access_token / AppSecret 处理
- 日志中的敏感信息
- 反序列化/请求走私/SSRF

不支持的范围：平台自身漏洞、用户自己的业务代码、未配置 HTTPS 的部署。
