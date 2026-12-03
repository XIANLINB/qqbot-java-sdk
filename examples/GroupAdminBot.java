import com.xuanji.qqbot.Bot;

import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 群管理最小示例：
 *
 * <pre>
 * @机器人 禁言 @张三 1   -> 禁言张三 1 分钟
 * @机器人 撤回            -> 撤回机器人自己 2 分钟内发的消息
 * @机器人 群信息          -> 返回群名称/人数
 * </pre>
 *
 * 需要机器人是群管理员，并拥有 GROUP_MESSAGE_CREATE（接收所有群消息）权限。
 */
public final class GroupAdminBot {

    private static final Pattern MUTE = Pattern.compile("禁言\\s*(\\d+)");

    public static void main(String[] args) {
        Bot.start(System.getenv("QQBOT_APP_ID"), System.getenv("QQBOT_APP_SECRET"))
                .onGroupMessageRegex("禁言\\s*\\d+", (msg, bot) -> {
                    Matcher m = MUTE.matcher(msg.contentWithoutMentions().trim());
                    if (!m.matches()) {
                        return "格式：@机器人 禁言 @某人 1";
                    }
                    int minutes = Integer.parseInt(m.group(1));
                    try {
                        int count = bot.groups().muteMentioned(msg, Duration.ofMinutes(minutes));
                        return "已禁言 " + count + " 人，时长 " + minutes + " 分钟";
                    } catch (RuntimeException e) {
                        return "禁言失败：" + e.getMessage();
                    }
                })
                .onGroupMessage("撤回", (msg, bot) -> {
                    try {
                        bot.groups().recall(msg.groupOpenid(), msg.messageId());
                        return "已撤回";
                    } catch (RuntimeException e) {
                        return "撤回失败：" + e.getMessage();
                    }
                })
                .onGroupMessage("群信息", (msg, bot) -> {
                    try {
                        var info = bot.groups().info(msg.groupOpenid());
                        return "群名：" + info.groupName() + "，人数：" + info.groupMemberNum();
                    } catch (RuntimeException e) {
                        return "查询失败：" + e.getMessage();
                    }
                })
                .await();
    }
}
