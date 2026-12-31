package cn.edu.hdu.express;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnabledIfEnvironmentVariable(named = "REQ005_MYSQL_TEST", matches = "true")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class Req005MySqlTest {
    @DynamicPropertySource
    static void isolated(DynamicPropertyRegistry registry) {
        String url = System.getenv("SPRING_DATASOURCE_URL");
        if (url == null || !url.matches("jdbc:mysql://[^/?]+/campus_express_req005_test(?:\\?.*)?")) {
            throw new IllegalStateException("必须使用独立的REQ-005测试库campus_express_req005_test");
        }
        registry.add("spring.datasource.url", () -> url);
    }

    @LocalServerPort int port;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @Autowired PasswordEncoder encoder;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private String admin, staff, student;
    private long staffId, studentId, companyId;

    @BeforeAll
    void setup() {
        db.update("DELETE FROM shipment_correction_item");
        db.update("DELETE FROM shipment_correction");
        db.update("DELETE FROM shipment_application");
        db.update("DELETE FROM refusal_request");
        db.update("DELETE FROM pickup_record");
        db.update("DELETE FROM return_record");
        db.update("DELETE FROM inbound_duplicate_confirmation");
        db.update("DELETE FROM package_account_link");
        db.update("DELETE FROM inbound_record");

        String hash = encoder.encode("TestPass0");
        for (var user :
                List.of(
                        List.of("admin005", "管理员统计", "admin", "13800005001"),
                        List.of("staff005", "员工统计", "staff", "13800005002"),
                        List.of("00105003", "张同学", "student", "13800005003"))) {
            db.update(
                    """
                    INSERT INTO account(account_no, account_name, bound_phone, password_hash, role_code,
                                        must_change_password)
                    VALUES (?, ?, ?, ?, ?, 0)
                    ON DUPLICATE KEY UPDATE password_hash = VALUES(password_hash)
                    """,
                    user.get(0), user.get(1), user.get(3), hash, user.get(2));
        }
        staffId = db.queryForObject(
                "SELECT account_id FROM account WHERE account_no='staff005'", Long.class);
        studentId = db.queryForObject(
                "SELECT account_id FROM account WHERE account_no='00105003'", Long.class);
        companyId = db.queryForObject(
                "SELECT company_id FROM courier_company WHERE company_name='顺丰速运'", Long.class);

        seedInbound("RK20260305000001", "TCK00500001", "AB0001", "PENDING_PICKUP", "2026-03-05 09:00:00");
        long pickedId = seedInbound(
                "RK20260306000001", "TCK00500002", "AB0002", "PICKED_UP", "2026-03-06 09:00:00");
        db.update(
                """
                INSERT INTO pickup_record(inbound_id, student_id, picked_up_at, submitted_version)
                VALUES (?, ?, '2026-03-06 10:00:00', 0)
                """,
                pickedId, studentId);
        long refusedId = seedInbound(
                "RK20260307000001", "TCK00500003", "AB0003", "REFUSED_PENDING_RETURN",
                "2026-03-07 09:00:00");
        db.update(
                """
                INSERT INTO refusal_request(request_no, inbound_id, student_id, requested_at,
                    submitted_version, handling_status)
                VALUES ('00000000000000000000000000000001', ?, ?, '2026-03-07 10:00:00', 0,
                    'PENDING_RETURN')
                """,
                refusedId, studentId);
        long returnedId = seedInbound(
                "RK20260308000001", "TCK00500004", "AB0004", "RETURNED", "2026-03-08 09:00:00");
        db.update(
                """
                INSERT INTO return_record(return_no, inbound_id, return_source, return_reason,
                    return_destination, started_at, started_by, completed_at, handler_id)
                VALUES ('TJ20260308000001', ?, '人工异常', '包装破损', '退回原快递公司',
                    '2026-03-08 09:30:00', ?, '2026-03-08 10:00:00', ?)
                """,
                returnedId, staffId, staffId);
        long withdrawnId = seedInbound(
                "RK20260309000001", "TCK00500005", "AB0005", "PENDING_PICKUP", "2026-03-09 09:00:00");
        db.update(
                """
                INSERT INTO refusal_request(request_no, inbound_id, student_id, requested_at,
                    submitted_version, handling_status, withdrawn_at, withdrawn_version)
                VALUES ('00000000000000000000000000000002', ?, ?, '2026-03-09 10:00:00', 0,
                    'WITHDRAWN', '2026-03-09 11:00:00', 1)
                """,
                withdrawnId, studentId);
        db.update(
                """
                INSERT INTO shipment_application(application_no, submit_token, applicant_account_id,
                    shipment_status, sender_name, sender_phone, recipient_name, recipient_phone,
                    recipient_address, item_description, submitted_at, accepted_by_account_id,
                    accepted_at, company_id, tracking_no, dispatched_by_account_id, dispatched_at)
                VALUES ('JJ20260309000001', 'tok0050001', ?, 'DISPATCHED', '张同学', '13800005003',
                    '李同学', '13900005003', '杭州市某路1号', '书籍', '2026-03-09 08:00:00', ?,
                    '2026-03-09 08:30:00', ?, 'SF00500001', ?, '2026-03-09 10:00:00')
                """,
                studentId, staffId, companyId, staffId);
        db.update(
                """
                INSERT INTO shipment_application(application_no, submit_token, applicant_account_id,
                    shipment_status, sender_name, sender_phone, recipient_name, recipient_phone,
                    recipient_address, item_description, submitted_at, cancel_method,
                    cancelled_by_account_id, cancelled_at)
                VALUES ('JJ20260310000001', 'tok0050002', ?, 'CANCELLED', '张同学', '13800005003',
                    '王同学', '13900005004', '杭州市某路2号', '衣物', '2026-03-10 08:00:00',
                    'STUDENT_CANCEL', ?, '2026-03-10 09:00:00')
                """,
                studentId, studentId);

        admin = login("admin005");
        staff = login("staff005");
        student = login("00105003");
    }

    private long seedInbound(
            String no, String tracking, String pickupCode, String status, String arrivedAt) {
        db.update(
                """
                INSERT INTO inbound_record(inbound_no, company_id, tracking_no, receiver_name,
                    receiver_phone, location_code, pickup_code, package_status, arrived_at,
                    inbound_operator_id)
                VALUES (?, ?, ?, '张同学', '13800005003', 'A-1', ?, ?, ?, ?)
                """,
                no, companyId, tracking, pickupCode, status, arrivedAt, staffId);
        return db.queryForObject(
                "SELECT inbound_id FROM inbound_record WHERE inbound_no=?", Long.class, no);
    }

    private HttpResponse<String> raw(String cookie, String method, String path, Object body) {
        try {
            var builder =
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path))
                            .timeout(Duration.ofSeconds(15))
                            .header("X-Request-Id", "req005-test");
            if (cookie != null) builder.header("Cookie", cookie);
            if (body != null) {
                builder.header("Content-Type", "application/json");
                builder.method(method, HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
            } else {
                builder.method(method, HttpRequest.BodyPublishers.noBody());
            }
            return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private String login(String accountNo) {
        var r = raw(null, "POST", "/sessions", Map.of("identifier", accountNo, "password", "TestPass0"));
        assertThat(r.statusCode()).isEqualTo(200);
        return r.headers().firstValue("Set-Cookie").orElseThrow().split(";", 2)[0];
    }

    private JsonNode send(String cookie, String method, String path, Object body, int expected)
            throws Exception {
        var r = raw(cookie, method, path, body);
        JsonNode node = json.readTree(r.body());
        assertThat(r.statusCode())
                .as("%s %s -> %s", method, path, node.path("message").asText())
                .isEqualTo(expected);
        assertThat(node.path("requestId").asText()).isEqualTo("req005-test");
        return node;
    }

    @Test
    void summaryComputesSevenIndicatorsForPeriod() throws Exception {
        JsonNode data = send(staff, "GET",
                "/statistics?from=2026-03-01&to=2026-03-31", null, 200).path("data");
        assertThat(data.path("complete").asBoolean()).isTrue();
        assertThat(data.path("failedSources").size()).isZero();
        JsonNode indicators = data.path("indicators");
        assertThat(indicators.size()).isEqualTo(7);
        assertThat(indicators.get(0).path("indicator").path("code").asText())
                .isEqualTo("PERIOD_INBOUND");
        assertThat(indicators.get(0).path("value").asLong()).isEqualTo(5);
        assertThat(indicators.get(1).path("value").asLong()).isEqualTo(1);
        assertThat(indicators.get(2).path("value").asLong()).isEqualTo(2);
        assertThat(indicators.get(3).path("indicator").path("name").asText()).isEqualTo("期间寄出量");
        assertThat(indicators.get(3).path("value").asLong()).isEqualTo(1);
        assertThat(indicators.get(4).path("value").asLong()).isEqualTo(1);
        assertThat(indicators.get(5).path("value").asLong()).isEqualTo(1);
        assertThat(indicators.get(6).path("value").asLong()).isEqualTo(1);
        assertThat(data.path("queriedAt").asText()).contains("+08:00");
        assertThat(data.path("generatedAt").asText()).contains("+08:00");
        for (JsonNode item : indicators) {
            assertThat(item.path("indicator").path("unit").asText()).isEqualTo("件");
            assertThat(item.path("indicator").path("caliberText").asText()).isNotBlank();
        }

        // 期间边界：开始日00:00计入，结束日次日00:00不计入。
        seedInbound("RK20260401000001", "TCK00501001", "ZZ0001", "PENDING_PICKUP",
                "2026-04-01 00:00:00");
        seedInbound("RK20260501000001", "TCK00501002", "ZZ0002", "PENDING_PICKUP",
                "2026-05-01 00:00:00");
        try {
            JsonNode boundary = send(staff, "GET",
                    "/statistics?from=2026-04-01&to=2026-04-30", null, 200).path("data");
            assertThat(boundary.path("indicators").get(0).path("value").asLong()).isEqualTo(1);
        } finally {
            db.update("DELETE FROM inbound_record WHERE inbound_no IN"
                    + " ('RK20260401000001','RK20260501000001')");
        }
    }

    @Test
    void emptyPeriodReturnsZeroAndEmptyDetail() throws Exception {
        JsonNode data = send(admin, "GET",
                "/statistics?from=2020-01-01&to=2020-01-02", null, 200).path("data");
        for (JsonNode item : data.path("indicators")) {
            // 当前待取量是查询时刻存量，不受统计期间影响。
            if ("POINT".equals(item.path("indicator").path("type").asText())) {
                assertThat(item.path("value").asLong()).isEqualTo(2);
            } else {
                assertThat(item.path("value").asLong()).isZero();
            }
        }
        JsonNode detail = send(staff, "GET",
                "/statistics/details?indicator=PERIOD_INBOUND&from=2020-01-01&to=2020-01-02",
                null, 200).path("data");
        assertThat(detail.path("items")).isEmpty();
        assertThat(detail.path("total").asLong()).isZero();
    }

    @Test
    void detailsArePagedAndOmitPersonalData() throws Exception {
        JsonNode first = send(staff, "GET",
                "/statistics/details?indicator=PERIOD_INBOUND&from=2026-03-01&to=2026-03-31&page=1&size=2",
                null, 200).path("data");
        assertThat(first.path("total").asLong()).isEqualTo(5);
        assertThat(first.path("items").size()).isEqualTo(2);
        assertThat(first.path("items").get(0).path("recordNo").asText())
                .isEqualTo("RK20260309000001");
        assertThat(first.path("items").get(0).path("trackingNo").asText()).isEqualTo("TCK00500005");
        assertThat(first.path("items").get(0).path("eventType").asText()).isEqualTo("INBOUND");
        assertThat(first.path("items").get(0).path("companyName").asText()).isEqualTo("顺丰速运");
        assertThat(first.path("generatedAt").asText()).contains("+08:00");
        assertThat(first.toPrettyString())
                .doesNotContain("receiverName")
                .doesNotContain("receiverPhone")
                .doesNotContain("13800005003");

        JsonNode pending = send(staff, "GET",
                "/statistics/details?indicator=CURRENT_PENDING_PICKUP&from=2026-03-01&to=2026-03-31",
                null, 200).path("data");
        assertThat(pending.path("total").asLong()).isEqualTo(2);

        JsonNode returned = send(staff, "GET",
                "/statistics/details?indicator=PERIOD_RETURN_COMPLETED&from=2026-03-01&to=2026-03-31",
                null, 200).path("data");
        assertThat(returned.path("items").get(0).path("recordNo").asText())
                .isEqualTo("TJ20260308000001");

        JsonNode refused = send(staff, "GET",
                "/statistics/details?indicator=PERIOD_EFFECTIVE_REFUSAL&from=2026-03-01&to=2026-03-31",
                null, 200).path("data");
        assertThat(refused.path("total").asLong()).isEqualTo(1);

        JsonNode cancelled = send(staff, "GET",
                "/statistics/details?indicator=PERIOD_SHIPMENT_CANCEL&from=2026-03-01&to=2026-03-31",
                null, 200).path("data");
        assertThat(cancelled.path("items").get(0).path("companyName").isNull()).isTrue();
    }

    @Test
    void reconciliationComparesSystemAndActualValues() throws Exception {
        JsonNode same = send(staff, "POST", "/statistics/reconciliation-checks",
                Map.of("indicatorCode", "PERIOD_INBOUND", "from", "2026-03-01",
                        "to", "2026-03-31", "actualValue", 5),
                200).path("data");
        assertThat(same.path("systemValue").asLong()).isEqualTo(5);
        assertThat(same.path("actualValue").asLong()).isEqualTo(5);
        assertThat(same.path("difference").asLong()).isZero();

        JsonNode zero = send(staff, "POST", "/statistics/reconciliation-checks",
                Map.of("indicatorCode", "PERIOD_INBOUND", "from", "2026-03-01",
                        "to", "2026-03-31", "actualValue", 7),
                200).path("data");
        assertThat(zero.path("systemValue").asLong()).isEqualTo(5);
        assertThat(zero.path("actualValue").asLong()).isEqualTo(7);
        assertThat(zero.path("difference").asLong()).isEqualTo(2);
        assertThat(zero.path("complete").asBoolean()).isTrue();

        var error = send(staff, "POST", "/statistics/reconciliation-checks",
                Map.of("indicatorCode", "PERIOD_INBOUND", "from", "2026-03-01",
                        "to", "2026-03-31", "actualValue", -1),
                400);
        assertThat(error.path("errors").get(0).path("field").asText()).isEqualTo("actualValue");
    }

    @Test
    void permissionsAndValidationAreEnforced() throws Exception {
        assertThat(raw(null, "GET", "/statistics?from=2026-03-01&to=2026-03-31", null).statusCode())
                .isEqualTo(401);
        send(student, "GET", "/statistics?from=2026-03-01&to=2026-03-31", null, 403);
        send(student, "GET",
                "/statistics/details?indicator=PERIOD_INBOUND&from=2026-03-01&to=2026-03-31",
                null, 403);
        send(staff, "GET", "/statistics?to=2026-03-31", null, 400);
        send(staff, "GET", "/statistics?from=2026-03-31&to=2026-03-01", null, 400);
        send(staff, "GET", "/statistics?from=2026/03/01&to=2026-03-31", null, 400);
        send(staff, "GET",
                "/statistics/details?indicator=UNKNOWN&from=2026-03-01&to=2026-03-31", null, 400);
        send(staff, "GET",
                "/statistics/details?indicator=PERIOD_INBOUND&from=2026-03-01&to=2026-03-31&size=0",
                null, 400);

        try {
            db.update("DELETE FROM statistic_view_role WHERE role_code='staff'");
            send(staff, "GET", "/statistics?from=2026-03-01&to=2026-03-31", null, 403);
        } finally {
            db.update("INSERT IGNORE INTO statistic_view_role(role_code) VALUES ('staff')");
        }
    }
}
