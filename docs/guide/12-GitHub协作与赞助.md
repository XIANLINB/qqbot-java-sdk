# 12. GitHub 协作、贡献与赞助指南

> 面向个人维护者：从「只有我一个人提交」过渡到「有人提 Issue、有人提 PR、有人愿意赞助」。
> 不需要一次做完，按本文的顺序每周做一点即可。

---

## 12.1 先判断你现在处于哪一步

| 阶段 | 特征 | 重点 |
|---|---|---|
| A. 个人仓库 | 只有自己在 push | 把 README、License、CI 做对 |
| B. 有人用 | 开始有人提 Issue | Issue 模板、 Discussions、响应节奏 |
| C. 有人贡献 | 开始有人提 PR | 分支保护、PR 模板、CODEOWNERS、review 规则 |
| D. 多人维护 | 有 2~3 个长期维护者 | 维护者梯队、发布权限、安全策略 |
| E. 有赞助 | 有人愿意付费/赞助 | Sponsors、透明账目、赞助权益 |

不要跳过 A 直接做 D；先把“别人能看懂、能跑起来、能提问”做好。

---

## 12.2 仓库基础设置（一次性）

### 1. 仓库信息

在 GitHub 仓库首页右上角 **About** 填写：

- Description：`Java SDK for QQ 官方机器人（群/单聊/频道）`
- Website：文档地址或 README
- Topics：`qqbot`、`qq-bot`、`java`、`spring-boot`、`sdk`、`websocket`、`webhook`

### 2. 必须有的文件

```
README.md                 项目介绍、快速开始、能力矩阵
LICENSE                   MIT（你当前是 MIT）
CONTRIBUTING.md           如何提 Issue / PR / 开发环境
CODE_OF_CONDUCT.md        行为准则
SECURITY.md               如何私下报告安全问题
CHANGELOG.md              版本变更
.github/ISSUE_TEMPLATE/   Issue 模板
.github/pull_request_template.md
.github/CODEOWNERS
```

### 3. 分支保护

GitHub → Settings → Branches → Add branch protection rule：

- Branch name pattern：`master`（或 `main`）
- 勾选：
  - Require a pull request before merging
  - Require approvals：1（只有你一个人时可以先不勾，等第二个维护者）
  - Require status checks to pass：选 CI 的 `build` / `verify`
  - Require branches to be up to date
  - Do not allow bypassing the above settings（自己也不要随手直推）

个人项目早期可以允许自己直推，但**一旦有外部 PR，就必须走 PR**，否则贡献者会觉得规则只约束他们。

### 5. 个人仓库阶段推荐勾选

| 选项 | 建议 | 原因 |
|---|---|---|
| Require a pull request before merging | ✅ 勾 | 从第一天养成 PR 习惯 |
| Require approvals | 暂时 0，招到第二位维护者后改 1 | 只有你一个人时 1 个 approval 只能靠 admin bypass |
| Dismiss stale approvals | ✅ 勾 | 新提交后旧 approval 失效 |
| Require review from Code Owners | 暂不勾 | 只有你一个 owner 时无意义 |
| Require status checks | ✅ 勾 | 选 `Build (JDK 17/21/25)` + `Compat (Spring Boot 3.5.0/4.0.10)` |
| Require branches up to date | ✅ 勾 | 防止过时分支合并 |
| Require conversation resolution | ✅ 勾 | 社区 PR 的讨论要收口 |
| Require signed commits | 不勾 | 对贡献者摩擦太大 |
| Require linear history | ✅ 勾 | 配合 Squash merge，历史干净 |
| Require deployments | 不勾 | 还没有部署环境 |
| Lock branch | 不勾 | 会阻止正常合并 |
| Do not allow bypassing | 暂时不勾 | 保留 admin 应急；有第二位维护者后再勾 |
| Allow force pushes | 不勾 | 保护历史 |
| Allow deletions | 不勾 | 保护分支 |

> 状态检查第一次可能显示 “No checks added”：先 push 一次 `master`，等 CI 跑完，再回来编辑规则，就能从列表里勾选。
> 如果没有 `master` 的 CI 记录，先手动跑一次 `workflow_dispatch`，或随便开一个 PR 触发。

### 4. Issue 模板

`.github/ISSUE_TEMPLATE/bug_report.yml` 示例：

