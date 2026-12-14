package com.jaewan.helpdesk.request;

// 상세 화면에 보여줄 버튼 (openapi의 Action). 서버가 상태·역할·본인 여부로 계산해 내려준다.
public enum RequestAction {
    EDIT,
    CANCEL,
    REOPEN,
    APPROVE,
    REJECT,
    ASSIGN,
    REASSIGN,
    START,
    HOLD,
    RESUME,
    COMPLETE
}
