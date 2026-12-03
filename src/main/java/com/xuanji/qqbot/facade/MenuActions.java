package com.xuanji.qqbot.facade;

import com.xuanji.qqbot.Bot;
import com.xuanji.qqbot.api.MenuPanelApi;

/**
 * 菜单 / 指令面板能力门面。
 */
public final class MenuActions {
    private final Bot bot;

    /**
     * @param bot 所属机器人
     */
    public MenuActions(Bot bot) {
        this.bot = bot;
    }

    /**
     * @return 菜单与面板 API
     */
    public MenuPanelApi api() {
        return bot.menuPanel();
    }
}