```yaml
name: Bug 报告
description: 报告一个可复现的问题
labels: [bug]
body:
  - type: markdown
    attributes:
      value: 请先搜索已有 Issue，并尽量提供最小复现。
  - type: input
    id: version
    attributes:
      label: SDK 版本
      placeholder: 1.1.2
    validations:
      required: true
  - type: input
    id: java
    attributes:
      label: JDK / Spring Boot
      placeholder: JDK 17 / Boot 3.5.0
  - type: textarea
    id: expected
    attributes:
      label: 期望行为
  - type: textarea
    id: actual
    attributes:
      label: 实际行为 / 日志
  - type: textarea
    id: reproduce
    attributes:
      label: 最小复现
```

`.github/ISSUE_TEMPLATE/feature_request.yml` 用 `labels: [enhancement]`，问清楚“使用场景”和“为什么现有 API 不够”。

### 5. PR 模板

`.github/pull_request_template.md`：

```markdown
## 变更内容

## 关联 Issue
Closes #

## 验证
- [ ] `./mvnw -B -Dgpg.skip=true test`
- [ ] Boot 4 矩阵（如涉及 Spring）
- [ ] 新增/更新测试
- [ ] 文档/CHANGELOG（如涉及行为变化）
```

### 6. CODEOWNERS

`.github/CODEOWNERS`：

```
* @XIANLINB
```

以后有第二个维护者，可以按目录拆：

```
/src/main/java/com/xuanji/qqbot/ws/      @ws-maintainer
/src/main/java/com/xuanji/qqbot/spring/  @spring-maintainer
/docs/                                   @docs-maintainer
```

---

## 12.3 日常协作流程

### 有人提 Issue

1. 打标签：`bug` / `enhancement` / `question` / `good first issue` / `help wanted`
2. 能复现就回一句“我确认了，计划在 x.y.z 修”
3. 不能复现就请他给最小复现；不要在没有信息时猜着改
4. 修完在 Issue 里写“fixed in #PR”，关闭时引用 commit

### 有人提 PR

1. 先看 CI 是否绿
2. 看是否只改了一件事（一个 PR 只做一件事）
3. 看测试和文档
4. 用 **Squash and merge**，合并信息写清楚
5. 合并后感谢贡献者，并在 CHANGELOG 里写 `Thanks @xxx`

### 分支命名

```
feat/scene-facade
fix/webhook-replay
docs/github-guide
chore/release-1.2.0
```

### Commit 信息

建议 Conventional Commits：

```
feat: 增加群场景禁言快捷方法
fix: 修复 Webhook 重放缓存未清理
docs: 补充 GitHub 协作指南
test: 增加 QuickStart 用例
chore: 归档 1.1.1
```

---

## 12.4 Discussions：比 Issue 更适合“讨论”

开启 GitHub Discussions（Settings → Features → Discussions），建分类：

| 分类 | 用途 |
|---|---|
| Announcements | 版本发布、路线图 |
| Q&A | 使用问题（可被搜索） |
| Ideas | 新功能讨论，成熟后再转 Issue |
| Show and tell | 大家用 SDK 做的机器人 |
| General | 闲聊 |

规则：

- **Bug 走 Issue，想法走 Discussions，安全问题走私密邮箱**。
- 你不需要每个都回；每周固定 30 分钟集中回一次即可。

---

## 12.5 多维护者：怎么加人、怎么放权

### 第一步：Collaborator

Settings → Collaborators → Add people：

- `Triage`：只能管 Issue/PR，不能改代码
- `Write`：可以 push 分支、合并 PR
- `Maintain`：可以改仓库设置（慎给）
- `Admin`：最高权限（只给自己）

### 第二步：维护者梯队

| 角色 | 权限 | 期望 |
|---|---|---|
| Contributor | 无 | 提过 1 个被合并的 PR |
| Triager | Triage | 能分类 Issue、复现问题 |
| Maintainer | Write | 能 review、合并、发版 |
| Owner | Admin | 最终决定权 |

### 第三步：发布权限

- 只有 Owner 持有 Central/GPG Secrets；
- Maintainer 可以准备 release notes、跑 CI，但不能直接发布；
- 用 GitHub Environments 给 `release` 加 required reviewers。

---

## 12.6 发布流程（你现在的仓库）

当前已有：

