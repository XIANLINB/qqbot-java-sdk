import com.xuanji.qqbot.Bot;
import com.xuanji.qqbot.event.GroupMessageCreate;
import com.xuanji.qqbot.spring.At;
import com.xuanji.qqbot.spring.Command;
import com.xuanji.qqbot.spring.CommandMatchType;
import com.xuanji.qqbot.spring.GroupMessageCreateEvent;
import com.xuanji.qqbot.spring.Xuanji;

import java.time.Duration;

/**
 * Spring Boot 注解版插件。放在 @SpringBootApplication 扫描范围内即可。
 */
@Xuanji
public class SpringEchoPlugin {

    @GroupMessageCreateEvent
    @Command(value = "你好", at = At.REQUIRED)
    public String hello(GroupMessageCreate msg) {
        return "你也好";
    }

    @GroupMessageCreateEvent
    @Command(value = "禁言\\s*\\d+", type = CommandMatchType.REGEX, at = At.REQUIRED)
    public String mute(GroupMessageCreate msg, Bot bot) {
        try {
            bot.groups().muteMentioned(msg, Duration.ofMinutes(1));
            return "已禁言 1 分钟";
        } catch (RuntimeException e) {
            return "禁言失败：" + e.getMessage();
        }
    }
}
