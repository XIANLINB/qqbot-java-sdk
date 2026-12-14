package com.xuanji.qqbot.model.group;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * 群公告列表分页结果。GET /v2/groups/{group_openid}/announces
 * <p>
 * announces 为「公告 + 入群须知」合并列表，按时间倒序；入群须知仅在首页出现且排在最前。
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GroupAnnouncementPage(
        /** 公告与入群须知合并列表 */
        @JsonProperty("announces") List<GroupAnnouncement> announces,
        /** 下一页游标，空表示没有更多 */
        @JsonProperty("next_cursor") String nextCursor
) {
    public GroupAnnouncementPage {
        announces = announces == null ? List.of() : List.copyOf(announces);
    }

    /**
     * @return 是否还有下一页
     */
    public boolean hasMore() {
        return nextCursor != null && !nextCursor.isBlank();
    }
}
