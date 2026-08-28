package com.palatophil.module.coop.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class SessionJoinRequest {

    /** 分享 Token，用于无账号用户按昵称入会 */
    @NotBlank(message = "shareToken 不能为空")
    private String shareToken;

    /** 无账号入会时的昵称（已登录用户无需填） */
    private String nickname;
}
