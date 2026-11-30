package com.xuanji.qqbot.event;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 运行时事件订阅开关（本地过滤层）。
 * <p>
 * <b>两个层次要分清</b>：
 * <ul>
 *   <li><b>协议级 intents</b>：决定平台推什么，通过 WebSocket Identify 下发，<b>改动需重连才生效</b>。
 *       见 {@link #intents()} / {@link #setIntents(long)} 与配置 {@code xuanji.bots[].subscribe-all / events}。</li>
 *   <li><b>本地订阅（本类）</b>：决定已收到的某个事件是否分发给业务监听，<b>即时生效、不重连、不影响平台推送</b>。
 *       典型用法：控制台临时屏蔽某类事件做调试，或按需开启高频事件。</li>
 * </ul>
 * 适合给 Web 控制台做「查看全部事件 / 单选 / 批量订阅 / 取消订阅」——
 * {@link #list()} 返回带中文名、intent、开关状态的快照，界面直接渲染。
 */
public final class Subscriptions {
    /** 已关闭的事件名 */
    private final Set<String> disabled = ConcurrentHashMap.newKeySet();
    /** 协议级 intents（仅记录，改动需自行重连） */
    private volatile long intents;

    /**
     * 订阅状态快照。
     *
     * @param type         事件名
     * @param nameZh       中文名
     * @param intent       所属 intent 位；-1 表示系统事件
     * @param subscribable 是否可订阅
     * @param enabled      本地是否放行（系统事件恒为 true）
     */
    public record State(String type, String nameZh, long intent, boolean subscribable, boolean enabled) {
    }

    /**
     * @return 全部事件的状态快照，按目录顺序
     */
    public List<State> list() {
        List<State> out = new ArrayList<>();
        for (EventCatalog.Descriptor d : EventCatalog.all()) {
            out.add(stateOf(d));
        }
        return out;
    }

    /**
     * @param type 事件名
     * @return 单个事件状态；未知事件返回空
     */
    public Optional<State> get(String type) {
        return EventCatalog.of(type).map(this::stateOf);
    }

    /**
     * 开启订阅（恢复分发）。
     *
     * @param type 事件名
     * @return true 表示状态确实变化；未知/系统事件返回 false
     */
    public boolean enable(String type) {
        String t = normalize(type);
        if (!subscribable(t)) {
            return false;
        }
        return disabled.remove(t);
    }

    /**
     * 关闭订阅（停止分发该事件）。
     *
     * @param type 事件名
     * @return true 表示状态确实变化；未知/系统事件返回 false
     */
    public boolean disable(String type) {
        String t = normalize(type);
        if (!subscribable(t)) {
            return false;
        }
        return disabled.add(t);
    }

    /**
     * 批量开启。
     *
     * @param types 事件名列表
     * @return 实际变更数量
     */
    public int enableAll(List<String> types) {
        int n = 0;
        for (String t : types) {
            if (enable(t)) {
                n++;
            }
        }
        return n;
    }

    /**
     * 批量关闭。
     *
     * @param types 事件名列表
     * @return 实际变更数量
     */
    public int disableAll(List<String> types) {
        int n = 0;
        for (String t : types) {
            if (disable(t)) {
                n++;
            }
        }
        return n;
    }

    /**
     * 开启全部可订阅事件。
     *
     * @return 实际变更数量
     */
    public int enableAll() {
        int n = disabled.size();
        disabled.clear();
        return n;
    }

    /**
     * 关闭全部可订阅事件。
     *
     * @return 实际变更数量
     */
    public int disableAll() {
        int n = 0;
        for (EventCatalog.Descriptor d : EventCatalog.subscribable()) {
            if (disabled.add(d.type())) {
                n++;
            }
        }
        return n;
    }

    /**
     * @param type 事件名
     * @return 是否可订阅
     */
    public boolean subscribable(String type) {
        String t = normalize(type);
        return EventCatalog.of(t).map(EventCatalog.Descriptor::subscribable).orElse(false);
    }

    /**
     * 该事件是否应分发给业务监听。
     *
     * @param type 事件名
     * @return 未知事件与系统事件一律放行
     */
    public boolean shouldProcess(String type) {
        return type == null || !disabled.contains(type);
    }

    /**
     * @return 协议级 intents（记录值，供控制台展示）
     */
    public long intents() {
        return intents;
    }

    /**
     * 记录协议级 intents（不会自动重连；要让改动生效需重新 {@code connectGateway}）。
     *
     * @param bits intent 位
     */
    public void setIntents(long bits) {
        this.intents = bits;
    }

    /**
     * @param bits intent 位
     * @return 该 intent 是否当前生效
     */
    public boolean hasIntent(long bits) {
        return (intents & bits) != 0;
    }

    /**
     * @param name intent 名称，如 GROUP_AND_C2C_EVENT
     * @return 是否当前生效
     */
    public boolean hasIntent(String name) {
        long bit = Intents.byName(name);
        return bit != 0 && hasIntent(bit);
    }

    private State stateOf(EventCatalog.Descriptor d) {
        return new State(d.type(), d.nameZh(), d.intent(), d.subscribable(),
                !d.subscribable() || !disabled.contains(d.type()));
    }

    /**
     * 事件名归一化（大小写不敏感）。
     *
     * @param type 事件名
     * @return 目录中的规范名；未知返回原值
     */
    public static String normalize(String type) {
        if (type == null) {
            return null;
        }
        String upper = type.trim().toUpperCase(Locale.ROOT);
        return EventCatalog.of(upper).map(EventCatalog.Descriptor::type).orElse(upper);
    }
}
