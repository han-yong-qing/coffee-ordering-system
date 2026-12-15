package com.coffee.ordering.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("sys_user")
public class Account {
    private Long id;
    private String openid;
    private String username;
    @TableField("password_hash") private String passwordHash;
    private String nickname;
    private String avatarUrl;
    private String role;
    private Integer status;
    public Long getId() { return id; }
    public void setId(Long value) { id = value; }
    public String getOpenid() { return openid; }
    public void setOpenid(String value) { openid = value; }
    public String getUsername() { return username; }
    public void setUsername(String value) { username = value; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String value) { passwordHash = value; }
    public String getNickname() { return nickname; }
    public void setNickname(String value) { nickname = value; }
    public String getAvatarUrl() { return avatarUrl; }
    public void setAvatarUrl(String value) { avatarUrl = value; }
    public String getRole() { return role; }
    public void setRole(String value) { role = value; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer value) { status = value; }
}
