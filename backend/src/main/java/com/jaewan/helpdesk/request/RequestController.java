package com.jaewan.helpdesk.request;

import com.jaewan.helpdesk.auth.LoginUser;
import com.jaewan.helpdesk.common.IdResponse;
import com.jaewan.helpdesk.common.PageResponse;
import com.jaewan.helpdesk.request.query.RequestQueryService;
import com.jaewan.helpdesk.request.query.RequestSearchCondition;
import com.jaewan.helpdesk.request.query.RequestSummaryResponse;
import com.jaewan.helpdesk.request.query.TabCountsResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

// 역할 확인(openapi x-roles)은 @PreAuthorize, 요청 단위 확인(x-owner)은 서비스에서 한다.
@RestController
@RequestMapping("/api/requests")
@RequiredArgsConstructor
public class RequestController {

    private final RequestService requestService;
    private final RequestQueryService requestQueryService;

    // 탭별 역할 확인(MY는 요청자만 등)은 서비스에서 한다. 탭이 파라미터라서 @PreAuthorize로는 표현하기 어렵다.
    @GetMapping
    public PageResponse<RequestSummaryResponse> list(
        @Valid @ModelAttribute RequestSearchCondition condition,
        @AuthenticationPrincipal LoginUser loginUser
    ) {
        return requestQueryService.search(condition, loginUser);
    }

    @GetMapping("/tab-counts")
    @PreAuthorize("hasRole('ADMIN')")
    public TabCountsResponse tabCounts() {
        return requestQueryService.countWaitingTabs();
    }

    @PostMapping
    @PreAuthorize("hasRole('REQUESTER')")
    public ResponseEntity<IdResponse> create(
        @Valid @RequestBody CreateRequestBody body,
        @AuthenticationPrincipal LoginUser loginUser
    ) {
        Long id = requestService.create(body, loginUser);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
            .path("/{id}")
            .buildAndExpand(id)
            .toUri();
        return ResponseEntity.created(location).body(new IdResponse(id));
    }

    // 세 역할 모두 호출할 수 있다. 요청자는 본인 요청만 (서비스에서 확인)
    @GetMapping("/{requestId}")
    public RequestDetailResponse get(
        @PathVariable Long requestId,
        @AuthenticationPrincipal LoginUser loginUser
    ) {
        return requestService.getDetail(requestId, loginUser);
    }

    @PutMapping("/{requestId}")
    @PreAuthorize("hasRole('REQUESTER')")
    public RequestDetailResponse update(
        @PathVariable Long requestId,
        @Valid @RequestBody UpdateRequestBody body,
        @AuthenticationPrincipal LoginUser loginUser
    ) {
        return requestService.update(requestId, body, loginUser);
    }

    @GetMapping("/{requestId}/history")
    public List<HistoryItemResponse> history(
        @PathVariable Long requestId,
        @AuthenticationPrincipal LoginUser loginUser
    ) {
        return requestService.getHistory(requestId, loginUser);
    }

    // ===== 상태 변경: 모두 변경 후 상세(새 version 포함)를 돌려준다 =====

    @PostMapping("/{requestId}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public RequestDetailResponse approve(
        @PathVariable Long requestId,
        @Valid @RequestBody VersionBody body,
        @AuthenticationPrincipal LoginUser loginUser
    ) {
        return requestService.approve(requestId, body.version(), loginUser);
    }

    @PostMapping("/{requestId}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public RequestDetailResponse reject(
        @PathVariable Long requestId,
        @Valid @RequestBody VersionWithTextBody body,
        @AuthenticationPrincipal LoginUser loginUser
    ) {
        return requestService.reject(requestId, body, loginUser);
    }

    @PostMapping("/{requestId}/assign")
    @PreAuthorize("hasRole('ADMIN')")
    public RequestDetailResponse assign(
        @PathVariable Long requestId,
        @Valid @RequestBody AssignBody body,
        @AuthenticationPrincipal LoginUser loginUser
    ) {
        return requestService.assign(requestId, body, loginUser);
    }

    @PostMapping("/{requestId}/start")
    @PreAuthorize("hasRole('ASSIGNEE')")
    public RequestDetailResponse start(
        @PathVariable Long requestId,
        @Valid @RequestBody VersionBody body,
        @AuthenticationPrincipal LoginUser loginUser
    ) {
        return requestService.start(requestId, body.version(), loginUser);
    }

    @PostMapping("/{requestId}/hold")
    @PreAuthorize("hasRole('ASSIGNEE')")
    public RequestDetailResponse hold(
        @PathVariable Long requestId,
        @Valid @RequestBody VersionWithTextBody body,
        @AuthenticationPrincipal LoginUser loginUser
    ) {
        return requestService.hold(requestId, body, loginUser);
    }

    @PostMapping("/{requestId}/resume")
    @PreAuthorize("hasRole('ASSIGNEE')")
    public RequestDetailResponse resume(
        @PathVariable Long requestId,
        @Valid @RequestBody VersionBody body,
        @AuthenticationPrincipal LoginUser loginUser
    ) {
        return requestService.resume(requestId, body.version(), loginUser);
    }

    @PostMapping("/{requestId}/complete")
    @PreAuthorize("hasRole('ASSIGNEE')")
    public RequestDetailResponse complete(
        @PathVariable Long requestId,
        @Valid @RequestBody VersionWithTextBody body,
        @AuthenticationPrincipal LoginUser loginUser
    ) {
        return requestService.complete(requestId, body, loginUser);
    }

    @PostMapping("/{requestId}/reopen")
    @PreAuthorize("hasRole('REQUESTER')")
    public RequestDetailResponse reopen(
        @PathVariable Long requestId,
        @Valid @RequestBody VersionWithTextBody body,
        @AuthenticationPrincipal LoginUser loginUser
    ) {
        return requestService.reopen(requestId, body, loginUser);
    }

    @PostMapping("/{requestId}/cancel")
    @PreAuthorize("hasRole('REQUESTER')")
    public RequestDetailResponse cancel(
        @PathVariable Long requestId,
        @Valid @RequestBody VersionBody body,
        @AuthenticationPrincipal LoginUser loginUser
    ) {
        return requestService.cancel(requestId, body.version(), loginUser);
    }
}
