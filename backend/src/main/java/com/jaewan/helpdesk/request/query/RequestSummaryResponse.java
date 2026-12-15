package com.jaewan.helpdesk.request.query;

import com.jaewan.helpdesk.request.RequestStatus;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * openapi RequestSummary. MyBatis가 결과 컬럼을 필드에 채운다 (map-underscore-to-camel-case).
 * setter 없이 private 필드에 리플렉션으로 넣으므로, 응답 객체가 밖에서 바뀌지 않는다.
 */
@Getter
@NoArgsConstructor
public class RequestSummaryResponse {

    private Long id;
    private String typeName;
    private String title;
    private String departmentName;
    private String assigneeName;
    private RequestStatus status;
    private boolean overdue;
    private LocalDateTime createdAt;
    private LocalDate dueDate;
}
