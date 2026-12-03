package com.xuanji.qqbot.facade;

import com.xuanji.qqbot.api.MenuPanelApi;
import com.xuanji.qqbot.model.menu.MenuConfig;
import com.xuanji.qqbot.model.panel.PanelModels;

import java.util.List;

/**
 * 菜单 / 指令面板场景门面。
 */
public final class MenuActions {
    private final MenuPanelApi menuPanelApi;

    /**
     * @param menuPanelApi 菜单/面板 API
     */
    public MenuActions(MenuPanelApi menuPanelApi) {
        this.menuPanelApi = menuPanelApi;
    }

    /** @return 全局菜单 */
    public MenuConfig getMenu() {
        return menuPanelApi.getMenu();
    }

    /** @param menu 菜单 @return 结果 */
    public MenuPanelApi.MenuUpdateResult putMenu(MenuConfig.Menu menu) {
        return menuPanelApi.putMenu(menu);
    }

    /** @return 分享链接 */
    public MenuPanelApi.ShareUrlLink shareUrl() {
        return menuPanelApi.generateShareUrl();
    }

    /** @param callbackData 回调数据 @return 分享链接 */
    public MenuPanelApi.ShareUrlLink shareUrl(String callbackData) {
        return menuPanelApi.generateShareUrl(callbackData);
    }

    /** @param scope 作用域 @param cursor 游标 @param limit 条数 @return 面板页 */
    public PanelModels.PanelPage listPanels(String scope, String cursor, Integer limit) {
        return menuPanelApi.listPanels(scope, cursor, limit);
    }

    /** @param request 请求 @return 创建结果 */
    public PanelModels.CreatePanelResult createPanel(PanelModels.CreateOrUpdatePanelRequest request) {
        return menuPanelApi.createPanel(request);
    }

    /** @param panelId 面板 id @return 详情 */
    public PanelModels.PanelDetail getPanel(String panelId) {
        return menuPanelApi.getPanel(panelId);
    }

    /** @param panelId 面板 id @param panel 面板 @return 结果 */
    public MenuPanelApi.MenuUpdateResult putPanel(String panelId, PanelModels.Panel panel) {
        return menuPanelApi.putPanel(panelId, panel);
    }

    /** @param panelId 面板 id @param request 请求 @return 结果 */
    public MenuPanelApi.MenuUpdateResult putPanel(String panelId, PanelModels.CreateOrUpdatePanelRequest request) {
        return menuPanelApi.putPanel(panelId, request);
    }

    /** @param panelId 面板 id */
    public void deletePanel(String panelId) {
        menuPanelApi.deletePanel(panelId);
    }

    /** @param panelId 面板 id @param op 操作 @param groupOpenids 群 @param userOpenids 用户 @return 结果 */
    public MenuPanelApi.PanelTargetResult updatePanelTarget(String panelId, String op,
                                                            List<String> groupOpenids,
                                                            List<String> userOpenids) {
        return menuPanelApi.updatePanelTarget(panelId, op, userOpenids, groupOpenids);
    }

    /** @param panelId 面板 id @param groupOpenids 群 @return 结果 */
    public MenuPanelApi.PanelTargetResult addPanelGroups(String panelId, List<String> groupOpenids) {
        return menuPanelApi.addPanelGroups(panelId, groupOpenids);
    }

    /** @param panelId 面板 id @param groupOpenids 群 @return 结果 */
    public MenuPanelApi.PanelTargetResult removePanelGroups(String panelId, List<String> groupOpenids) {
        return menuPanelApi.removePanelGroups(panelId, groupOpenids);
    }

    /** @param panelId 面板 id @param userOpenids 用户 @return 结果 */
    public MenuPanelApi.PanelTargetResult addPanelUsers(String panelId, List<String> userOpenids) {
        return menuPanelApi.addPanelUsers(panelId, userOpenids);
    }

    /** @param panelId 面板 id @param userOpenids 用户 @return 结果 */
    public MenuPanelApi.PanelTargetResult removePanelUsers(String panelId, List<String> userOpenids) {
        return menuPanelApi.removePanelUsers(panelId, userOpenids);
    }

    /** @return 底层菜单/面板 API */
    public MenuPanelApi api() {
        return menuPanelApi;
    }
}
