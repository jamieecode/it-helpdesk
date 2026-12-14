package com.jaewan.helpdesk.request;

// openapi RequestType. 등록 화면에서 approvalRequired로 "관리자 승인 후 처리됩니다" 안내를 띄운다.
public record RequestTypeResponse(Long id, String code, String name, boolean approvalRequired) {

    public static RequestTypeResponse from(RequestType type) {
        return new RequestTypeResponse(type.getId(), type.getCode(), type.getName(), type.isApprovalRequired());
    }
}