- `.github/workflows/ci.yml`：JDK 矩阵 + Boot 3/4 + JaCoCo/Enforcer/SBOM
- `.github/workflows/release.yml`：tag 触发 `-Prelease clean deploy`

推荐流程：

```bash
# 1. 本地全绿
./mvnw -B -Dgpg.skip=true test

# 2. 更新版本与 CHANGELOG
# pom.xml / README / CHANGELOG

# 3. 提交
git add -A
git commit -m "chore: release 1.2.0"

# 4. 打 tag
git tag -a v1.2.0 -m "qqbot-java-sdk 1.2.0"

# 5. 推送
git push origin master
git push origin v1.2.0
```

tag 推送后：

1. GitHub Actions 跑 `release.yml`
2. 需要配置好 `GPG_PRIVATE_KEY` / `MAVEN_GPG_PASSPHRASE` / `CENTRAL_USERNAME` / `CENTRAL_PASSWORD`
3. 成功后到 Central 检查 metadata
4. 在 GitHub Releases 写更新说明

> 如果只想先让代码上 GitHub、不发布 Central：先只推 `master`，不要推 tag。

---

## 12.7 赞助：怎么开始、怎么透明

### 先确认资格

- **GitHub Sponsors**：需要所在地区支持；在 GitHub → Settings → Sponsors 查看是否可开通。
- **Open Collective**：适合有多个维护者、需要公开账目的项目。
- **爱发电 / 面包多 / 微信赞赏码**：国内用户更方便。
- **企业赞助**：可以直接在 README 放“赞助商”栏，或走 Open Collective。

### 建议的组合

| 方式 | 适合 | 备注 |
|---|---|---|
| GitHub Sponsors | 海外用户、企业 | 平台抽成、需要 Stripe |
| 爱发电 | 国内个人 | 上手快 |
| Open Collective | 多人维护、透明账目 | 适合长期 |
| 企业赞助 | 公司 | 可签合同/发票 |

### README 赞助区示例

```markdown
## 赞助

如果这个 SDK 帮到了你，可以请我喝杯咖啡：

- GitHub Sponsors: https://github.com/sponsors/XIANLINB
- 爱发电: https://afdian.net/a/xxx

赞助会用于：CI 运行、域名/文档、维护时间。
赞助不改变技术决策，不承诺优先级。
```

### 透明原则

1. 赞助是**自愿**，不是付费支持；
2. 不承诺“赞助就优先修你的 Bug”；
3. 公开资金用途（CI、服务器、文档、维护时间）；
4. 企业赞助可以谈支持范围，但要写清楚边界；
5. 不接受附加排他/闭源条件的赞助。

---

## 12.8 安全与行为

### SECURITY.md

```markdown
# 安全策略

请勿在公开 Issue 中披露安全问题。
发送邮件到：3078267160@qq.com
24 小时内确认，7 天内给出修复计划。
```

### CODE_OF_CONDUCT.md

直接用 Contributor Covenant 2.1 中文版即可；至少写清楚：

- 禁止人身攻击、歧视、骚扰；
- 技术争议对事不对人；
- 违规处理：警告 → 临时禁言 → 永久移出。

---

## 12.9 每周 30 分钟维护清单

- [ ] 新 Issue 打标签、回一句
- [ ] 新 PR 看 CI、留 review
- [ ] 合并的 PR 写 CHANGELOG
- [ ] 关掉已修复/无法复现的 Issue
- [ ] 看一眼 Dependabot / 安全告警
- [ ] 每周发一条 Discussions/Release 进展（可选）

---

## 12.10 第一个月路线图

| 周 | 做什么 |
|---|---|
| 第 1 周 | 补 LICENSE、README、CI、Issue/PR 模板 |
| 第 2 周 | 开 Discussions，写 CONTRIBUTING/SECURITY |
| 第 3 周 | 设置分支保护，给 3 个 Issue 打 `good first issue` |
| 第 4 周 | 发一个 Release，写清楚 breaking changes；开通赞助入口 |

---

## 12.11 一句话原则

**把“别人能自己跑起来、能自己提问、能自己提 PR”做好，比多写一个功能更重要。**

你一个人维护时，最重要的不是代码量，而是：

- 文档能让人 10 分钟跑通；
- Issue 有模板、有标签、有回应；
- PR 有规则、有 CI、有感谢；
- 发布有 CHANGELOG、有 tag、有回滚路径。
