package com.jaewan.helpdesk.request;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jaewan.helpdesk.TestcontainersConfiguration;
import com.jaewan.helpdesk.common.ClockConfig;
import com.jaewan.helpdesk.user.UserRepository;
import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.time.LocalDate;
import java.util.List;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

// 요청 등록·상세·유형 목록을 실제 MySQL(Testcontainers)과 V2 시드 계정으로 확인한다.
// 컨텍스트와 DB를 다른 테스트 클래스와 공유하므로 건수 대신 응답으로 받은 id로만 검증한다.
// 시드: kyomu1(6, 요청자), student1(7, 요청자), staff1(2)·staff2(3) 담당자, admin(1). 유형 1=프로그램 수정, 4=데이터 추출(승인 필요)
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RequestIntegrationTest {

    private static final String PASSWORD = "test1234!";
    private static final long PROGRAM_CHANGE = 1L;
    private static final long DATA_EXTRACT = 4L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ServiceRequestRepository requestRepository;

    @Autowired
    private RequestHistoryRepository historyRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    @DisplayName("요청자가 등록하면 201과 Location, 접수 대기 상태, 등록 시점 부서, CREATED 이력 한 건이 남는다")
    void createAndGetOwnRequest() throws Exception {
        MockHttpSession kyomu = loginAs("kyomu1");

        String body = mockMvc.perform(createRequest(kyomu, PROGRAM_CHANGE, today()))
            .andExpect(status().isCreated())
            .andExpect(header().string("Location", Matchers.matchesPattern(".*/api/requests/\\d+$")))
            .andExpect(jsonPath("$.id").isNumber())
            .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(body, "$.id")).longValue();

        mockMvc.perform(get("/api/requests/{id}", id).session(kyomu))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("RECEIVED"))
            .andExpect(jsonPath("$.type.code").value("PROGRAM_CHANGE"))
            .andExpect(jsonPath("$.approvalRequired").value(false))
            .andExpect(jsonPath("$.requester.name").value("박교무"))
            .andExpect(jsonPath("$.requester.extension").value("2345"))
            .andExpect(jsonPath("$.departmentName").value("교무팀"))
            .andExpect(jsonPath("$.assignee").value(Matchers.nullValue()))
            .andExpect(jsonPath("$.content").value("성적 조회 화면 오류 수정"))
            .andExpect(jsonPath("$.result").value(Matchers.nullValue()))
            .andExpect(jsonPath("$.overdue").value(false))
            .andExpect(jsonPath("$.version").value(0))
            .andExpect(jsonPath("$.contentVisible").value(true))
            .andExpect(jsonPath("$.commentAllowed").value(true))
            .andExpect(jsonPath("$.availableActions", Matchers.contains("EDIT", "CANCEL")));

        List<RequestHistory> histories = historyRepository.findByRequestIdOrderByIdDesc(id);
        assertThat(histories).hasSize(1);
        assertThat(histories.getFirst().getEventType()).isEqualTo(EventType.CREATED);
        assertThat(histories.getFirst().getFromStatus()).isNull();
        assertThat(histories.getFirst().getToStatus()).isEqualTo(RequestStatus.RECEIVED);
    }

    @Test
    @DisplayName("다른 요청자의 요청을 번호로 열면 403, 없는 번호는 404")
    void otherRequesterForbidden() throws Exception {
        long id = createAs("kyomu1", PROGRAM_CHANGE);

        mockMvc.perform(get("/api/requests/{id}", id).session(loginAs("student1")))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(get("/api/requests/{id}", Long.MAX_VALUE).session(loginAs("student1")))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("승인 필요 요청: 승인 대기로 시작하고, 관리자에게는 승인·반려 버튼과 내용이 보인다")
    void approvalRequiredForAdmin() throws Exception {
        long id = createAs("kyomu1", DATA_EXTRACT);

        mockMvc.perform(get("/api/requests/{id}", id).session(loginAs("admin")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("PENDING_APPROVAL"))
            .andExpect(jsonPath("$.approvalRequired").value(true))
            .andExpect(jsonPath("$.contentVisible").value(true))
            .andExpect(jsonPath("$.content").value("성적 조회 화면 오류 수정"))
            .andExpect(jsonPath("$.availableActions", Matchers.contains("APPROVE", "REJECT")));
    }

    @Test
    @DisplayName("승인 필요 요청: 배정된 담당자는 내용과 처리 시작 버튼을 보고, 다른 담당자는 제목·진행 상황만 본다")
    void approvalRequiredForAssignees() throws Exception {
        long id = createAs("kyomu1", DATA_EXTRACT);
        // 승인·배정 API는 아직 없으므로 엔티티 메서드로 상태를 만든다.
        transactionTemplate.executeWithoutResult(tx -> {
            ServiceRequest request = requestRepository.findById(id).orElseThrow();
            request.approve();
            request.assign(userRepository.findById(2L).orElseThrow()); // staff1
        });

        mockMvc.perform(get("/api/requests/{id}", id).session(loginAs("staff1")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.assignee.name").value("이담당"))
            .andExpect(jsonPath("$.contentVisible").value(true))
            .andExpect(jsonPath("$.content").value("성적 조회 화면 오류 수정"))
            .andExpect(jsonPath("$.availableActions", Matchers.contains("START")));

        mockMvc.perform(get("/api/requests/{id}", id).session(loginAs("staff2")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.title").value("성적 조회 오류"))
            .andExpect(jsonPath("$.status").value("ASSIGNED"))
            .andExpect(jsonPath("$.contentVisible").value(false))
            .andExpect(jsonPath("$.content").value(Matchers.nullValue()))
            .andExpect(jsonPath("$.result").value(Matchers.nullValue()))
            .andExpect(jsonPath("$.commentAllowed").value(false))
            .andExpect(jsonPath("$.availableActions").isEmpty());
    }

    @Test
    @DisplayName("담당자·관리자는 요청을 등록할 수 없다 (403)")
    void onlyRequesterCanCreate() throws Exception {
        mockMvc.perform(createRequest(loginAs("staff1"), PROGRAM_CHANGE, today()))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(createRequest(loginAs("admin"), PROGRAM_CHANGE, today()))
            .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("희망 완료일이 어제면 400, errors에 dueDate (오늘은 허용)")
    void dueDateInPast() throws Exception {
        mockMvc.perform(createRequest(loginAs("kyomu1"), PROGRAM_CHANGE, today().minusDays(1)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
            .andExpect(jsonPath("$.errors[0].field").value("dueDate"));
    }

    @Test
    @DisplayName("없는 유형이면 400, errors에 typeId")
    void unknownType() throws Exception {
        mockMvc.perform(createRequest(loginAs("kyomu1"), 999L, today()))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
            .andExpect(jsonPath("$.errors[0].field").value("typeId"));
    }

    @Test
    @DisplayName("필수 항목이 비면 항목별 400")
    void blankFields() throws Exception {
        mockMvc.perform(withCsrf(post("/api/requests").session(loginAs("kyomu1"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"typeId\":1,\"title\":\" \",\"content\":\"\"}")))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
            .andExpect(jsonPath("$.errors[*].field", Matchers.containsInAnyOrder("title", "content", "dueDate")));
    }

    @Test
    @DisplayName("로그인하지 않으면 등록·상세 모두 401")
    void requiresLogin() throws Exception {
        mockMvc.perform(get("/api/requests/1"))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(withCsrf(post("/api/requests")
                .contentType(MediaType.APPLICATION_JSON)
                .content(createJson(PROGRAM_CHANGE, today()))))
            .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("요청 유형 목록은 sort_order 순이고 데이터 추출만 승인 필요")
    void requestTypes() throws Exception {
        mockMvc.perform(get("/api/request-types").session(loginAs("staff1")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].code",
                Matchers.contains("PROGRAM_CHANGE", "ACCESS", "INCIDENT", "DATA_EXTRACT")))
            .andExpect(jsonPath("$[3].approvalRequired").value(true))
            .andExpect(jsonPath("$[0].approvalRequired").value(false));
    }

    private long createAs(String loginId, long typeId) throws Exception {
        String body = mockMvc.perform(createRequest(loginAs(loginId), typeId, today()))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private MockHttpServletRequestBuilder createRequest(MockHttpSession session, long typeId, LocalDate dueDate)
        throws Exception {
        return withCsrf(post("/api/requests").session(session)
            .contentType(MediaType.APPLICATION_JSON)
            .content(createJson(typeId, dueDate)));
    }

    private static String createJson(long typeId, LocalDate dueDate) {
        return """
            {"typeId": %d, "title": "성적 조회 오류", "content": "성적 조회 화면 오류 수정", "dueDate": "%s"}
            """.formatted(typeId, dueDate);
    }

    private static LocalDate today() {
        return LocalDate.now(ClockConfig.ZONE);
    }

    private MockHttpSession loginAs(String loginId) throws Exception {
        return (MockHttpSession) mockMvc.perform(withCsrf(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"loginId\":\"" + loginId + "\",\"password\":\"" + PASSWORD + "\"}")))
            .andExpect(status().isOk())
            .andReturn().getRequest().getSession(false);
    }

    // AuthIntegrationTest와 같은 방식: 브라우저처럼 XSRF-TOKEN 쿠키를 받아 쿠키와 헤더에 함께 싣는다.
    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder builder) throws Exception {
        Cookie xsrf = mockMvc.perform(get("/api/auth/csrf")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        return builder.cookie(xsrf).header("X-XSRF-TOKEN", xsrf.getValue());
    }
}
