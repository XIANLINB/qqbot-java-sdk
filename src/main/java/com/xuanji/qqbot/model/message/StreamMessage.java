package com.xuanji.qqbot.model.message;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 流式单聊消息请求体。
 * <p>
 * 对应官方 POST /v2/users/{user_openid}/stream_messages。
 * 每个分片使用相同 stream_msg_id，index 从 0 递增。
 * <p>
 * 官方对两个字段的定义互不相干，不能混为一谈：
 * <ul>
 *   <li>{@code input_mode=append}（默认）— {@code content_raw} 是<b>增量</b>，拼接到已下发内容之后；</li>
 *   <li>{@code input_mode=replace} — {@code content_raw} 是<b>当前全量正文</b>，必须以
 *       已下发内容（前缀）开头，平台只用它替换未下发的后缀；</li>
 *   <li>{@code input_state=1/10} — 仅表示「生成中 / 生成结束」，两种 input_mode 都能配 10。</li>
 * </ul>
 * 因此结束片既可以写成「append + 最后一段增量」（{@link #finishAppend}），
 * 也可以写成「replace + 完整正文」（{@link #finishReplace}）；
 * 但 <b>append 模式下已发正文不能再用 replace 只传最后一片</b>——那会丢掉前面所有内容。
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public record StreamMessage(
        /** 模式：append=增量拼接（默认）；replace=全量替换（须以已下发前缀开头） */
        @JsonProperty("input_mode") String inputMode,
        /** 状态：1=生成中，10=生成结束（与 input_mode 独立） */
        @JsonProperty("input_state") Integer inputState,
        /** 分片序号，从 0 递增 */
        @JsonProperty("index") Integer index,
        /** 内容类型：text / markdown */
        @JsonProperty("content_type") String contentType,
        /** 本片正文：append 为增量，replace 为全量 */
        @JsonProperty("content_raw") String contentRaw,
        /** 被动回复事件 id，与 msg_id 二选一 */
        @JsonProperty("event_id") String eventId,
        /** 被动回复原消息 id */
        @JsonProperty("msg_id") String msgId,
        /** 流式消息 id；首片由服务端返回，续片回传 */
        @JsonProperty("stream_msg_id") String streamMsgId,
        /** 消息序号，用于去重 */
        @JsonProperty("msg_seq") Integer msgSeq,
        /** 是否召回消息；true 时不校验 msg_id/event_id 有效期 */
        @JsonProperty("is_wakeup") Boolean isWakeup,
        /** 自动建议；仅 input_state=20 的结束消息可携带 */
        @JsonProperty("suggest_prompt") List<SuggestPrompt> suggestPrompt
) {
    /**
     * 兼容 1.1.x 的 10 参数构造器（不含 {@code suggest_prompt}）。
     */
    public StreamMessage(String inputMode, Integer inputState, Integer index, String contentType,
                         String contentRaw, String eventId, String msgId, String streamMsgId,
                         Integer msgSeq, Boolean isWakeup) {
        this(inputMode, inputState, index, contentType, contentRaw, eventId, msgId,
                streamMsgId, msgSeq, isWakeup, null);
    }

    /** input_state=1 生成中 */
    public static final int STATE_GENERATING = 1;
    /** input_state=10 生成结束（独立于 input_mode，append/replace 都可用） */
    public static final int STATE_FINISHED = 10;
    /** input_state=11 自动建议生成中 */
    public static final int STATE_SUGGESTIONS_GENERATING = 11;
    /** input_state=20 消息发送完成；只有此状态可携带自动建议 */
    public static final int STATE_COMPLETED = 20;

    /** input_mode=append：content_raw 为增量 */
    public static final String MODE_APPEND = "append";
    /** input_mode=replace：content_raw 为全量，须以已下发前缀开头 */
    public static final String MODE_REPLACE = "replace";
    /** content_type=text */
    public static final String CONTENT_TEXT = "text";
    /** content_type=markdown */
    public static final String CONTENT_MARKDOWN = "markdown";

    /**
     * 首片：state=1，index=0，replace 模式（此时全量就等于第一片）。
     *
     * @param contentRaw   正文
     * @param contentType  text 或 markdown
     * @param msgId        被动回复原消息 id
     * @param msgSeq       序号，null 视为 1
     * @return 流式消息
     */
    public static StreamMessage first(String contentRaw, String contentType, String msgId, Integer msgSeq) {
        return new StreamMessage(MODE_REPLACE, STATE_GENERATING, 0, contentType, contentRaw,
                null, msgId, null, msgSeq == null ? 1 : msgSeq, null);
    }

    /**
     * 续片：append 模式，content_raw 为<b>增量</b>。
     *
     * @param streamMsgId 流式消息 id
     * @param index       分片序号
     * @param contentRaw  本片增量正文
     * @param contentType text 或 markdown
     * @param msgId       被动回复原消息 id
     * @param msgSeq      序号
     * @return 流式消息
     */
    public static StreamMessage append(String streamMsgId, int index, String contentRaw,
                                       String contentType, String msgId, Integer msgSeq) {
        return new StreamMessage(MODE_APPEND, STATE_GENERATING, index, contentType, contentRaw,
                null, msgId, streamMsgId, msgSeq == null ? 1 : msgSeq, null);
    }

    /**
     * 结束片（append 模式）：state=10，content_raw 为<b>最后一段增量</b>，允许为空串
     * （正文已经发完时用它收尾，空增量等价于「不再追加，直接结束」，不会清空已下发内容）。
     *
     * @param streamMsgId 流式消息 id
     * @param index       分片序号
     * @param contentRaw  最后一段增量，可为空串
     * @param contentType text 或 markdown
     * @param msgId       被动回复原消息 id
     * @param msgSeq      序号
     * @return 流式消息
     */
    public static StreamMessage finishAppend(String streamMsgId, int index, String contentRaw,
                                             String contentType, String msgId, Integer msgSeq) {
        return new StreamMessage(MODE_APPEND, STATE_FINISHED, index, contentType, contentRaw,
                null, msgId, streamMsgId, msgSeq == null ? 1 : msgSeq, null);
    }

    /**
     * 结束片（replace 模式）：state=10，content_raw 必须是<b>完整正文</b>，
     * 且以之前已下发的内容开头，否则平台按「修改了已下发前缀」拒绝/丢弃。
     * <p>
     * 单帧完成整条流（此前没发过任何分片、stream_msg_id 为空）时用它最直接；
     * 已经有 append 链路时请改用 {@link #finishAppend} 只补最后一段增量。
     *
     * @param streamMsgId 流式消息 id；单帧完成时可为 null
     * @param index       分片序号
     * @param contentRaw  完整正文（全量）
     * @param contentType text 或 markdown
     * @param msgId       被动回复原消息 id
     * @param msgSeq      序号
     * @return 流式消息
     */
    public static StreamMessage finishReplace(String streamMsgId, int index, String contentRaw,
                                              String contentType, String msgId, Integer msgSeq) {
        return new StreamMessage(MODE_REPLACE, STATE_FINISHED, index, contentType, contentRaw,
                null, msgId, streamMsgId, msgSeq == null ? 1 : msgSeq, null);
    }

    /**
     * 结束片：state=10，等同于 {@link #finishReplace}（content_raw 必须是完整正文）。
     * <p>
     * 兼容保留。历史实现在 append 链路上误用它只传最后一片，导致正文被整体覆盖；
     * 续接 append 链路请改用 {@link #finishAppend}。
     *
     * @param streamMsgId 流式消息 id
     * @param index       分片序号
     * @param contentRaw  完整正文（全量），不是增量
     * @param contentType text 或 markdown
     * @param msgId       被动回复原消息 id
     * @param msgSeq      序号
     * @return 流式消息
     */
    public static StreamMessage finish(String streamMsgId, int index, String contentRaw,
                                       String contentType, String msgId, Integer msgSeq) {
        return finishReplace(streamMsgId, index, contentRaw, contentType, msgId, msgSeq);
    }

    /**
     * 通用分片构造：按「是否首片 / 是否结束片」选出合法组合。
     * <ul>
     *   <li>无 stream_msg_id 且未结束 → replace 首片（index 固定 0）；</li>
     *   <li>无 stream_msg_id 且已结束 → replace 单帧完成（index 固定 0，本片即全量）；</li>
     *   <li>有 stream_msg_id 且未结束 → append 增量；</li>
     *   <li>有 stream_msg_id 且已结束 → append 结束片（content_raw 只放最后一段增量，可为空串）。</li>
     * </ul>
     *
     * @param streamMsgId 流式消息 id；首片传 null
     * @param index       分片序号
     * @param contentRaw  本片正文（append 为增量，replace 为全量）
     * @param contentType text 或 markdown
     * @param msgId       被动回复原消息 id
     * @param msgSeq      序号
     * @param finished    true 表示结束片（input_state=10）
     * @return 流式消息
     */
    public static StreamMessage chunk(String streamMsgId, int index, String contentRaw,
                                      String contentType, String msgId, Integer msgSeq, boolean finished) {
        if (streamMsgId == null || streamMsgId.isBlank()) {
            return finished
                    ? finishReplace(null, 0, contentRaw, contentType, msgId, msgSeq)
                    : first(contentRaw, contentType, msgId, msgSeq);
        }
        return finished
                ? finishAppend(streamMsgId, index, contentRaw, contentType, msgId, msgSeq)
                : append(streamMsgId, index, contentRaw, contentType, msgId, msgSeq);
    }

    /**
     * 改用 event_id 被动回复。
     *
     * @param eventId 事件信封 id
     * @return 新消息
     */
    public StreamMessage withEventId(String eventId) {
        return new StreamMessage(inputMode, inputState, index, contentType, contentRaw,
                eventId, null, streamMsgId, msgSeq, isWakeup, suggestPrompt);
    }

    /**
     * 结束消息并携带自动建议（{@code input_state=20}）。
     * <p>
     * 官方当前要求：需要发送自动建议时，正文发送完成后不能发送 {@code input_state=10}，
     * 而是发送带 {@code suggest_prompt} 的状态 20 消息。
     *
     * @param streamMsgId  流式消息 id
     * @param index        分片序号
     * @param contentRaw   本片正文；通常为空串
     * @param contentType  text 或 markdown
     * @param msgId        被动回复原消息 id
     * @param msgSeq       消息序号
     * @param suggestions  自动建议，最多 3 项
     * @return 流式消息
     */
    public static StreamMessage finishWithSuggestions(String streamMsgId, int index, String contentRaw,
                                                      String contentType, String msgId, Integer msgSeq,
                                                      List<SuggestPrompt> suggestions) {
        return new StreamMessage(MODE_APPEND, STATE_COMPLETED, index, contentType, contentRaw,
                null, msgId, streamMsgId, msgSeq == null ? 1 : msgSeq, null,
                SuggestPrompt.copyAndValidate(suggestions));
    }

    /**
     * 发送“自动建议生成中”状态（{@code input_state=11}）。
     *
     * @param streamMsgId 流式消息 id
     * @param index       分片序号
     * @param contentType text 或 markdown
     * @param msgId       被动回复原消息 id
     * @param msgSeq      消息序号
     * @return 流式消息
     */
    public static StreamMessage suggestionsGenerating(String streamMsgId, int index, String contentType,
                                                      String msgId, Integer msgSeq) {
        return new StreamMessage(MODE_APPEND, STATE_SUGGESTIONS_GENERATING, index, contentType,
                "", null, msgId, streamMsgId, msgSeq == null ? 1 : msgSeq, null, null);
    }

    /**
     * 在 {@code input_state=20} 消息上设置自动建议。
     *
     * @param suggestions 自动建议
     * @return 新消息
     */
    public StreamMessage withSuggestions(List<SuggestPrompt> suggestions) {
        if (!Integer.valueOf(STATE_COMPLETED).equals(inputState)) {
            throw new IllegalArgumentException("suggest_prompt 仅允许在 input_state=20 的消息中携带");
        }
        return new StreamMessage(inputMode, inputState, index, contentType, contentRaw,
                eventId, msgId, streamMsgId, msgSeq, isWakeup,
                SuggestPrompt.copyAndValidate(suggestions));
    }
}
