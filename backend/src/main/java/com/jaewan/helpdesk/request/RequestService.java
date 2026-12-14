package com.jaewan.helpdesk.request;

import com.jaewan.helpdesk.auth.LoginUser;
import com.jaewan.helpdesk.common.BusinessException;
import com.jaewan.helpdesk.common.ErrorCode;
import com.jaewan.helpdesk.user.User;
import com.jaewan.helpdesk.user.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 요청 쓰기와 상세 조회.
 * 서비스는 조율만 한다: 요청 단위 권한 확인(RequestAccess) → 엔티티 메서드 호출 → 이력 저장을 한 트랜잭션에서.
 * 상태 규칙은 ServiceRequest에 있다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RequestService {

    private final ServiceRequestRepository requestRepository;
    private final RequestHistoryRepository historyRepository;
    private final RequestTypeRepository typeRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    // 역할(REQUESTER) 확인은 컨트롤러의 @PreAuthorize가 한다.
    @Transactional
    public Long create(CreateRequestBody body, LoginUser loginUser) {
        LocalDate today = LocalDate.now(clock);
        if (body.dueDate().isBefore(today)) {
            throw BusinessException.invalidField("dueDate", "희망 완료일은 오늘 또는 그 이후 날짜여야 합니다.");
        }
        RequestType type = typeRepository.findById(body.typeId())
            .orElseThrow(() -> BusinessException.invalidField("typeId", "없는 요청 유형입니다."));
        // 세션의 LoginUser는 엔티티가 아니므로 다시 읽는다. 등록 시점의 부서도 여기서 정해진다.
        User requester = userRepository.findById(loginUser.getId())
            .orElseThrow(() -> new IllegalStateException("로그인 사용자를 찾을 수 없습니다. id=" + loginUser.getId()));

        ServiceRequest request = requestRepository.save(
            ServiceRequest.create(type, requester, body.title(), body.content(), body.dueDate()));
        historyRepository.save(RequestHistory.record(request, EventType.CREATED, null, null, requester));
        return request.getId();
    }

    public RequestDetailResponse getDetail(Long requestId, LoginUser loginUser) {
        ServiceRequest request = requestRepository.findDetailById(requestId)
            .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "요청을 찾을 수 없습니다."));

        RequestAccess access = RequestAccess.of(request, loginUser.getId(), loginUser.getRole());
        // 주소의 번호만 바꿔 남의 요청을 여는 경우
        if (!access.canView()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }

        // 볼 수 없는 사람에게는 처리 결과를 아예 읽지 않는다.
        String result = access.canViewContent() ? findLatestResult(request) : null;
        return RequestDetailResponse.of(request, access, result, LocalDateTime.now(clock));
    }

    private String findLatestResult(ServiceRequest request) {
        // 한 번도 완료된 적 없으면 COMPLETED 이력이 없으므로 조회하지 않는다.
        if (request.getLastCompletedAt() == null) {
            return null;
        }
        return historyRepository
            .findFirstByRequestIdAndEventTypeOrderByIdDesc(request.getId(), EventType.COMPLETED)
            .map(RequestHistory::getContent)
            .orElse(null);
    }
}
