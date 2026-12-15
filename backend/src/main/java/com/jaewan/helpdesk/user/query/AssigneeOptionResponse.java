package com.jaewan.helpdesk.user.query;

import lombok.Getter;
import lombok.NoArgsConstructor;

// openapi AssigneeOption. inProgressCount = 배정됨·처리 중·보류 건수
@Getter
@NoArgsConstructor
public class AssigneeOptionResponse {

    private Long id;
    private String name;
    private int inProgressCount;
}
