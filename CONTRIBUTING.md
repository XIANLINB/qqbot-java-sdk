# 贡献指南

感谢你愿意为 qqbot-java-sdk 做贡献。

## 先做什么

- 使用问题：优先发 [Discussions](https://github.com/XIANLINB/qqbot-java-sdk/discussions)
- Bug：用 Issue 模板，附 SDK 版本、JDK/Spring Boot 版本、最小复现
- 安全漏洞：不要公开 Issue，见 [SECURITY.md](SECURITY.md)
- 新功能：先开 Discussions 或 Issue 对齐场景，再写代码

## 开发环境

```bash
git clone https://github.com/XIANLINB/qqbot-java-sdk.git
cd qqbot-java-sdk
./mvnw -B -Dgpg.skip=true test
```

JDK 17+，Maven 3.8+。

## 交流

- QQ 群：1019955788
- 邮箱：3078267160@qq.com
- 安全问题请走 [SECURITY.md](SECURITY.md)，不要公开 Issue。

## 分支与提交

- 从 `master` 切分支：`feat/xxx`、`fix/xxx`、`docs/xxx`
- 一个 PR 只做一件事
- Commit 建议 Conventional Commits：`feat:`、`fix:`、`docs:`、`test:`、`chore:`

## PR 检查

- [ ] 新增/修改行为有测试
- [ ] `./mvnw -B -Dgpg.skip=true test` 全绿
- [ ] 涉及 Spring 时跑 Boot 4 矩阵
- [ ] 行为变化更新 CHANGELOG
- [ ] 公共 API 变化更新 README/Javadoc

## 代码风格

- Java 17，4 空格缩进
- 公共方法写 Javadoc（中文即可）
- 不引入新依赖，除非 Issue 中讨论通过
- 不提交 `target/`、IDE 配置、真实 AppSecret

## 行为准则

参与即表示同意 [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md)。
