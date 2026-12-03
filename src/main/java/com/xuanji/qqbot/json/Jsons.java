package com.xuanji.qqbot.json;

import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 平台响应「宽松解析」约定：平台文档与实际返回经常不一致（同一接口可能返回数组，
 * 也可能包一层 {@code {"data":[…]}} / {@code {"roles":[…]}} / {@code {"message_ids":[…]}}）。
 * <p>
 * 统一规则，所有解析都走这里，避免各处重复猜结构：
 * <ol>
 *   <li>取数组：节点本身是数组就用它；是对象就依次尝试给定的键（剥一层包装）；都没有返回 null，不抛异常</li>
 *   <li>取文本：依次尝试给定的键，空串与 null 跳过；节点本身就是文本时直接用它</li>
 *   <li>转对象：反序列化失败返回 null，不把解析异常抛给调用方</li>
 *   <li>取不到就返回「空」（空列表 / null），绝不因为缺字段而 NPE</li>
 * </ol>
 * 平台新增包装字段时，只需在调用处补一个键名，不用改解析逻辑。
 */
public final class Jsons {
    private static final Logger log = LoggerFactory.getLogger(Jsons.class);

    private Jsons() {
    }

    /**
     * 取数组节点：容忍「直接给数组」与「包一层对象」两种形态。
     *
     * @param node 原始响应节点
     * @param keys 包装对象里的候选数组键名，按顺序尝试
     * @return 数组节点；取不到返回 null
     */
    public static com.fasterxml.jackson.databind.JsonNode array(
            com.fasterxml.jackson.databind.JsonNode node, String... keys) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        if (node.isArray()) {
            return node;
        }
        if (node.isObject() && keys != null) {
            for (String key : keys) {
                com.fasterxml.jackson.databind.JsonNode v = node.get(key);
                if (v != null && v.isArray()) {
                    return v;
                }
            }
        }
        return null;
    }

    /**
     * 取对象节点：依次尝试给定键，返回第一个对象字段（不回退到节点本身，避免把整个载荷当成子对象）。
     *
     * @param node 原始响应节点
     * @param keys 候选嵌套键名，按顺序尝试
     * @return 对象节点；取不到返回 null
     */
    public static com.fasterxml.jackson.databind.JsonNode obj(
            com.fasterxml.jackson.databind.JsonNode node, String... keys) {
        if (node == null || node.isNull() || node.isMissingNode() || keys == null) {
            return null;
        }
        for (String key : keys) {
            com.fasterxml.jackson.databind.JsonNode v = node.get(key);
            if (v != null && v.isObject()) {
                return v;
            }
        }
        return null;
    }

    /**
     * 取文本：依次尝试给定键，跳过空值；节点本身是文本时直接用它。
     *
     * @param node 原始响应节点
     * @param keys 候选键名，按顺序尝试
     * @return 文本；取不到返回 null
     */
    public static String text(com.fasterxml.jackson.databind.JsonNode node, String... keys) {
        if (node == null || node.isNull() || node.isMissingNode()) {
            return null;
        }
        if (keys == null || keys.length == 0) {
            return node.isValueNode() ? node.asText(null) : null;
        }
        for (String key : keys) {
            com.fasterxml.jackson.databind.JsonNode v = node.get(key);
            if (v != null && !v.isNull() && v.isValueNode()) {
                String s = v.asText(null);
                if (s != null && !s.isBlank()) {
                    return s;
                }
            }
        }
        return null;
    }

    /**
     * 数组转列表；取不到返回空列表。
     *
     * @param node 原始响应节点
     * @param type 元素类型
     * @param keys 包装对象里的候选数组键名
     * @param <T>  元素类型
     * @return 元素列表
     */
    public static <T> List<T> listOf(com.fasterxml.jackson.databind.JsonNode node,
                                     Class<T> type, String... keys) {
        com.fasterxml.jackson.databind.JsonNode arr = array(node, keys);
        if (arr == null) {
            return List.of();
        }
        List<T> out = new ArrayList<>();
        for (com.fasterxml.jackson.databind.JsonNode item : arr) {
            T value = as(item, type);
            if (value != null) {
                out.add(value);
            }
        }
        return out;
    }

    /**
     * 节点转对象；反序列化失败返回 null。
     *
     * @param node 原始响应节点
     * @param type 目标类型
     * @param <T>  目标类型
     * @return 对象；失败返回 null
     */
    public static <T> T as(com.fasterxml.jackson.databind.JsonNode node, Class<T> type) {
        if (node == null || node.isNull() || type == null) {
            return null;
        }
        try {
            return Json.mapper().treeToValue(node, type);
        } catch (Exception e) {
            if (log.isDebugEnabled()) {
                log.debug("[JSON] 节点转 {} 失败，按 null 处理: {}", type.getSimpleName(), e.getMessage());
            }
            return null;
        }
    }
}
