package com.jaewan.helpdesk.request;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

// 기준 정보. 업무 규칙이 없는 단순 조회라서 서비스 없이 리포지토리를 바로 쓴다.
@RestController
@RequiredArgsConstructor
public class RequestTypeController {

    private final RequestTypeRepository requestTypeRepository;

    @GetMapping("/api/request-types")
    public List<RequestTypeResponse> list() {
        return requestTypeRepository.findAllByOrderBySortOrderAscIdAsc().stream()
            .map(RequestTypeResponse::from)
            .toList();
    }
}
