package com.jaewan.helpdesk.request.query;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jaewan.helpdesk.ApiTestClient;
import com.jaewan.helpdesk.TestcontainersConfiguration;
import com.jaewan.helpdesk.common.ClockConfig;
import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

// 목록(MyBatis)·탭 건수·배정 드롭다운을 실제 MySQL로 확인한다.
// DB를 다른 테스트 클래스와 공유하므로, 테스트마다 고유한 검색어(token)를 제목에 넣고 그 검색어로만 결과를 본다.
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class RequestListIntegrationTest {

    private static final long PROGRAM_CHANGE = 1L;
    private static final long DATA_EXTRACT = 4L;
    private static final AtomicLong SEQ = new AtomicLong();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private ApiTestClient api;
    private MockHttpSession kyomu;
    private MockHttpSession admin;
    private MockHttpSession staff1;
    private String token;

    @BeforeEach
    void setUp() throws Exception {
        api = new ApiTestClient(mockMvc);
        kyomu = api.loginAs("kyomu1");
        admin = api.loginAs("admin");
        staff1 = api.loginAs("staff1");
        token = "LT" + System.nanoTime() + "-" + SEQ.incrementAndGet();
    }

    @Test
    @DisplayName("내 요청: 본인 요청만 id 역순, 다른 요청자에게는 보이지 않는다")
    void myTab() throws Exception {
        long first = create(kyomu, PROGRAM_CHANGE, token + " 첫째");
        long second = create(kyomu, PROGRAM_CHANGE, token + " 둘째");
        create(api.loginAs("student1"), PROGRAM_CHANGE, token + " 남의 것");

        mockMvc.perform(list(kyomu, "MY"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(2))
            .andExpect(jsonPath("$.page").value(0))
            .andExpect(jsonPath("$.size").value(20))
            .andExpect(jsonPath("$.content[*].id", Matchers.contains((int) second, (int) first)))
            .andExpect(jsonPath("$.content[0].typeName").value("프로그램 수정"))
            .andExpect(jsonPath("$.content[0].departmentName").value("교무팀"))
            .andExpect(jsonPath("$.content[0].assigneeName").value(Matchers.nullValue()))
            .andExpect(jsonPath("$.content[0].status").value("RECEIVED"))
            .andExpect(jsonPath("$.content[0].overdue").value(false))
            .andExpect(jsonPath("$.content[0].createdAt").isNotEmpty())
            .andExpect(jsonPath("$.content[0].dueDate").value(today().toString()));
    }

    @Test
    @DisplayName("역할에 맞지 않는 탭은 403, 대기 탭의 상태 필터는 400, 탭 없이 부르면 400")
    void tabRules() throws Exception {
        mockMvc.perform(list(kyomu, "ALL")).andExpect(status().isForbidden());
        mockMvc.perform(list(staff1, "PENDING_APPROVAL")).andExpect(status().isForbidden());
        mockMvc.perform(list(admin, "MY")).andExpect(status().isForbidden());

        mockMvc.perform(list(admin, "RECEIVED").param("status", "RECEIVED"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("STATUS_FILTER_NOT_ALLOWED"));

        mockMvc.perform(get("/api/requests").session(admin))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors[0].field").value("tab"));
    }

    @Test
    @DisplayName("잘못된 파라미터는 항목별 400 (없는 상태 값, 페이지 크기 초과)")
    void invalidParameters() throws Exception {
        mockMvc.perform(list(admin, "ALL").param("status", "DONE"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
            .andExpect(jsonPath("$.errors[0].field").value("status"))
            .andExpect(jsonPath("$.errors[0].reason").value("형식이 올바르지 않습니다."));

        mockMvc.perform(list(admin, "ALL").param("size", "101"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errors[0].field").value("size"));
    }

    @Test
    @DisplayName("나에게 배정됨: 나에게 배정된 진행 중 요청만, 완료되면 빠진다")
    void assignedToMe() throws Exception {
        long id = create(kyomu, PROGRAM_CHANGE, token + " 배정");
        create(kyomu, PROGRAM_CHANGE, token + " 미배정");
        long v = version(post("/api/requests/{id}/assign", id), admin, "{\"version\":0,\"assigneeId\":2}");

        mockMvc.perform(list(staff1, "ASSIGNED_TO_ME"))
            .andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.content[0].id").value(id))
            .andExpect(jsonPath("$.content[0].assigneeName").value("이담당"));
        mockMvc.perform(list(api.loginAs("staff2"), "ASSIGNED_TO_ME"))
            .andExpect(jsonPath("$.totalElements").value(0));

        v = version(post("/api/requests/{id}/start", id), staff1, "{\"version\":" + v + "}");
        version(post("/api/requests/{id}/complete", id), staff1, "{\"version\":" + v + ",\"text\":\"완료\"}");

        mockMvc.perform(list(staff1, "ASSIGNED_TO_ME"))
            .andExpect(jsonPath("$.totalElements").value(0));
        // 전체 탭에서는 그대로 보인다
        mockMvc.perform(list(staff1, "ALL").param("status", "COMPLETED"))
            .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @DisplayName("지연: 희망 완료일이 지난 미완료 요청만. 취소되면 지연이 아니다")
    void overdue() throws Exception {
        long late = create(kyomu, PROGRAM_CHANGE, token + " 지연");
        long canceled = create(kyomu, PROGRAM_CHANGE, token + " 취소");
        // 등록 API는 과거 희망 완료일을 막으므로 DB에서 직접 바꾼다
        jdbcTemplate.update("UPDATE service_request SET due_date = ? WHERE id IN (?, ?)",
            today().minusDays(1), late, canceled);
        version(post("/api/requests/{id}/cancel", canceled), kyomu, "{\"version\":0}");

        mockMvc.perform(list(kyomu, "MY"))
            .andExpect(jsonPath("$.content[?(@.id == " + late + ")].overdue").value(true))
            .andExpect(jsonPath("$.content[?(@.id == " + canceled + ")].overdue").value(false));
    }

    @Test
    @DisplayName("검색어의 _ 와 % 는 글자 그대로 찾는다")
    void keywordIsEscaped() throws Exception {
        long underscore = create(kyomu, PROGRAM_CHANGE, token + " A_B");
        create(kyomu, PROGRAM_CHANGE, token + " AXB");
        long percent = create(kyomu, PROGRAM_CHANGE, token + " 100%");
        create(kyomu, PROGRAM_CHANGE, token + " 1000");

        mockMvc.perform(list(kyomu, "MY", token + " A_B"))
            .andExpect(jsonPath("$.content[*].id", Matchers.contains((int) underscore)));
        mockMvc.perform(list(kyomu, "MY", token + " 100%"))
            .andExpect(jsonPath("$.content[*].id", Matchers.contains((int) percent)));
    }

    @Test
    @DisplayName("필터: 유형, 등록 기간(종료일 포함), 페이지")
    void filtersAndPaging() throws Exception {
        long normal = create(kyomu, PROGRAM_CHANGE, token + " 일반");
        long extract = create(kyomu, DATA_EXTRACT, token + " 추출");

        mockMvc.perform(list(kyomu, "MY").param("typeId", String.valueOf(DATA_EXTRACT)))
            .andExpect(jsonPath("$.content[*].id", Matchers.contains((int) extract)));

        mockMvc.perform(list(kyomu, "MY").param("from", today().toString()).param("to", today().toString()))
            .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(list(kyomu, "MY").param("to", today().minusDays(1).toString()))
            .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(list(kyomu, "MY").param("page", "1").param("size", "1"))
            .andExpect(jsonPath("$.totalElements").value(2))
            .andExpect(jsonPath("$.content[*].id", Matchers.contains((int) normal)));
        mockMvc.perform(list(kyomu, "MY").param("page", "5").param("size", "1"))
            .andExpect(jsonPath("$.totalElements").value(2))
            .andExpect(jsonPath("$.content").isEmpty());
    }

    @Test
    @DisplayName("대기 탭 건수: 관리자만, 새 요청만큼 늘어난다")
    void tabCounts() throws Exception {
        String before = mockMvc.perform(get("/api/requests/tab-counts").session(admin))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();

        create(kyomu, DATA_EXTRACT, token + " 승인 대기");
        create(kyomu, PROGRAM_CHANGE, token + " 접수 대기");

        mockMvc.perform(get("/api/requests/tab-counts").session(admin))
            .andExpect(jsonPath("$.pendingApproval").value(countOf(before, "pendingApproval") + 1))
            .andExpect(jsonPath("$.received").value(countOf(before, "received") + 1));
        mockMvc.perform(get("/api/requests/tab-counts").session(staff1))
            .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("배정 드롭다운: 활성 담당자만 이름순, 맡은 건수는 배정되면 늘어난다")
    void assigneeOptions() throws Exception {
        String before = mockMvc.perform(get("/api/users/assignees").session(admin))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].name", Matchers.contains("이담당", "정담당", "최담당")))
            .andReturn().getResponse().getContentAsString();
        int staff1Before = JsonPath.<List<Integer>>read(before, "$[?(@.id == 2)].inProgressCount").getFirst();

        long id = create(kyomu, PROGRAM_CHANGE, token + " 배정 건수");
        version(post("/api/requests/{id}/assign", id), admin, "{\"version\":0,\"assigneeId\":2}");

        String after = mockMvc.perform(get("/api/users/assignees").session(admin))
            .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<Integer>>read(after, "$[?(@.id == 2)].inProgressCount"))
            .containsExactly(staff1Before + 1);

        mockMvc.perform(get("/api/users/assignees").session(staff1))
            .andExpect(status().isForbidden());
    }

    // ===== 도우미 =====

    private MockHttpServletRequestBuilder list(MockHttpSession session, String tab) {
        return list(session, tab, token);
    }

    private MockHttpServletRequestBuilder list(MockHttpSession session, String tab, String keyword) {
        return get("/api/requests").session(session).param("tab", tab).param("keyword", keyword);
    }

    private long create(MockHttpSession session, long typeId, String title) throws Exception {
        String body = mockMvc.perform(api.json(post("/api/requests"), session, """
                {"typeId": %d, "title": "%s", "content": "내용", "dueDate": "%s"}
                """.formatted(typeId, title, today())))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private long version(MockHttpServletRequestBuilder builder, MockHttpSession session, String body) throws Exception {
        String response = mockMvc.perform(api.json(builder, session, body))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.version")).longValue();
    }

    private static int countOf(String json, String field) {
        return ((Number) JsonPath.read(json, "$." + field)).intValue();
    }

    private static LocalDate today() {
        return LocalDate.now(ClockConfig.ZONE);
    }
}
