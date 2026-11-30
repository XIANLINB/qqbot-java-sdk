package com.xuanji.qqbot.exception;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 官方错误码字典：码 → 分类 / 含义 / 中文排查建议 / 是否可重试。
 * <p>
 * 数据来源（2026-11 版官方文档）：
 * <ul>
 *   <li>API 调用指南 · 公共错误码（全量，含频道遗留段）</li>
 *   <li>发送群聊消息 / 发送单聊消息 / 撤回群聊消息</li>
 *   <li>群成员、群成员详情、批量移除、群黑名单、机器人群内状态</li>
 *   <li>素材管理、互动事件响应、获取访问凭证</li>
 * </ul>
 * 用法：{@code ErrorCodes.of(code)} 拿结构体，{@code ErrorCodes.hint(code)} 拿排查建议。
 * 未收录的码不会抛错，会按号段推断所属模块（{@link #domain(int)}）后兜底处理。
 * <p>
 * 约定：官方明确要求「不要用 message 判定成败」，本类里的含义仅用于展示与排错。
 */
public final class ErrorCodes {

    // ==================== 需要代码分支的常量 ====================

    // ---- 消息撤回 ----
    /** 已超出消息撤回时限（2 分钟） */
    public static final int RECALL_TIMEOUT = 40064004;
    /** 操作失败，消息已被其他成员撤回 */
    public static final int RECALLED_BY_OTHER = 40064009;
    /** 操作失败，消息已被本机器人撤回，无法重复操作 */
    public static final int RECALLED_BY_SELF = 40064010;

    // ---- 被动回复 ----
    /** 被动回复时间或次数超限（群 60 分钟 / 5 次，群主或管理员 50 次） */
    public static final int PASSIVE_LIMIT_EXCEEDED = 40034128;
    /** 请求参数 msg_id 无效或越权 */
    public static final int MSG_ID_INVALID = 40034024;
    /** 请求参数 event_id 无效 */
    public static final int EVENT_ID_INVALID = 40034025;
    /** 该事件不支持回复消息 */
    public static final int EVENT_NOT_REPLYABLE = 40034027;
    /** 被动回复的 msg_id 已过期 */
    public static final int MSG_ID_EXPIRED = 40034005;

    // ---- 主动消息 ----
    /** 主动消息发送超过频控限制 */
    public static final int PROACTIVE_RATE_LIMIT = 40034100;
    /** 消息被去重（同 msg_id+msg_seq 重复发送） */
    public static final int MESSAGE_DEDUP = 40054005;
    /** 用户与机器人无好友关系，无法查询/发送消息 */
    public static final int NO_FRIEND_RELATION = 40184001;

    // ---- 权限 ----
    /** 应用无接口访问权限（该接口仅白名单机器人可用） */
    public static final int APP_PRIVILEGE_DENIED = 11253;
    /** 机器人不是群成员 */
    public static final int BOT_NOT_IN_GROUP = 40054003;
    /** @全体成员次数超限（每群每天 1 次） */
    public static final int AT_EVERYONE_LIMIT = 304019;

    // ---- 素材管理 ----
    /** 图片数量超过上限（100 张） */
    public static final int MEDIA_QUOTA_EXCEEDED = 40035007;
    /** 图片不存在或已被删除 */
    public static final int MEDIA_NOT_FOUND = 40035008;
    /** 图片已过期或已被删除，引用链接不再可用 */
    public static final int MEDIA_EXPIRED = 40035009;
    /** 引用链接无效，或不属于当前机器人 */
    public static final int MEDIA_REF_INVALID = 40035010;
    /** 上传任务不存在、已过期（4 小时）或不属于当前机器人 */
    public static final int MEDIA_UPLOAD_TICKET_INVALID = 40035003;

    /**
     * 是否为「消息已处于撤回状态」类错误——这类失败可视为撤回成功（幂等）。
     *
     * @param errCode 官方错误码
     * @return true 表示已被自己或其他成员撤回
     */
    public static boolean isAlreadyRecalled(int errCode) {
        return errCode == RECALLED_BY_OTHER || errCode == RECALLED_BY_SELF;
    }

    // ==================== 分类 ====================

    /** 错误码分类，决定映射成哪种异常。 */
    public enum Category {
        /** 鉴权/凭据（token、appid、secret） */
        AUTH,
        /** 权限/白名单/身份/开关 */
        PERMISSION,
        /** 频控 */
        RATE_LIMIT,
        /** 消息内容与被动回复状态 */
        MESSAGE,
        /** 撤回 */
        RECALL,
        /** 富媒体与素材管理 */
        MEDIA,
        /** 互动回调 */
        INTERACTION,
        /** 频道遗留段（SDK 不提供频道 API，仅用于解释错误） */
        CHANNEL,
        /** 服务端内部错误 */
        SERVER,
        /** 其它/未知 */
        COMMON
    }

    /**
     * 单条错误码信息。
     *
     * @param code      错误码
     * @param category  分类
     * @param meaning   含义（官方描述，仅用于展示）
     * @param hint      中文排查建议，可为 null
     * @param retryable 官方标注为「系统错误/可重试」
     */
    public record Info(int code, Category category, String meaning, String hint, boolean retryable) {
    }

    // ==================== 数据表 ====================
    // 格式：code|CATEGORY|含义|排查建议(- 表示无)|R 表示可重试

    private static final String RAW = """
            10001|AUTH|账号异常|检查 AppID 对应的账号状态
            10003|AUTH|子频道异常|-
            10004|AUTH|频道异常；在 /app/getAppAccessToken 场景表示机器人不存在|确认 AppID 是否正确
            11241|AUTH|参数中缺少 token|检查 Authorization 请求头
            11242|AUTH|校验 token 失败（系统错误）|最多重试一次|R
            11243|AUTH|校验 token 未通过|开发者填的 token 错误，请检查
            11251|AUTH|参数中的 appid 错误|AppID 无法识别，检查 AppID 与 token 是否匹配
            11252|AUTH|检查应用权限失败（系统错误）|最多重试一次|R
            11254|PERMISSION|应用接口被封禁|已获权限但被封禁，需联系平台
            11261|AUTH|参数中缺少 appid|检查请求头 AppID
            11262|AUTH|当前接口不支持使用机器人 Bot Token 调用|改用 access_token 鉴权
            11263|AUTH|检查频道权限失败（系统错误）|最多重试一次|R
            11265|PERMISSION|机器人已经被封禁|联系平台处理
            11273|AUTH|检查用户权限失败|当前接口不支持 Bearer Token，改用 access_token
            11274|AUTH|检查用户权限未通过|用户 OAuth 授权时未给该接口权限，引导重新授权
            11275|AUTH|参数中缺少 appid|同 11251
            11301|AUTH|HTTP Header 无效|-
            11302|AUTH|HTTP Header 无效|-
            11303|AUTH|获取昵称失败|-
            11304|AUTH|获取头像失败|-
            11305|AUTH|获取频道 ID 失败|-
            11306|AUTH|获取频道信息失败|-
            100001|AUTH|获取 access_token 过于频繁（Too many requests）|降低调用频率后重试|R
            100007|AUTH|appid invalid|AppID 无效，或机器人状态异常（被封禁/已删除）
            100016|AUTH|invalid appid or secret|检查 appId 与 clientSecret 是否与开放平台一致
            11253|PERMISSION|应用无接口访问权限|该接口仅白名单机器人可用，请联系平台运营申请权限
            11264|PERMISSION|小站权限未通过|管理员添加机器人时未授予该接口权限，引导重新授权
            40011030|PERMISSION|机器人不是群管理员|群管理类接口（入群申请、成员管理等）要求机器人为群主或管理员
            40012010|PERMISSION|应用无接口访问权限|该接口需要先在开放平台申请权限（如群成员列表），申请通过后重试
            11281|PERMISSION|检查是否是管理员失败（系统错误）|最多重试一次|R
            11282|PERMISSION|检查是否是管理员未通过|添加机器人时未授予管理员权限，引导用户授权
            20028|RATE_LIMIT|子频道消息触发限频|降低发送频率|R
            304019|PERMISSION|@全体成员次数超限|需机器人为群管理员，且每个群每天仅可发送 1 次（自然日）
            304004|PERMISSION|无权限使用该 ARK 模板|先申请 ARK 模板权限
            304036|PERMISSION|没有 markdown 模板权限|单聊/群聊已全量开放无需申请；频道场景需内邀开通
            304037|PERMISSION|没有发消息按钮组件的权限|申请按钮组件权限
            304064|PERMISSION|订阅消息未授权|引导用户授权订阅消息
            40034100|RATE_LIMIT|主动消息发送超过频控限制|群 60/30 qpm（按认证）、单关系 20 qpm 且每天 1000 条；可用 proactiveThrottle 削峰|R
            40034105|PERMISSION|主动消息发送失败，无权限|检查机器人权限设置，以及用户是否关闭了「允许主动发送」
            40034101|PERMISSION|机器人非群成员|请先将机器人加入群聊
            40054002|PERMISSION|机器人被禁言|等待解禁后再发送
            40054003|PERMISSION|机器人不是群成员|请先将机器人加入群聊
            40062003|PERMISSION|无操作权限|确认机器人是否为群管理员；普通成员只能撤回自己发的消息
            40103011|PERMISSION|机器人已关闭操作权限|到开发者 WEB 管理端给机器人打开「移除群成员」开关
            40103012|PERMISSION|群主已关闭操作权限|群主需给机器人打开「移除群成员」权限开关
            40034127|PERMISSION|无 markdown 模板权限|同上 304036
            304061|MESSAGE|消息内容无效|检查消息格式是否符合要求
            304062|MESSAGE|订阅按钮数量达到上限|减少按钮数量
            304080|MESSAGE|文件信息无效|检查 file_info 是否来自上传接口
            304103|MESSAGE|消息ID已过期，不能回复|收到事件后尽快回复
            22006|MESSAGE|消息类型与内容不匹配|检查 msg_type 与内容字段是否对应（0 content / 2 markdown / 7 media / 8 card）
            50059|MESSAGE|输入类型错误|检查 input_type
            340067|MESSAGE|获取机器人信息失败|检查机器人状态
            40034004|MESSAGE|富媒体信息转存失败|重试|R
            40034005|MESSAGE|回复消息 msg_id 已过期|收到事件后尽快回复（群 60 分钟、单聊 60 分钟）
            40034006|MESSAGE|消息内容违规|修改内容后重试
            40034008|MESSAGE|markdown 参数有空值|确保所有 Markdown 参数都有值
            40034009|MESSAGE|markdown 参数有换行符|移除参数中的换行符
            40034010|MESSAGE|模板参数中不能含有 markdown 语法|使用纯文本参数
            40034011|MESSAGE|无效的 markdown 内容|检查 Markdown 语法
            40034024|MESSAGE|请求参数 msg_id 无效或越权|确认 msg_id 来自本机器人对应事件（openid 按 appid 隔离）
            40034025|MESSAGE|请求参数 event_id 无效|使用事件信封最外层 id
            40034026|MESSAGE|请求参数 event_id 已过期|收到事件后尽快回复
            40034027|MESSAGE|该事件不支持回复消息|支持 event_id 的事件：INTERACTION_CREATE / GROUP_ADD_ROBOT / GROUP_MSG_RECEIVE / C2C_MSG_RECEIVE / FRIEND_ADD
            40034029|MESSAGE|内联键盘行/列超限|键盘最多 5 行 × 5 列
            40034106|MESSAGE|消息不支持该指令类型|检查指令类型
            40034108|MESSAGE|指令参数长度超限|指令文本最长 100 字符
            40034109|MESSAGE|指令参数解析失败|检查参数格式
            40034122|MESSAGE|召回消息已达区间上限|无法继续召回
            40034123|MESSAGE|不支持召回消息|该消息不支持召回
            40034124|MESSAGE|markdown 消息参数错误|检查参数格式
            40034128|MESSAGE|被动回复时间或次数超限|群 60 分钟/5 次（开发者为群主或管理员 50 次）、单聊 60 分钟/4 次
            40054004|MESSAGE|无好友关系|先添加好友后再发送私信
            40054005|MESSAGE|消息被去重|递增 msg_seq（同 msg_id+msg_seq 重复发送会失败）
            40054006|MESSAGE|验证好友关系失败|重试|R
            40054007|MESSAGE|消息长度超限|缩短消息内容
            40054013|MESSAGE|用户拒收消息|用户已拒收，无法发送
            40054016|MESSAGE|机器人已下线|检查机器人状态
            40054018|MESSAGE|消息过长或异常|缩短消息内容
            40184001|MESSAGE|无好友关系|获取用户信息/发私信要求用户与机器人为好友
            40011028|MESSAGE|请求的资源不存在（用户/群已注销）|群已解散
            40011002|MESSAGE|不支持的调用|该接口在当前 API 版本或机器人类型下不可用（如部分频道日程接口）
            40093007|MESSAGE|富媒体文件下载失败|平台取不到文件内容：确认 url 公网可达；files 接口不支持 base64 字段，本地文件请走分片上传
            40103002|MESSAGE|请求错误|检查请求参数
            50006|MESSAGE|消息为空|-
            50035|MESSAGE|form-data 内容异常|-
            50037|MESSAGE|带 markdown 的消息只支持 markdown 或 keyboard 组合|-
            50038|MESSAGE|非同频道同子频道|-
            50039|MESSAGE|获取消息失败|-
            50040|MESSAGE|消息模板类型错误|-
            50041|MESSAGE|markdown 有空值|-
            50042|MESSAGE|markdown 列表达最大值|-
            50043|MESSAGE|guild_id 转换失败|-
            50045|MESSAGE|不能回复机器人自己产生的消息|-
            50046|MESSAGE|非 at 机器人消息|-
            50047|MESSAGE|非机器人产生的消息或 at 机器人消息|-
            50048|MESSAGE|message id 不能为空|-
            50049|MESSAGE|只能修改含 keyboard 元素的消息|-
            50050|MESSAGE|修改消息时 keyboard 元素不能为空|-
            50051|MESSAGE|只能修改机器人自己发送的消息|-
            50053|MESSAGE|修改消息错误|-
            50054|MESSAGE|markdown 模板参数错误|-
            50055|MESSAGE|无效的 markdown content|-
            50056|MESSAGE|不允许发送 markdown content|-
            50057|MESSAGE|markdown 参数只支持原生语法或模板二选一|-
            50055001|MESSAGE|消息发送异常|稍后重试|R
            50055002|MESSAGE|消息发送异常|稍后重试|R
            50055006|MESSAGE|ARK 消息发送异常|稍后重试|R
            40064004|RECALL|已超出消息撤回时限|发送超过 2 分钟的消息不可撤回
            40064009|RECALL|消息已被其他成员撤回|视为已撤回，可幂等忽略
            40064010|RECALL|消息已被本机器人撤回，无法重复操作|视为已撤回，可幂等忽略
            40061001|RECALL|请求参数无效|-
            50065001|RECALL|撤回失败|稍后重试|R
            306001|RECALL|撤回消息参数错误|-
            306002|RECALL|撤回消息消息 id 错误|-
            306003|RECALL|获取消息错误|可重试|R
            306004|RECALL|没有撤回此消息的权限|-
            306005|RECALL|消息撤回失败|可重试|R
            306006|RECALL|获取子频道失败|可重试|R
            40035001|MEDIA|图片格式不支持|仅 png/jpeg/gif/webp，且扩展名需与 Content-Type 一致
            40035002|MEDIA|图片超过大小上限|单张不超过 10MB
            40035003|MEDIA|上传任务不存在、已过期（4 小时）或不属于当前机器人|重新 prepare
            40035006|MEDIA|素材服务内部错误（COS 处理、链接生成失败）|稍后重试|R
            40035007|MEDIA|图片数量超过上限（100 张）|删除不再使用的图片后重试
            40035008|MEDIA|图片不存在或已被删除|-
            40035009|MEDIA|图片已过期或已被删除，引用链接不可用|重新上传
            40035010|MEDIA|引用链接无效或不属于当前机器人|qqbot-media 链接与机器人绑定
            304010|MEDIA|图片转存错误|-
            304017|MEDIA|图片上传错误|-
            304020|MEDIA|文件大小超限|-
            304021|MEDIA|下载文件错误|-
            630001|INTERACTION|互动回调参数无效|检查请求参数
            630002|INTERACTION|获取 AppID 失败|检查 Authorization Header
            630003|INTERACTION|AppID 不匹配|AppID 与 interaction_id 不匹配，确认使用正确的 Bot Token
            630004|INTERACTION|互动数据写入失败|稍后重试|R
            630005|INTERACTION|互动数据读取失败|稍后重试|R
            630006|INTERACTION|读取请求 AppID 失败|检查请求 Header
            630007|INTERACTION|互动数据过大|减小请求体
            630008|INTERACTION|互动预处理失败|检查请求参数
            301000|CHANNEL|子频道权限：参数错误|-
            301001|CHANNEL|子频道权限：查询频道信息错误|-
            301002|CHANNEL|子频道权限：查询子频道权限错误|-
            301003|CHANNEL|子频道权限：修改子频道权限错误|-
            301004|CHANNEL|子频道权限：私密子频道关联人数到达上限|-
            301005|CHANNEL|子频道权限：调用 RPC 服务失败|-
            301006|CHANNEL|子频道权限：非群成员没有查询权限|-
            301007|CHANNEL|子频道权限：参数超过数量限制|-
            302000|CHANNEL|日程：参数错误|-
            302001|CHANNEL|日程：查询频道信息错误|-
            302002|CHANNEL|日程：查询日程列表失败|-
            302003|CHANNEL|日程：查询日程失败|-
            302004|CHANNEL|日程：修改日程失败|-
            302005|CHANNEL|日程：删除日程失败|-
            302006|CHANNEL|日程：创建日程失败|-
            302007|CHANNEL|日程：获取创建者信息失败|-
            302008|CHANNEL|日程：子频道 ID 不能为空|-
            302009|CHANNEL|日程：频道系统错误|联系平台
            302010|CHANNEL|日程：暂无修改日程权限|-
            302011|CHANNEL|日程：日程活动已被删除|-
            302012|CHANNEL|日程：每天只能创建 10 个日程|-
            302013|CHANNEL|日程：创建日程触发安全打击|-
            302014|CHANNEL|日程：持续时间超过 7 天|-
            302015|CHANNEL|日程：开始时间不能早于当前时间|-
            302016|CHANNEL|日程：结束时间不能早于开始时间|-
            302017|CHANNEL|日程：Schedule 对象为空|-
            302018|CHANNEL|日程：参数类型转换失败|-
            302019|CHANNEL|日程：调用下游失败|联系平台
            302020|CHANNEL|日程：内容违规、账号违规|-
            302021|CHANNEL|日程：频道内当日新增活动达上限|-
            302022|CHANNEL|日程：不能绑定非当前频道的子频道|-
            302023|CHANNEL|日程：开始时跳转不可绑定日程子频道|-
            302024|CHANNEL|日程：绑定的子频道不存在|-
            304003|CHANNEL|URL_NOT_ALLOWED：url 未报备|先报备链接
            304005|CHANNEL|EMBED_LIMIT：embed 长度超限|-
            304006|CHANNEL|SERVER_CONFIG：后台配置错误|联系平台
            304007|CHANNEL|GET_GUILD：查询频道异常|-
            304008|CHANNEL|GET_BOT：查询机器人异常|-
            304009|CHANNEL|GET_CHANNEL：查询子频道异常|-
            304011|CHANNEL|NO_TEMPLATE：模板不存在|-
            304012|CHANNEL|GET_TEMPLATE：取模板错误|-
            304014|CHANNEL|TEMPLATE_PRIVILEGE：没有模板权限|申请模板权限
            304016|CHANNEL|SEND_ERROR：发消息错误|-
            304018|CHANNEL|SESSION_NOT_EXIST：机器人没连上 gateway|先建立 WS 连接
            304022|CHANNEL|PUSH_TIME：推送消息时间限制|-
            304023|CHANNEL|PUSH_MSG_ASYNC_OK：推送消息异步成功，等待人工审核|不算失败
            304024|CHANNEL|REPLY_MSG_ASYNC_OK：回复消息异步成功，等待人工审核|不算失败
            304025|CHANNEL|BEAT：消息被打击|-
            304026|CHANNEL|MSG_ID：回复的消息 id 错误|-
            304027|CHANNEL|MSG_EXPIRE：回复的消息过期|-
            304028|CHANNEL|MSG_PROTECT：非 At 当前用户的消息不允许回复|-
            304029|CHANNEL|CORPUS_ERROR：调语料服务错误|-
            304030|CHANNEL|CORPUS_NOT_MATCH：语料不匹配|-
            304031|CHANNEL|私信已关闭|-
            304032|CHANNEL|私信不存在|-
            304033|CHANNEL|拉私信错误|-
            304034|CHANNEL|不是私信成员|-
            304035|CHANNEL|推送消息超过子频道数量限制|-
            304038|CHANNEL|消息按钮组件不存在|-
            304039|CHANNEL|消息按钮组件解析错误|-
            304040|CHANNEL|消息按钮组件消息内容错误|-
            304044|CHANNEL|取消息设置错误|-
            304045|CHANNEL|子频道主动消息数限频|-
            304046|CHANNEL|不允许在此子频道发主动消息|-
            304047|CHANNEL|主动消息推送超过限制的子频道数|-
            304048|CHANNEL|不允许在此频道发主动消息|-
            304049|CHANNEL|私信主动消息数限频|-
            304050|CHANNEL|私信主动消息总量限频|-
            304051|CHANNEL|消息设置引导请求构造错误|-
            304052|CHANNEL|发消息设置引导超频|-
            501001|CHANNEL|公告：参数校验失败|-
            501002|CHANNEL|公告：创建子频道公告失败|可重试|R
            501003|CHANNEL|公告：删除子频道公告失败|可重试|R
            501004|CHANNEL|公告：获取频道信息失败|可重试|R
            501005|CHANNEL|公告：MessageID 错误|-
            501006|CHANNEL|公告：创建频道全局公告失败|可重试|R
            501007|CHANNEL|公告：删除频道全局公告失败|可重试|R
            501008|CHANNEL|公告：MessageID 不存在|-
            501009|CHANNEL|公告：MessageID 解析失败|-
            501010|CHANNEL|公告：此条消息非子频道内消息|-
            501011|CHANNEL|精华消息：创建失败|可重试|R
            501012|CHANNEL|精华消息：删除失败|可重试|R
            501013|CHANNEL|精华消息超过最大数量|-
            501014|CHANNEL|公告：安全打击|-
            501015|CHANNEL|公告：此消息不允许设置|-
            501016|CHANNEL|公告：推荐子频道超过最大数量|-
            501017|CHANNEL|公告：非频道主或管理员|-
            501018|CHANNEL|公告：推荐子频道 ID 无效|-
            501019|CHANNEL|公告：公告类型错误|-
            501020|CHANNEL|公告：创建推荐子频道类型频道公告失败|-
            502001|CHANNEL|禁言：频道 id 无效|-
            502002|CHANNEL|禁言：频道 id 为空|-
            502003|CHANNEL|禁言：用户 id 无效|-
            502004|CHANNEL|禁言：用户 id 为空|-
            502005|CHANNEL|禁言：timestamp 不合法|-
            502006|CHANNEL|禁言：timestamp 无效|-
            502007|CHANNEL|禁言：参数转换错误|-
            502008|CHANNEL|禁言：RPC 调用失败|-
            502009|CHANNEL|禁言：安全打击|-
            502010|CHANNEL|禁言：请求头错误|-
            503001|CHANNEL|帖子：频道 id 无效|-
            503002|CHANNEL|帖子：频道 id 为空|-
            503003|CHANNEL|帖子：获取子频道信息失败|-
            503004|CHANNEL|帖子：超出发布频次限制|-
            503005|CHANNEL|帖子：标题为空|-
            503006|CHANNEL|帖子：内容为空|-
            503007|CHANNEL|帖子：帖子 ID 为空|-
            503008|CHANNEL|帖子：获取 X-Uin 失败|-
            503009|CHANNEL|帖子：帖子 ID 无效或不合法|-
            503010|CHANNEL|帖子：通过 Uin 获取 TinyID 失败|-
            503011|CHANNEL|帖子：帖子 ID 内时间戳无效|-
            503012|CHANNEL|帖子：帖子不存在或已删除|-
            503013|CHANNEL|帖子：服务器内部错误|-
            503014|CHANNEL|帖子：JSON 内容解析失败|-
            503015|CHANNEL|帖子：内容转换失败|-
            503016|CHANNEL|帖子：链接数量超过限制|-
            503017|CHANNEL|帖子：字数超过限制|-
            503018|CHANNEL|帖子：图片数量超过限制|-
            503019|CHANNEL|帖子：视频数量超过限制|-
            503020|CHANNEL|帖子：标题长度超过限制|-
            504001|CHANNEL|消息频率：请求参数无效|-
            504002|CHANNEL|消息频率：获取 HTTP 头失败|-
            504003|CHANNEL|消息频率：获取 BOT UIN 错误|-
            504004|CHANNEL|消息频率：获取消息频率设置信息错误|-
            610001|CHANNEL|频道权限：获取频道 ID 失败|-
            610002|CHANNEL|频道权限：获取 HTTP 头失败|-
            610003|CHANNEL|频道权限：获取机器人号码失败|-
            610004|CHANNEL|频道权限：获取机器人角色失败|-
            610005|CHANNEL|频道权限：获取机器人角色内部错误|-
            610006|CHANNEL|频道权限：拉取机器人权限列表失败|-
            610007|CHANNEL|频道权限：机器人不在频道内|-
            610008|CHANNEL|频道权限：无效参数|-
            610009|CHANNEL|频道权限：获取 API 接口详情失败|-
            610010|CHANNEL|频道权限：API 接口已授权|-
            610011|CHANNEL|频道权限：获取机器人信息失败|-
            610012|CHANNEL|频道权限：限频失败|-
            610013|CHANNEL|频道权限：已限频|-
            610014|CHANNEL|频道权限：api 授权链接发送失败|-
            620001|CHANNEL|表情表态：无效参数|-
            620002|CHANNEL|表情表态：已达表情反应类型数量上限|-
            620003|CHANNEL|表情表态：已设置过该表情|-
            620004|CHANNEL|表情表态：没有设置过该表情|-
            620005|CHANNEL|表情表态：没有权限设置|-
            620006|CHANNEL|表情表态：操作限频|-
            620007|CHANNEL|表情表态：操作失败|可重试|R
            1100100|RATE_LIMIT|安全打击：消息被限频|降低发送频率|R
            1100101|CHANNEL|安全打击：内容涉及敏感|修改内容
            1100102|CHANNEL|安全打击：暂未获得新功能体验资格|-
            1100103|CHANNEL|安全打击|-
            1100104|CHANNEL|安全打击：该群已失效或当前群已不存在|-
            1100300|SERVER|系统内部错误|可重试|R
            1100301|PERMISSION|调用方不是群成员|-
            1100302|CHANNEL|获取指定频道名称失败|-
            1100303|PERMISSION|主页频道非管理员不允许发消息|-
            1100304|PERMISSION|@次数鉴权失败|-
            1100305|CHANNEL|TinyId 转换 Uin 失败|-
            1100306|PERMISSION|非私有频道成员|-
            1100307|PERMISSION|非白名单应用子频道|-
            1100308|RATE_LIMIT|触发频道内限频|降频|R
            1100499|COMMON|其他错误|-
            3300006|CHANNEL|编辑消息：安全打击|-
            """;

    private static final Map<Integer, Info> TABLE = load();

    private static Map<Integer, Info> load() {
        Map<Integer, Info> map = new LinkedHashMap<>();
        for (String line : RAW.split("\\R")) {
            String s = line.trim();
            if (s.isEmpty() || s.startsWith("#")) {
                continue;
            }
            String[] f = s.split("\\|", -1);
            if (f.length < 3) {
                throw new IllegalStateException("错误码表行格式错误: " + s);
            }
            int code = Integer.parseInt(f[0].trim());
            Category cat = Category.valueOf(f[1].trim());
            String meaning = f[2].trim();
            String hint = f.length > 3 && !"-".equals(f[3].trim()) ? f[3].trim() : null;
            boolean retryable = f.length > 4 && "R".equalsIgnoreCase(f[4].trim());
            if (map.put(code, new Info(code, cat, meaning, hint, retryable)) != null) {
                throw new IllegalStateException("错误码表重复定义: " + code);
            }
        }
        return Collections.unmodifiableMap(map);    }

    private ErrorCodes() {
    }

    /**
     * 查询错误码详情。
     *
     * @param code 官方 err_code
     * @return 命中时返回详情，未收录返回空
     */
    public static Optional<Info> of(int code) {
        return Optional.ofNullable(TABLE.get(code));
    }

    /**
     * @param code 官方 err_code
     * @return 中文排查建议；未收录返回 null
     */
    public static String hint(int code) {
        Info i = TABLE.get(code);
        return i == null ? null : i.hint();
    }

    /**
     * @param code 官方 err_code
     * @return 含义（官方描述）；未收录返回 null
     */
    public static String meaning(int code) {
        Info i = TABLE.get(code);
        return i == null ? null : i.meaning();
    }

    /**
     * 分类：优先查表，未收录时按号段推断。
     *
     * @param code 官方 err_code
     * @return 分类（未收录且无法推断时为 COMMON）
     */
    public static Category categoryOf(int code) {
        Info i = TABLE.get(code);
        if (i != null) {
            return i.category();
        }
        String domain = domain(code);
        if (domain == null) {
            return Category.COMMON;
        }
        return switch (domain) {
            case "鉴权/权限" -> Category.AUTH;
            case "消息发送" -> Category.MESSAGE;
            case "素材管理" -> Category.MEDIA;
            case "撤回消息" -> Category.RECALL;
            case "群管理" -> Category.PERMISSION;
            case "互动回调" -> Category.INTERACTION;
            case "服务端" -> Category.SERVER;
            default -> Category.CHANNEL;
        };
    }

    /**
     * @param code 官方 err_code
     * @return 官方标注为可重试（系统错误类）
     */
    public static boolean isRetryable(int code) {
        Info i = TABLE.get(code);
        return i != null && i.retryable();
    }

    /**
     * 按号段推断所属业务模块，便于在未收录错误码时给出方向。
     *
     * @param code 官方 err_code
     * @return 模块名；无法判断返回 null
     */
    public static String domain(int code) {
        if (code >= 10000 && code < 14000) {
            return "鉴权/权限";
        }
        if (code >= 300000 && code < 301000) {
            return "子频道权限";
        }
        if (code >= 301000 && code < 302000) {
            return "子频道权限";
        }
        if (code >= 302000 && code < 303000) {
            return "日程";
        }
        if (code >= 304000 && code < 305000) {
            return "消息发送";
        }
        if (code >= 306000 && code < 307000) {
            return "撤回消息";
        }
        if (code >= 40034000 && code < 40035000) {
            return "消息发送";
        }
        if (code >= 40035000 && code < 40036000) {
            return "素材管理";
        }
        if (code >= 40054000 && code < 40055000) {
            return "消息发送";
        }
        if (code >= 40064000 && code < 40065000) {
            return "撤回消息";
        }
        if (code >= 40100000 && code < 40200000) {
            return "群管理";
        }
        if (code >= 501000 && code < 502000) {
            return "公告";
        }
        if (code >= 502000 && code < 503000) {
            return "禁言";
        }
        if (code >= 503000 && code < 504000) {
            return "帖子";
        }
        if (code >= 504000 && code < 505000) {
            return "消息频率";
        }
        if (code >= 610000 && code < 620000) {
            return "频道权限";
        }
        if (code >= 620000 && code < 630000) {
            return "表情表态";
        }
        if (code >= 630000 && code < 640000) {
            return "互动回调";
        }
        if (code >= 1000000 && code < 3000000) {
            return "消息发送";
        }
        if (code >= 3000000 && code < 4000000) {
            return "编辑消息";
        }
        if (code >= 500 && code < 600) {
            return "版本兼容/消息体";
        }
        return null;
    }

    /**
     * 把官方错误码映射成对应异常类型。
     *
     * @param code       官方 err_code
     * @param message    官方 message（仅作展示，不要用于分支）
     * @param traceId    链路追踪 ID
     * @param httpStatus HTTP 状态码
     * @return 异常实例
     */
    public static ApiException toException(int code, String message, String traceId, int httpStatus) {
        Category cat = categoryOf(code);
        if (httpStatus == 429) {
            return new RateLimitException(code, message, traceId, httpStatus);
        }
        if (httpStatus == 401 && cat != Category.PERMISSION) {
            return new AuthException(code, message, traceId, httpStatus);
        }
        return switch (cat) {
            case AUTH -> new AuthException(code, message, traceId, httpStatus);
            case PERMISSION -> new PermissionException(code, message, traceId, httpStatus);
            case RATE_LIMIT -> new RateLimitException(code, message, traceId, httpStatus);
            case RECALL, MESSAGE -> new MessageStateException(code, message, traceId, httpStatus);
            case MEDIA -> new MediaException(code, message, traceId, httpStatus);
            case INTERACTION, CHANNEL, SERVER, COMMON -> new ApiException(code, message, traceId, httpStatus);
        };
    }

    /**
     * 已收录错误码数量（用于自检/文档统计）。
     *
     * @return 条数
     */
    public static int size() {
        return TABLE.size();
    }
}
