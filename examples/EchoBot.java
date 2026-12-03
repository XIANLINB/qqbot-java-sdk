import com.xuanji.qqbot.Bot;

/**
 * 最小回声机器人：单聊 + 群 @。
 *
 * <pre>
 * 单聊：你好       -> 你也好
 * 群聊：@机器人 你好 -> 你也好
 * </pre>
 */
public final class EchoBot {

    public static void main(String[] args) {
        Bot.start(System.getenv("QQBOT_APP_ID"), System.getenv("QQBOT_APP_SECRET"))
                .onC2c("你好", (msg, bot) -> "你也好")
                .onGroupAt("你好", (msg, bot) -> "你也好")
                .await();
    }
}
