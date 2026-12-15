package com.jaewan.helpdesk.user;

import com.jaewan.helpdesk.request.RequestStatus;
import com.jaewan.helpdesk.user.query.AssigneeOptionResponse;
import com.jaewan.helpdesk.user.query.UserQueryMapper;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// 기준 정보. 업무 규칙이 없는 단순 조회라서 서비스 없이 매퍼를 바로 쓴다 (RequestTypeController와 같은 방식).
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserQueryMapper userQueryMapper;

    // 비활성(퇴사) 담당자는 빠진다. 배정 API도 비활성 담당자를 400 INVALID_ASSIGNEE로 막는다.
    @GetMapping("/assignees")
    @PreAuthorize("hasRole('ADMIN')")
    public List<AssigneeOptionResponse> assignees() {
        return userQueryMapper.findAssigneeOptions(Role.ASSIGNEE, RequestStatus.heldByAssigneeStatuses());
    }
}
