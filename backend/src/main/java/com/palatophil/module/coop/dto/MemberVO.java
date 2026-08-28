package com.palatophil.module.coop.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class MemberVO {

    private Long id;
    private Long userId;
    private String nickname;
    private String avatar;
    /** OWNER / MEMBER */
    private String role;
    private String joinedAt;
}
