package com.jaewan.helpdesk.request;

import com.jaewan.helpdesk.auth.LoginUser;
import com.jaewan.helpdesk.common.IdResponse;
import jakarta.validation.Valid;
import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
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
}
