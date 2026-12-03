package com.xuanji.qqbot.facade;

import com.xuanji.qqbot.api.MenuPanelApi;

/**
 * 菜单 / 指令面板能力门面。
 */
public final class MenuActions {
    private final MenuPanelApi menuPanelApi;

    /**
     * @param menuPanelApi 菜单/面板 API
     */
    public MenuActions(MenuPanelApi menuPanelApi) {
        this.menuPanelApi = menuPanelApi;
    }

    /**
     * @return 菜单与面板 API
     */
    public MenuPanelApi api() {
        return menuPanelApi;
    }
}
