
package com.jaewan.helpdesk.request;

import com.jaewan.helpdesk.common.BaseEntity;
import com.jaewan.helpdesk.common.BusinessException;
import com.jaewan.helpdesk.common.ErrorCode;
import com.jaewan.helpdesk.user.Department;
import com.jaewan.helpdesk.user.Role;
import com.jaewan.helpdesk.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "service_request")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ServiceRequest extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "type_id", nullable = false)
    private RequestType type;

    @Column(name = "approval_required", nullable = false)
    private boolean approvalRequired;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requester_id", nullable = false)
    private User requester;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "department_id", nullable = false)
    private Department department;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assignee_id")
    private User assignee;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private RequestStatus status;

    @Column(name = "segment_started_at")
    private LocalDateTime segmentStartedAt;

    @Column(name = "processing_minutes", nullable = false)
    private int processingMinutes;

    @Column(name = "last_completed_at")
    private LocalDateTime lastCompletedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    // 요청 생성
    public static ServiceRequest create(
        RequestType type,
        User requester,
        String title,
        String content,
        LocalDate dueDate
    ) {
        Objects.requireNonNull(type, "요청 유형은 필수입니다.");
        Objects.requireNonNull(requester, "요청자는 필수입니다.");
        Objects.requireNonNull(dueDate, "희망 완료일은 필수입니다.");

        Department department = Objects.requireNonNull(
            requester.getDepartment(),
            "요청자의 부서는 필수입니다."
        );

        requireText(title, "제목");
        requireText(content, "내용");

        ServiceRequest request = new ServiceRequest();

        request.type = type;
        request.requester = requester;
        request.department = department;
        request.approvalRequired = type.isApprovalRequired();
        request.title = title;
        request.content = content;
        request.dueDate = dueDate;
        request.status = type.isApprovalRequired()
            ? RequestStatus.PENDING_APPROVAL
            : RequestStatus.RECEIVED;
        request.processingMinutes = 0;

        return request;
    }

    // ===== 상태 조건 =====
    // 상태만 보는 조건이다. "누가" 할 수 있는지는 RequestAccess가 본다.
    // 전이 메서드와 상세 화면의 버튼 계산(RequestAccess.availableActions)이 같은 메서드를 써서 둘이 어긋나지 않는다.

    // 승인 필요 요청은 승인 대기에서만, 나머지는 승인 대기·접수 대기에서만 수정 (테이블 설계 UPDATED)
    public boolean canEdit() {
        return approvalRequired
            ? statusIn(RequestStatus.PENDING_APPROVAL)
            : statusIn(RequestStatus.PENDING_APPROVAL, RequestStatus.RECEIVED);
    }

    public boolean canApprove() {
        return statusIn(RequestStatus.PENDING_APPROVAL);
    }

    public boolean canReject() {
        return statusIn(RequestStatus.PENDING_APPROVAL, RequestStatus.RECEIVED);
    }

    public boolean canAssign() {
        return statusIn(RequestStatus.RECEIVED);
    }

    public boolean canReassign() {
        return statusIn(RequestStatus.ASSIGNED, RequestStatus.IN_PROGRESS, RequestStatus.ON_HOLD);
    }

    public boolean canStart() {
        return statusIn(RequestStatus.ASSIGNED);
    }

    public boolean canHold() {
        return statusIn(RequestStatus.IN_PROGRESS);
    }

    public boolean canResume() {
        return statusIn(RequestStatus.ON_HOLD);
    }

    public boolean canComplete() {
        return statusIn(RequestStatus.IN_PROGRESS);
    }

    public boolean canReopen(LocalDateTime now) {
        return statusIn(RequestStatus.COMPLETED) && isWithinReopenWindow(now);
    }

    public boolean canCancel() {
        return statusIn(RequestStatus.PENDING_APPROVAL, RequestStatus.RECEIVED, RequestStatus.ASSIGNED);
    }

    // 댓글: 취소·반려 건과 최종 완료 7일이 지난 완료 건은 닫힘. 재요청 기한과 같은 기준을 쓴다.
    public boolean isCommentOpen(LocalDateTime now) {
        return switch (status) {
            case CANCELED, REJECTED -> false;
            case COMPLETED -> isWithinReopenWindow(now);
            default -> true;
        };
    }

    // 지연: 미완료인데 희망 완료일이 오늘보다 이전. 오늘이 희망 완료일이면 아직 지연이 아니다.
    public boolean isOverdue(LocalDate today) {
        Objects.requireNonNull(today, "오늘 날짜는 필수입니다.");
        return status.isOpen() && dueDate.isBefore(today);
    }

    // ===== 수정 =====

    /**
     * 제목·내용·희망 완료일 수정 (유형은 바꿀 수 없다). 상태는 그대로.
     * 바뀐 항목명을 돌려준다. 이력 content에 "제목, 내용"처럼 남기고, 비어 있으면 이력을 남기지 않는다.
     */
    public List<String> update(String title, String content, LocalDate dueDate) {
        requireAllowed(canEdit());
        requireText(title, "제목");
        requireText(content, "내용");
        Objects.requireNonNull(dueDate, "희망 완료일은 필수입니다.");

        List<String> changed = new ArrayList<>();
        if (!this.title.equals(title)) {
            this.title = title;
            changed.add("제목");
        }
        if (!this.content.equals(content)) {
            this.content = content;
            changed.add("내용");
        }
        if (!this.dueDate.equals(dueDate)) {
            this.dueDate = dueDate;
            changed.add("희망 완료일");
        }
        return List.copyOf(changed);
    }

    // ===== 상태 전이 =====

    // 승인 대기 -> 접수 대기
    public void approve() {
        requireAllowed(canApprove());

        this.status = RequestStatus.RECEIVED;
    }

    // 승인 대기 / 접수 대기 -> 반려
    public void reject(String reason) {
        requireAllowed(canReject());
        requireText(reason, "반려 사유");

        this.status = RequestStatus.REJECTED;
    }

    // 최초 배정 또는 재배정
    public void assign(User assignee) {
        requireAllowed(canAssign() || canReassign());

        Objects.requireNonNull(assignee, "담당자는 필수입니다.");

        if (!assignee.isEnabled() || assignee.getRole() != Role.ASSIGNEE) {
            throw new BusinessException(ErrorCode.INVALID_ASSIGNEE);
        }

        this.assignee = assignee;

        // 최초 배정일 때만 상태 변경
        if (this.status == RequestStatus.RECEIVED) {
            this.status = RequestStatus.ASSIGNED;
        }
    }

    // 배정됨 -> 처리 중
    public void start(LocalDateTime now) {
        requireAllowed(canStart());
        Objects.requireNonNull(now, "시작 시각은 필수입니다.");

        this.status = RequestStatus.IN_PROGRESS;
        this.segmentStartedAt = now;
    }

    // 처리 중 -> 보류
    public void hold(String reason, LocalDateTime now) {
        requireAllowed(canHold());
        requireText(reason, "보류 사유");

        accumulateProcessingTime(now);

        this.status = RequestStatus.ON_HOLD;
        this.segmentStartedAt = null;
    }

    // 보류 -> 처리 중
    public void resume(LocalDateTime now) {
        requireAllowed(canResume());
        Objects.requireNonNull(now, "재개 시각은 필수입니다.");

        this.status = RequestStatus.IN_PROGRESS;
        this.segmentStartedAt = now;
    }

    // 처리 중 -> 완료
    public void complete(String result, LocalDateTime now) {
        requireAllowed(canComplete());
        requireText(result, "처리 결과");

        accumulateProcessingTime(now);

        this.status = RequestStatus.COMPLETED;
        this.segmentStartedAt = null;
        this.lastCompletedAt = now;
    }

    // 완료 -> 처리 중 (완료 후 7일 이내)
    public void reopen(String reason, LocalDateTime now) {
        // 상태 오류와 기한 초과를 다른 메시지로 알려 주려고 canReopen()을 둘로 나눠 검사한다.
        requireAllowed(statusIn(RequestStatus.COMPLETED));
        requireText(reason, "재요청 사유");
        Objects.requireNonNull(now, "재요청 시각은 필수입니다.");

        if (!isWithinReopenWindow(now)) {
            throw new BusinessException(
                ErrorCode.INVALID_STATUS_TRANSITION,
                "완료 후 7일 이내에만 재요청할 수 있습니다."
            );
        }

        this.status = RequestStatus.IN_PROGRESS;
        this.segmentStartedAt = now;

        // processingMinutes와 lastCompletedAt은 유지
    }

    // 승인 대기 / 접수 대기 / 배정됨 -> 취소
    public void cancel() {
        requireAllowed(canCancel());

        this.status = RequestStatus.CANCELED;
    }

    private boolean statusIn(RequestStatus... allowedStatuses) {
        for (RequestStatus allowedStatus : allowedStatuses) {
            if (this.status == allowedStatus) {
                return true;
            }
        }
        return false;
    }

    // 최종 완료 시각부터 정확히 7일째까지 포함
    private boolean isWithinReopenWindow(LocalDateTime now) {
        Objects.requireNonNull(now, "현재 시각은 필수입니다.");
        return lastCompletedAt != null
            && !now.isBefore(lastCompletedAt)
            && !now.isAfter(lastCompletedAt.plusDays(7));
    }

    // 허용되지 않은 상태면 409 INVALID_STATUS_TRANSITION
    private void requireAllowed(boolean allowed) {
        if (!allowed) {
            throw new BusinessException(
                ErrorCode.INVALID_STATUS_TRANSITION,
                "현재 상태(" + this.status.getDisplayName() + ")에서는 할 수 없는 작업입니다."
            );
        }
    }

    // 필수 문자열 검증
    private static void requireText(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(
                fieldName + "은(는) 필수입니다."
            );
        }
    }

    // 현재 처리 구간의 시간을 분 단위로 누적
    private void accumulateProcessingTime(LocalDateTime now) {
        Objects.requireNonNull(now, "처리 종료 시각은 필수입니다.");

        if (segmentStartedAt == null) {
            throw new IllegalStateException(
                "처리 시작 시간이 없습니다."
            );
        }

        if (now.isBefore(segmentStartedAt)) {
            throw new IllegalArgumentException(
                "처리 종료 시각은 시작 시각보다 빠를 수 없습니다."
            );
        }

        long elapsedMinutes = Duration.between(
            segmentStartedAt,
            now
        ).toMinutes();

        this.processingMinutes = Math.addExact(
            this.processingMinutes,
            Math.toIntExact(elapsedMinutes)
        );
    }
}
