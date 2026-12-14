package com.jaewan.helpdesk.request;

import com.jaewan.helpdesk.auth.LoginUser;
import com.jaewan.helpdesk.common.BusinessException;
import com.jaewan.helpdesk.common.ErrorCode;
import com.jaewan.helpdesk.user.User;
import com.jaewan.helpdesk.user.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.BiConsumer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 요청 쓰기와 상세·이력 조회.
 * 서비스는 조율만 한다: 요청 단위 권한 확인(RequestAccess) → 엔티티 메서드 호출 → 이력 저장을 한 트랜잭션에서.
 * 상태 규칙과 처리 시간 계산은 ServiceRequest에 있다. 역할 확인은 컨트롤러의 @PreAuthorize가 한다.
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

    // ===== 등록·조회 =====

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
        ServiceRequest request = findViewable(requestId, loginUser);
        return toDetail(request, loginUser);
    }

    public List<HistoryItemResponse> getHistory(Long requestId, LoginUser loginUser) {
        // 권한 확인에는 요청자·담당자 ID만 필요하다. 지연 로딩 프록시의 getId()는 SELECT를 하지 않으므로 findById로 충분하다.
        ServiceRequest request = requestRepository.findById(requestId)
            .orElseThrow(RequestService::requestNotFound);
        RequestAccess access = requireView(request, loginUser);

        boolean contentVisible = access.canViewContent();
        return historyRepository.findAllWithUsersByRequestId(requestId).stream()
            .map(history -> HistoryItemResponse.of(history, contentVisible))
            .toList();
    }

    // ===== 수정 =====

    @Transactional
    public RequestDetailResponse update(Long requestId, UpdateRequestBody body, LoginUser loginUser) {
        ServiceRequest request = findForChange(requestId, body.version(), loginUser, RequestAction.EDIT);

        // 희망 완료일은 바꿀 때만 '오늘 이후'를 검사한다. 이미 지난 희망 완료일을 그대로 두고 제목만 고치는 것은 허용
        if (!body.dueDate().equals(request.getDueDate()) && body.dueDate().isBefore(LocalDate.now(clock))) {
            throw BusinessException.invalidField("dueDate", "희망 완료일은 오늘 또는 그 이후 날짜여야 합니다.");
        }

        RequestStatus fromStatus = request.getStatus();
        List<String> changed = request.update(body.title(), body.content(), body.dueDate());
        // 바뀐 것이 없으면 엔티티가 dirty가 아니므로 version도 그대로고, 이력도 남기지 않는다.
        if (!changed.isEmpty()) {
            historyRepository.save(RequestHistory.record(
                request, EventType.UPDATED, fromStatus, String.join(", ", changed), actorOf(loginUser)));
        }
        return flushAndDetail(request, loginUser);
    }

    // ===== 상태 변경 =====

    @Transactional
    public RequestDetailResponse approve(Long requestId, Long version, LoginUser loginUser) {
        return changeStatus(requestId, version, loginUser, RequestAction.APPROVE, EventType.APPROVED, null,
            (request, now) -> request.approve());
    }

    @Transactional
    public RequestDetailResponse reject(Long requestId, VersionWithTextBody body, LoginUser loginUser) {
        return changeStatus(requestId, body.version(), loginUser, RequestAction.REJECT, EventType.REJECTED, body.text(),
            (request, now) -> request.reject(body.text()));
    }

    @Transactional
    public RequestDetailResponse start(Long requestId, Long version, LoginUser loginUser) {
        return changeStatus(requestId, version, loginUser, RequestAction.START, EventType.STARTED, null,
            ServiceRequest::start);
    }

    @Transactional
    public RequestDetailResponse hold(Long requestId, VersionWithTextBody body, LoginUser loginUser) {
        return changeStatus(requestId, body.version(), loginUser, RequestAction.HOLD, EventType.HELD, body.text(),
            (request, now) -> request.hold(body.text(), now));
    }

    @Transactional
    public RequestDetailResponse resume(Long requestId, Long version, LoginUser loginUser) {
        return changeStatus(requestId, version, loginUser, RequestAction.RESUME, EventType.RESUMED, null,
            ServiceRequest::resume);
    }

    @Transactional
    public RequestDetailResponse complete(Long requestId, VersionWithTextBody body, LoginUser loginUser) {
        // 처리 결과는 요청 테이블이 아니라 COMPLETED 이력의 content에 남는다.
        return changeStatus(requestId, body.version(), loginUser, RequestAction.COMPLETE, EventType.COMPLETED,
            body.text(), (request, now) -> request.complete(body.text(), now));
    }

    @Transactional
    public RequestDetailResponse reopen(Long requestId, VersionWithTextBody body, LoginUser loginUser) {
        return changeStatus(requestId, body.version(), loginUser, RequestAction.REOPEN, EventType.REOPENED,
            body.text(), (request, now) -> request.reopen(body.text(), now));
    }

    @Transactional
    public RequestDetailResponse cancel(Long requestId, Long version, LoginUser loginUser) {
        return changeStatus(requestId, version, loginUser, RequestAction.CANCEL, EventType.CANCELED, null,
            (request, now) -> request.cancel());
    }

    // 최초 배정과 재배정. 배정 이력은 이전·이후 담당자를 남기므로 recordAssignment로 따로 만든다.
    @Transactional
    public RequestDetailResponse assign(Long requestId, AssignBody body, LoginUser loginUser) {
        ServiceRequest request = findForChange(requestId, body.version(), loginUser, RequestAction.ASSIGN);
        User newAssignee = userRepository.findById(body.assigneeId())
            .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_ASSIGNEE));

        RequestStatus fromStatus = request.getStatus();
        User fromAssignee = request.getAssignee();
        request.assign(newAssignee); // 비활성·담당자 아님이면 400 INVALID_ASSIGNEE, 상태가 안 맞으면 409

        historyRepository.save(RequestHistory.recordAssignment(request, fromStatus, fromAssignee, actorOf(loginUser)));
        return flushAndDetail(request, loginUser);
    }

    /**
     * 상태 변경 공통 흐름: 검사 → 엔티티 전이 메서드 → 이력 저장 → 변경 후 상세 응답.
     * '지금'은 한 번만 구해 엔티티의 처리 시간 계산에 넘긴다.
     */
    private RequestDetailResponse changeStatus(
        Long requestId,
        Long version,
        LoginUser loginUser,
        RequestAction action,
        EventType eventType,
        String content,
        BiConsumer<ServiceRequest, LocalDateTime> transition
    ) {
        ServiceRequest request = findForChange(requestId, version, loginUser, action);

        RequestStatus fromStatus = request.getStatus();
        transition.accept(request, LocalDateTime.now(clock));

        historyRepository.save(RequestHistory.record(request, eventType, fromStatus, content, actorOf(loginUser)));
        return flushAndDetail(request, loginUser);
    }

    /**
     * 변경 전 검사. 순서가 의미 있다.
     * 1) 볼 수 없는 요청이면 404·403: version 비교보다 먼저 해야 남의 요청의 version을 떠볼 수 없다.
     * 2) version이 다르면 409 VERSION_CONFLICT: 화면을 연 뒤 재배정된 담당자가 버튼을 누른 경우처럼,
     *    "권한 없음"보다 "다른 사용자가 먼저 변경했습니다. 새로고침해 주세요"가 맞는 안내다.
     * 3) 이 동작을 할 사람이 아니면 403.
     * 상태 검사(409 INVALID_STATUS_TRANSITION)는 이후 엔티티 메서드가 한다.
     */
    private ServiceRequest findForChange(Long requestId, Long version, LoginUser loginUser, RequestAction action) {
        ServiceRequest request = findViewable(requestId, loginUser);
        // JPA의 @Version은 커밋 시점에 DB 값과 비교할 뿐, 클라이언트가 본 버전은 모른다. 그래서 직접 비교한다.
        if (!request.getVersion().equals(version)) {
            throw new BusinessException(ErrorCode.VERSION_CONFLICT);
        }
        if (!RequestAccess.of(request, loginUser.getId(), loginUser.getRole()).isActor(action)) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return request;
    }

    // ===== 공통 =====

    private ServiceRequest findViewable(Long requestId, LoginUser loginUser) {
        ServiceRequest request = requestRepository.findDetailById(requestId)
            .orElseThrow(RequestService::requestNotFound);
        requireView(request, loginUser);
        return request;
    }

    // 주소의 번호만 바꿔 남의 요청을 여는 경우 403
    private static RequestAccess requireView(ServiceRequest request, LoginUser loginUser) {
        RequestAccess access = RequestAccess.of(request, loginUser.getId(), loginUser.getRole());
        if (!access.canView()) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        return access;
    }

    // 이력의 처리자는 FK만 필요하므로 SELECT 없는 참조(프록시)로 충분하다.
    private User actorOf(LoginUser loginUser) {
        return userRepository.getReferenceById(loginUser.getId());
    }

    // flush해야 UPDATE가 실행되고 @Version이 올라간다. 응답의 새 version으로 클라이언트가 다음 변경을 보낸다.
    // 이 시점에 다른 트랜잭션이 먼저 바꿨다면 ObjectOptimisticLockingFailureException → 409 VERSION_CONFLICT
    private RequestDetailResponse flushAndDetail(ServiceRequest request, LoginUser loginUser) {
        requestRepository.flush();
        return toDetail(request, loginUser);
    }

    private RequestDetailResponse toDetail(ServiceRequest request, LoginUser loginUser) {
        RequestAccess access = RequestAccess.of(request, loginUser.getId(), loginUser.getRole());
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

    private static BusinessException requestNotFound() {
        return new BusinessException(ErrorCode.NOT_FOUND, "요청을 찾을 수 없습니다.");
    }
}
