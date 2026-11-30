package com.xuanji.qqbot.api;

import com.xuanji.qqbot.http.ApiCall;
import com.xuanji.qqbot.model.user.UserInfo;

/**
 * 用户信息接口。
 * <ul>
 *   <li>GET /v2/users/{user_openid}/info — 获取用户基本信息（10 QPS，需好友关系）</li>
 * </ul>
 */
public final class UserApi {
    /** 官方频控：10 QPS */
    public static final int QPS = 10;

    private final ApiCall api;

    /**
     * @param api 鉴权调用器
     */
    public UserApi(ApiCall api) {
        this.api = api;
    }

    /**
     * 获取用户基本信息。
     * <p>
     * 返回昵称、头像、union_openid 与「是否允许主动推送」。
     * 用户与机器人无好友关系时抛 {@code ApiException}，errCode=40184001。
     *
     * @param userOpenid 用户 OpenID
     * @return 用户信息
     */
    public UserInfo getUserInfo(String userOpenid) {
        if (userOpenid == null || userOpenid.isBlank()) {
            throw new IllegalArgumentException("userOpenid 不能为空");
        }
        return api.get("/v2/users/" + ApiCall.pathEncode(userOpenid) + "/info", UserInfo.class);
    }
}
