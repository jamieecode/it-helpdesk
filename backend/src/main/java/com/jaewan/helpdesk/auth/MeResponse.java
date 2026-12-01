package com.jaewan.helpdesk.auth;

import com.jaewan.helpdesk.user.Role;

public record MeResponse(Long id, String name, Role role, String departmentName) {

    public static MeResponse from(LoginUser user) {
        return new MeResponse(user.getId(), user.getName(), user.getRole(), user.getDepartmentName());
    }
}
