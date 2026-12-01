package com.jaewan.helpdesk.request;

import com.jaewan.helpdesk.common.BaseTimeEntity;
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
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

// 처리 이력. 추가만 하고 수정·삭제하지 않으므로 setter와 변경 메서드가 없다.
@Entity
@Table(name = "request_history")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RequestHistory extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", nullable = false, updatable = false)
    private ServiceRequest request;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "event_type", nullable = false, length = 30, updatable = false)
    private EventType eventType;

    // 등록(CREATED)만 NULL
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "from_status", length = 20, updatable = false)
    private RequestStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "to_status", nullable = false, length = 20, updatable = false)
    private RequestStatus toStatus;

    // 배정 이벤트에만 채운다. from이 NULL이면 최초 배정
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "from_assignee_id", updatable = false)
    private User fromAssignee;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "to_assignee_id", updatable = false)
    private User toAssignee;

    // 사유, 처리 결과, 또는 수정된 항목명
    @Column(name = "content", length = 1000, updatable = false)
    private String content;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "actor_id", nullable = false, updatable = false)
    private User actor;

    /**
     * 엔티티 상태 전이 메서드를 호출한 "뒤에" 부른다.
     * 이후 상태(toStatus)는 요청의 현재 상태에서 읽고, 이전 상태는 서비스가 호출 전에 저장해 둔 값을 받는다.
     */
    public static RequestHistory record(
        ServiceRequest request,
        EventType eventType,
        RequestStatus fromStatus,
        String content,
        User actor
    ) {
        Objects.requireNonNull(request, "요청은 필수입니다.");
        Objects.requireNonNull(eventType, "이벤트 종류는 필수입니다.");
        Objects.requireNonNull(actor, "처리자는 필수입니다.");
        if (eventType == EventType.ASSIGNED) {
            throw new IllegalArgumentException("배정 이력은 recordAssignment()로 남깁니다.");
        }
        if ((fromStatus == null) != (eventType == EventType.CREATED)) {
            throw new IllegalArgumentException("이전 상태는 등록 이력에서만 비어 있어야 합니다.");
        }

        RequestHistory history = new RequestHistory();
        history.request = request;
        history.eventType = eventType;
        history.fromStatus = fromStatus;
        history.toStatus = request.getStatus();
        history.content = content;
        history.actor = actor;
        return history;
    }

    // 최초 배정과 재배정. 이후 담당자는 요청의 현재 담당자에서 읽는다.
    public static RequestHistory recordAssignment(
        ServiceRequest request,
        RequestStatus fromStatus,
        User fromAssignee,
        User actor
    ) {
        Objects.requireNonNull(request, "요청은 필수입니다.");
        Objects.requireNonNull(fromStatus, "이전 상태는 필수입니다.");
        Objects.requireNonNull(actor, "처리자는 필수입니다.");

        RequestHistory history = new RequestHistory();
        history.request = request;
        history.eventType = EventType.ASSIGNED;
        history.fromStatus = fromStatus;
        history.toStatus = request.getStatus();
        history.fromAssignee = fromAssignee;
        history.toAssignee = Objects.requireNonNull(request.getAssignee(), "배정된 담당자가 없습니다.");
        history.actor = actor;
        return history;
    }
}
