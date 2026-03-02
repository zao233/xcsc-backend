package com.atcdi.xcsc;

import com.atcdi.common.core.domain.entity.SysUser;

public enum FolderRoleEnum {

    SUPER_ADMIN("admin", "超级管理员"),
    STUDIO("studio", "新徽道创意工作室"),
    SUB_COMPANY("subcompany", "子公司通讯员");

    private final String roleKey;
    private final String desc;

    FolderRoleEnum(String roleKey, String desc) {
        this.roleKey = roleKey;
        this.desc = desc;
    }

    public String getRoleKey() {
        return roleKey;
    }

    public static FolderRoleEnum fromRoleKey(String roleKey) {
        for (FolderRoleEnum e : values()) {
            if (e.roleKey.equals(roleKey)) {
                return e;
            }
        }
        return null;
    }

    public static FolderRoleEnum getUserFolderRole(SysUser user) {
        if (user.getRoles() == null || user.getRoles().isEmpty()) {
            return null;
        }
        // 目前 一个用户一个主角色 todo
        String roleKey = user.getRoles().get(0).getRoleKey();
        return fromRoleKey(roleKey);
    }
}
