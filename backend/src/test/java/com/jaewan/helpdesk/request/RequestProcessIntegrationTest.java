package com.jaewan.helpdesk.request;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jaewan.helpdesk.ApiTestClient;
import com.jaewan.helpdesk.TestcontainersConfiguration;
import com.jaewan.helpdesk.common.ClockConfig;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

// 상태 변경·수정·이력 API를 실제 MySQL(Testcontainers)과 V2 시드 계정으로 확인한다.
// 검사 순서: 열람 권한(404·403) → version(409 VERSION_CONFLICT) → 할 사람인가(403) → 상태(409 INVALID_STATUS_TRANSITION)
// 시드: kyomu1·student1 요청자, staff1(2, 이담당)·staff2(3, 최담당) 담당자, staff9(5) 비활성 담당자, admin
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RequestProcessIntegrationTest {

    private static final long PROGRAM_CHANGE = 1L;
    private static final long DATA_EXTRACT = 4L;
    private static final long STAFF1 = 2L;
    private static final long STAFF2 = 3L;

    @Autowired
    private MockMvc mockMvc;

    private ApiTestClient api;
    private MockHttpSession kyomu;
    private MockHttpSession admin;
    private MockHttpSession staff1;
    private MockHttpSession staff2;

    @BeforeEach
    void setUp() throws Exception {
        api = new ApiTestClient(mockMvc);
        kyomu = api.loginAs("kyomu1");
        admin = api.loginAs("admin");
        staff1 = api.loginAs("staff1");
        staff2 = api.loginAs("staff2");
    }

    @Test
    @DisplayName("전체 흐름: 배정 → 시작 → 보류 → 재개 → 완료 → 재요청. 응답마다 새 version, 이력은 최신순으로 7건")
    void fullLifecycle() throws Exception {
        long id = create(PROGRAM_CHANGE);

        long v = version(action(admin, id, "assign", assignJson(0, STAFF1))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ASSIGNED"))
            .andExpect(jsonPath("$.assignee.name").value("이담당"))
            .andExpect(jsonPath("$.version").value(1)));

        v = version(action(staff1, id, "start", versionJson(v))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
            .andExpect(jsonPath("$.availableActions", Matchers.contains("HOLD", "COMPLETE"))));

        v = version(action(staff1, id, "hold", textJson(v, "교무팀 회신 대기"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("ON_HOLD")));

        v = version(action(staff1, id, "resume", versionJson(v))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("IN_PROGRESS")));

        v = version(action(staff1, id, "complete", textJson(v, "조회 쿼리 수정 배포"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("COMPLETED"))
            .andExpect(jsonPath("$.result").value("조회 쿼리 수정 배포"))
            .andExpect(jsonPath("$.lastCompletedAt").isNotEmpty()));

        action(kyomu, id, "reopen", textJson(v, "같은 오류가 다시 납니다"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
            .andExpect(jsonPath("$.assignee.name").value("이담당"))
            // 재요청 후에도 최근 완료 결과는 그대로 보인다
            .andExpect(jsonPath("$.result").value("조회 쿼리 수정 배포"));

        mockMvc.perform(get("/api/requests/{id}/history", id).session(kyomu))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].eventType", Matchers.contains(
                "REOPENED", "COMPLETED", "RESUMED", "HELD", "STARTED", "ASSIGNED", "CREATED")))
            .andExpect(jsonPath("$[0].content").value("같은 오류가 다시 납니다"))
            .andExpect(jsonPath("$[0].actorName").value("박교무"))
            .andExpect(jsonPath("$[1].content").value("조회 쿼리 수정 배포"))
            .andExpect(jsonPath("$[1].actorName").value("이담당"))
            .andExpect(jsonPath("$[5].fromStatus").value("RECEIVED"))
            .andExpect(jsonPath("$[5].toStatus").value("ASSIGNED"))
            .andExpect(jsonPath("$[5].fromAssigneeName").value(Matchers.nullValue()))
            .andExpect(jsonPath("$[5].toAssigneeName").value("이담당"))
            .andExpect(jsonPath("$[5].actorName").value("김관리"))
            .andExpect(jsonPath("$[6].fromStatus").value(Matchers.nullValue()));
    }

    @Test
    @DisplayName("화면을 연 뒤 다른 사람이 먼저 바꿨으면 409 VERSION_CONFLICT")
    void staleVersion() throws Exception {
        long id = create(PROGRAM_CHANGE);
        action(admin, id, "assign", assignJson(0, STAFF1)).andExpect(status().isOk());

        // 요청자는 배정 전(version 0) 화면을 보고 취소를 누른다
        action(kyomu, id, "cancel", versionJson(0))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
    }

    @Test
    @DisplayName("재배정되기 전 화면에서 처리 시작을 누르면 403이 아니라 409 VERSION_CONFLICT, 최신 version이면 403")
    void reassignedAssigneeGetsVersionConflictFirst() throws Exception {
        long id = create(PROGRAM_CHANGE);
        long v = version(action(admin, id, "assign", assignJson(0, STAFF1)));
        long reassigned = version(action(admin, id, "assign", assignJson(v, STAFF2))
            .andExpect(jsonPath("$.status").value("ASSIGNED"))
            .andExpect(jsonPath("$.availableActions", Matchers.contains("REASSIGN"))));

        action(staff1, id, "start", versionJson(v))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));
        action(staff1, id, "start", versionJson(reassigned))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        action(staff2, id, "start", versionJson(reassigned))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/requests/{id}/history", id).session(admin))
            .andExpect(jsonPath("$[1].eventType").value("ASSIGNED"))
            .andExpect(jsonPath("$[1].fromStatus").value("ASSIGNED"))
            .andExpect(jsonPath("$[1].fromAssigneeName").value("이담당"))
            .andExpect(jsonPath("$[1].toAssigneeName").value("최담당"));
    }

    @Test
    @DisplayName("남의 요청은 version이 틀려도 409가 아니라 403 (version을 떠볼 수 없다)")
    void otherRequesterCannotProbeVersion() throws Exception {
        long id = create(PROGRAM_CHANGE);

        action(api.loginAs("student1"), id, "cancel", versionJson(99))
            .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/requests/{id}/history", id).session(api.loginAs("student1")))
            .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("처리 중에는 요청자가 취소할 수 없다 (409 INVALID_STATUS_TRANSITION)")
    void cannotCancelInProgress() throws Exception {
        long id = create(PROGRAM_CHANGE);
        long v = version(action(admin, id, "assign", assignJson(0, STAFF1)));
        v = version(action(staff1, id, "start", versionJson(v)));

        action(kyomu, id, "cancel", versionJson(v))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
    }

    @Test
    @DisplayName("관리자는 처리 시작을, 담당자는 승인을 할 수 없다 (역할 403)")
    void roleCheck() throws Exception {
        long id = create(DATA_EXTRACT);

        action(staff1, id, "approve", versionJson(0)).andExpect(status().isForbidden());
        action(kyomu, id, "approve", versionJson(0)).andExpect(status().isForbidden());

        long v = version(action(admin, id, "approve", versionJson(0)));
        v = version(action(admin, id, "assign", assignJson(v, STAFF1)));
        action(admin, id, "start", versionJson(v)).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("비활성 담당자·요청자·없는 사용자에게는 배정할 수 없다 (400 INVALID_ASSIGNEE)")
    void invalidAssignee() throws Exception {
        long id = create(PROGRAM_CHANGE);

        for (long assigneeId : new long[] {5L, 6L, 99_999L}) {
            action(admin, id, "assign", assignJson(0, assigneeId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ASSIGNEE"));
        }
    }

    @Test
    @DisplayName("반려·보류·완료·재요청은 사유가 비면 400, 항목은 text")
    void textRequired() throws Exception {
        long id = create(PROGRAM_CHANGE);

        action(admin, id, "reject", textJson(0, " "))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
            .andExpect(jsonPath("$.errors[0].field").value("text"));

        action(admin, id, "reject", textJson(0, "범위 밖 요청"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("REJECTED"))
            .andExpect(jsonPath("$.commentAllowed").value(false))
            .andExpect(jsonPath("$.availableActions").isEmpty());
    }

    @Test
    @DisplayName("승인 필요 요청의 처리 결과는 배정되지 않은 담당자의 상세·이력에서 숨긴다")
    void approvalRequiredResultHidden() throws Exception {
        long id = create(DATA_EXTRACT);
        long v = version(action(admin, id, "approve", versionJson(0)));
        v = version(action(admin, id, "assign", assignJson(v, STAFF1)));
        v = version(action(staff1, id, "start", versionJson(v)));
        action(staff1, id, "complete", textJson(v, "추출 파일 전달 (개인정보 포함)")).andExpect(status().isOk());

        mockMvc.perform(get("/api/requests/{id}", id).session(staff2))
            .andExpect(jsonPath("$.status").value("COMPLETED"))
            .andExpect(jsonPath("$.result").value(Matchers.nullValue()));
        mockMvc.perform(get("/api/requests/{id}/history", id).session(staff2))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].eventType").value("COMPLETED"))
            .andExpect(jsonPath("$[0].content").value(Matchers.nullValue()));

        mockMvc.perform(get("/api/requests/{id}", id).session(kyomu))
            .andExpect(jsonPath("$.result").value("추출 파일 전달 (개인정보 포함)"));
    }

    @Test
    @DisplayName("수정: 바뀐 항목명이 이력에 남고 version이 오른다. 바뀐 게 없으면 이력도 version도 그대로")
    void update() throws Exception {
        long id = create(PROGRAM_CHANGE);

        mockMvc.perform(api.json(put("/api/requests/{id}", id), kyomu,
                updateJson("성적 조회 오류 (긴급)", "성적 조회 화면 500 오류", today().plusDays(3), 0)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.title").value("성적 조회 오류 (긴급)"))
            .andExpect(jsonPath("$.version").value(1));

        mockMvc.perform(api.json(put("/api/requests/{id}", id), kyomu,
                updateJson("성적 조회 오류 (긴급)", "성적 조회 화면 500 오류", today().plusDays(3), 1)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.version").value(1));

        mockMvc.perform(get("/api/requests/{id}/history", id).session(kyomu))
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].eventType").value("UPDATED"))
            .andExpect(jsonPath("$[0].content").value("제목, 내용, 희망 완료일"))
            .andExpect(jsonPath("$[0].fromStatus").value("RECEIVED"))
            .andExpect(jsonPath("$[0].toStatus").value("RECEIVED"));
    }

    @Test
    @DisplayName("수정: 배정 후에는 409, 희망 완료일을 과거로 바꾸면 400 dueDate, 남의 요청은 403")
    void updateRules() throws Exception {
        long id = create(PROGRAM_CHANGE);

        mockMvc.perform(api.json(put("/api/requests/{id}", id), kyomu,
                updateJson("제목", "내용", today().minusDays(1), 0)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors[0].field").value("dueDate"));

        mockMvc.perform(api.json(put("/api/requests/{id}", id), api.loginAs("student1"),
                updateJson("제목", "내용", today(), 0)))
            .andExpect(status().isForbidden());

        long v = version(action(admin, id, "assign", assignJson(0, STAFF1)));
        mockMvc.perform(api.json(put("/api/requests/{id}", id), kyomu, updateJson("제목", "내용", today(), v)))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
    }

    // ===== 도우미 =====

    private long create(long typeId) throws Exception {
        String body = mockMvc.perform(api.json(post("/api/requests"), kyomu, """
                {"typeId": %d, "title": "성적 조회 오류", "content": "성적 조회 화면 오류", "dueDate": "%s"}
                """.formatted(typeId, today())))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private ResultActions action(MockHttpSession session, long id, String action, String body) throws Exception {
        return mockMvc.perform(api.json(post("/api/requests/{id}/" + action, id), session, body));
    }

    private static long version(ResultActions result) throws Exception {
        String body = result.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.version")).longValue();
    }

    private static String versionJson(long version) {
        return "{\"version\": %d}".formatted(version);
    }

    private static String textJson(long version, String text) {
        return "{\"version\": %d, \"text\": \"%s\"}".formatted(version, text);
    }

    private static String assignJson(long version, long assigneeId) {
        return "{\"version\": %d, \"assigneeId\": %d}".formatted(version, assigneeId);
    }

    private static String updateJson(String title, String content, LocalDate dueDate, long version) {
        return """
            {"title": "%s", "content": "%s", "dueDate": "%s", "version": %d}
            """.formatted(title, content, dueDate, version);
    }

    private static LocalDate today() {
        return LocalDate.now(ClockConfig.ZONE);
    }
}
