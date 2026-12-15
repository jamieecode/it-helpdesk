package com.jaewan.helpdesk.request.query;

import com.jaewan.helpdesk.request.RequestStatus;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 상태별 건수 한 줄 (GROUP BY status)
@Getter
@NoArgsConstructor
public class StatusCount {

    private RequestStatus status;
    private long count;
}
