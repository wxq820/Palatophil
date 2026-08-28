package com.palatophil.module.coop.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("coop_session_member")
public class CoopSessionMember {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long sessionId;
    private Long userId;
    private String nickname;
    private String avatar;
    /** OWNER / MEMBER */
    private String role;
    private LocalDateTime joinedAt;
    private LocalDateTime leftAt;
    @TableLogic
    private Integer deleted;
}
