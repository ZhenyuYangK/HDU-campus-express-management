package cn.edu.hdu.express;

import static org.assertj.core.api.Assertions.*;

import cn.edu.hdu.express.service.OutboundCompanySource;
import cn.edu.hdu.express.service.ShipmentStatistics;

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
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnabledIfEnvironmentVariable(named = "REQ004_MYSQL_TEST", matches = "true")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class Req004MySqlTest {
    @DynamicPropertySource
    static void isolated(DynamicPropertyRegistry registry) {
        String url = System.getenv("SPRING_DATASOURCE_URL");
        if (url == null || !url.matches("jdbc:mysql://[^/?]+/campus_express_req004_test(?:\\?.*)?")) {
            throw new IllegalStateException("必须使用独立的REQ-004测试库campus_express_req004_test");
        }
        registry.add("spring.datasource.url", () -> url);
    }

    @LocalServerPort int port;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @Autowired PasswordEncoder encoder;
    @Autowired OutboundCompanySource outboundCompanySource;
    @Autowired ShipmentStatistics shipmentStatistics;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private String studentA, studentB, staff1, staff2, admin;

    @BeforeAll
    void setup() {
        String hash = encoder.encode("TestPass0");
        for (var user :
                List.of(
                        List.of("admin001", "管理员甲", "admin", "13800004001"),
                        List.of("staff001", "员工甲", "staff", "13800004002"),
                        List.of("staff002", "员工乙", "staff", "13800004003"),
                        List.of("00104001", "张同学", "student", "13800004004"),
                        List.of("00104002", "李同学", "student", "13800004005"))) {
            db.update(
                    """
                    INSERT INTO account(account_no, account_name, bound_phone, password_hash, role_code, must_change_password)
                    VALUES (?, ?, ?, ?, ?, 0)
                    ON DUPLICATE KEY UPDATE account_name = account_name
                    """,
                    user.get(0),
                    user.get(1),
                    user.get(3),
                    hash,
                    user.get(2));
        }
        admin = login("admin001");
        staff1 = login("staff001");
        staff2 = login("staff002");
        studentA = login("00104001");
        studentB = login("00104002");
    }

    private HttpResponse<String> raw(String cookie, String method, String path, Object body) {
        try {
            var builder =
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path))
                            .timeout(Duration.ofSeconds(15))
                            .header("X-Request-Id", "req004-test");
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

    private JsonNode send(String cookie, String method, String path, Object body, int expectedStatus)
            throws Exception {
        var r = raw(cookie, method, path, body);
        JsonNode node = json.readTree(r.body());
        assertThat(r.statusCode())
                .as("%s %s -> %s", method, path, node.path("message").asText())
                .isEqualTo(expectedStatus);
        assertThat(node.path("requestId").asText()).isEqualTo("req004-test");
        if (expectedStatus >= 400) {
            assertThat(node.path("data").isNull()).isTrue();
            return node;
        }
        return node.path("data");
    }

    private Map<String, Object> validForm(String token) {
        var map = new LinkedHashMap<String, Object>();
        map.put("submitToken", token);
        map.put("senderName", "张同学");
        map.put("senderPhone", "13911112222");
        map.put("recipientName", "王");
        map.put("recipientPhone", "13733334444");
        map.put("recipientAddress", "浙江省杭州市钱塘区白杨街道2号大街1158号");
        map.put("itemDescription", "软件工程教材与实验笔记");
        return map;
    }

    private String createShipment(String cookie) throws Exception {
        return send(cookie, "POST", "/shipments", validForm("tok-" + UUID.randomUUID()), 201)
                .get("applicationNo")
                .asText();
    }

    @Test
    void submitValidationIdempotencyAndConcurrency() throws Exception {
        send(null, "POST", "/shipments", validForm("unauth-1"), 401);
        send(staff1, "POST", "/shipments", validForm("staff-1"), 403);
        send(admin, "POST", "/shipments", validForm("admin-1"), 403);

        var badPhone = validForm("bad-phone-1");
        badPhone.put("senderPhone", " 13911112222");
        assertThat(send(studentA, "POST", "/shipments", badPhone, 400).at("/errors/0/field").asText())
                .isEqualTo("senderPhone");

        var badName = validForm("bad-name-1");
        badName.put("recipientName", "   ");
        assertThat(send(studentA, "POST", "/shipments", badName, 400).at("/errors/0/field").asText())
                .isEqualTo("recipientName");

        var overlongAddr = validForm("bad-addr-1");
        overlongAddr.put("recipientAddress", "路".repeat(201));
        assertThat(send(studentA, "POST", "/shipments", overlongAddr, 400).at("/errors/0/field").asText())
                .isEqualTo("recipientAddress");

        var forgedOwner = validForm("forged-1");
        forgedOwner.put("applicantAccountId", "999");
        send(studentA, "POST", "/shipments", forgedOwner, 400);

        String token = "idem-" + UUID.randomUUID();
        var created = send(studentA, "POST", "/shipments", validForm(token), 201);
        String appNo = created.get("applicationNo").asText();
        assertThat(appNo).matches("^JJ[0-9]{14}$");
        assertThat(created.get("shipmentStatus").asText()).isEqualTo("PENDING_ACCEPTANCE");
        assertThat(created.get("submittedAt").asText()).endsWith("+08:00");

        var replayed = send(studentA, "POST", "/shipments", validForm(token), 200);
        assertThat(replayed.get("applicationNo").asText()).isEqualTo(appNo);
        assertThat(replayed.get("submittedAt").asText()).isEqualTo(created.get("submittedAt").asText());

        // Concurrent submission with same submitToken produces only 1 DB row.
        String raceToken = "race-" + UUID.randomUUID();
        var raceResults =
                IntStream.range(0, 2)
                        .mapToObj(
                                i ->
                                        CompletableFuture.supplyAsync(
                                                () -> raw(studentA, "POST", "/shipments", validForm(raceToken))))
                        .toList()
                        .stream()
                        .map(CompletableFuture::join)
                        .toList();
        assertThat(raceResults.stream().map(HttpResponse::statusCode).sorted().toList())
                .containsExactly(200, 201);
        String no1 = json.readTree(raceResults.get(0).body()).at("/data/applicationNo").asText();
        String no2 = json.readTree(raceResults.get(1).body()).at("/data/applicationNo").asText();
        assertThat(no1).isEqualTo(no2);

        // Fresh token with identical content creates a distinct applicationNo.
        var second = send(studentA, "POST", "/shipments", validForm("fresh-" + UUID.randomUUID()), 201);
        assertThat(second.get("applicationNo").asText()).isNotEqualTo(appNo);
    }

    @Test
    void queryRoleScopingMaskingFilteringAndCompanyRename() throws Exception {
        String appA = createShipment(studentA);
        String appB = createShipment(studentB);

        // Student isolation
        send(studentA, "GET", "/shipments/" + appB, null, 403);
        var studentDetail = send(studentA, "GET", "/shipments/" + appA, null, 200);
        assertThat(studentDetail.get("senderPhone").asText()).isEqualTo("13911112222");
        assertThat(studentDetail.get("recipientAddress").asText()).contains("1158号");

        // Staff list masking & no detailed address
        var staffList = send(staff1, "GET", "/shipments?keyword=" + appA, null, 200);
        assertThat(staffList.get("total").asLong()).isEqualTo(1);
        var staffRow = staffList.at("/items/0");
        assertThat(staffRow.get("senderName").asText()).isEqualTo("张*");
        assertThat(staffRow.get("recipientName").asText()).isEqualTo("*");
        assertThat(staffRow.get("senderPhone").asText()).isEqualTo("139****2222");
        assertThat(staffRow.get("recipientPhone").asText()).isEqualTo("137****4444");
        assertThat(staffRow.has("recipientAddress")).isFalse();

        // Admin detail masking & no address
        var adminDetail = send(admin, "GET", "/shipments/" + appA, null, 200);
        assertThat(adminDetail.get("senderName").asText()).isEqualTo("张*");
        assertThat(adminDetail.get("senderPhone").asText()).isEqualTo("139****2222");
        assertThat(adminDetail.get("recipientAddress").isNull()).isTrue();
        send(admin, "POST", "/shipments/" + appA + "/acceptance", Map.of("verified", true), 403);

        // Invalid filter validations
        send(staff1, "GET", "/shipments?submittedFrom=2026-12-24", null, 400);
        send(staff1, "GET", "/shipments?submittedFrom=2026-12-25&submittedTo=2026-12-24", null, 400);
        send(staff1, "GET", "/shipments?shipmentStatus=UNKNOWN", null, 400);
        send(staff1, "GET", "/shipments?size=101", null, 400);
        send(staff1, "GET", "/shipments?keyword=" + "a".repeat(51), null, 400);

        // Company rename reflects immediately on historical dispatched shipment (ADR-008)
        String tempCompanyId =
                send(admin, "POST", "/courier-companies", Map.of("companyName", "寄件更名前快递"), 201)
                        .get("companyId")
                        .asText();
        send(staff1, "POST", "/shipments/" + appA + "/acceptance", Map.of("verified", true), 200);
        send(
                staff1,
                "POST",
                "/shipments/" + appA + "/dispatch",
                Map.of("companyId", tempCompanyId, "trackingNo", "  00123-ab ", "verified", true),
                200);
        send(admin, "PUT", "/courier-companies/" + tempCompanyId, Map.of("companyName", "寄件更名后快递"), 200);
        var afterRename = send(staff1, "GET", "/shipments/" + appA, null, 200);
        assertThat(afterRename.get("companyName").asText()).isEqualTo("寄件更名后快递");
        assertThat(afterRename.get("trackingNo").asText()).isEqualTo("00123-AB");

        // Keyword lookup by trackingNo (case-insensitive)
        var byTracking =
                send(
                        staff1,
                        "GET",
                        "/shipments?keyword=" + URLEncoder.encode("00123-ab", StandardCharsets.UTF_8),
                        null,
                        200);
        assertThat(byTracking.get("total").asLong()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void acceptDispatchAndTrackingUniqueness() throws Exception {
        var options = send(staff1, "GET", "/shipments/options", null, 200);
        assertThat(options.get("companies").size()).isGreaterThanOrEqualTo(12);
        send(studentA, "GET", "/shipments/options", null, 403);

        String app1 = createShipment(studentA);
        String app2 = createShipment(studentA);
        String app3 = createShipment(studentA);

        send(staff1, "POST", "/shipments/" + app1 + "/acceptance", Map.of("verified", false), 400);
        var accepted = send(staff1, "POST", "/shipments/" + app1 + "/acceptance", Map.of("verified", true), 200);
        assertThat(accepted.get("shipmentStatus").asText()).isEqualTo("ACCEPTED");
        // Same staff retry -> idempotent 200
        var retryAccept = send(staff1, "POST", "/shipments/" + app1 + "/acceptance", Map.of("verified", true), 200);
        assertThat(retryAccept.get("acceptedAt")).isEqualTo(accepted.get("acceptedAt"));
        // Different staff -> 409
        send(staff2, "POST", "/shipments/" + app1 + "/acceptance", Map.of("verified", true), 409);

        // Tracking validation
        send(
                staff1,
                "POST",
                "/shipments/" + app1 + "/dispatch",
                Map.of("companyId", "1", "trackingNo", "SF 123", "verified", true),
                400);
        String track = "TRK-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        var dispatched =
                send(
                        staff1,
                        "POST",
                        "/shipments/" + app1 + "/dispatch",
                        Map.of("companyId", "1", "trackingNo", " " + track.toLowerCase(Locale.ROOT) + " ", "verified", true),
                        200);
        assertThat(dispatched.get("shipmentStatus").asText()).isEqualTo("DISPATCHED");
        assertThat(dispatched.get("trackingNo").asText()).isEqualTo(track);
        // Same app retry with identical company & tracking -> 200
        var retryDisp =
                send(
                        staff1,
                        "POST",
                        "/shipments/" + app1 + "/dispatch",
                        Map.of("companyId", "1", "trackingNo", track, "verified", true),
                        200);
        assertThat(retryDisp.get("dispatchedAt")).isEqualTo(dispatched.get("dispatchedAt"));

        // Another app with same company + tracking -> 409; different company + same tracking -> 200
        send(staff1, "POST", "/shipments/" + app2 + "/acceptance", Map.of("verified", true), 200);
        send(
                staff1,
                "POST",
                "/shipments/" + app2 + "/dispatch",
                Map.of("companyId", "1", "trackingNo", track, "verified", true),
                409);
        send(
                staff1,
                "POST",
                "/shipments/" + app2 + "/dispatch",
                Map.of("companyId", "2", "trackingNo", track, "verified", true),
                200);

        // Dispatched cannot be cancelled (Flow 07)
        send(staff1, "POST", "/shipments/" + app1 + "/cancellation", Map.of("cancelReason", "尝试取消"), 409);
        send(studentA, "POST", "/shipments/" + app1 + "/cancellation", Map.of(), 409);
        // Unaccepted cannot be dispatched
        send(
                staff1,
                "POST",
                "/shipments/" + app3 + "/dispatch",
                Map.of("companyId", "1", "trackingNo", "UNACC-1", "verified", true),
                409);
    }

    @Test
    void phasedCancellationAndConcurrency() throws Exception {
        String appStudent = createShipment(studentA);
        send(studentB, "POST", "/shipments/" + appStudent + "/cancellation", Map.of(), 403);
        send(staff1, "POST", "/shipments/" + appStudent + "/cancellation", Map.of("cancelReason", "越阶段取消"), 409);
        var stuCancelled =
                send(studentA, "POST", "/shipments/" + appStudent + "/cancellation", Map.of("cancelReason", "应被忽略"), 200);
        assertThat(stuCancelled.get("shipmentStatus").asText()).isEqualTo("CANCELLED");
        assertThat(stuCancelled.get("cancelMethod").asText()).isEqualTo("STUDENT_CANCEL");
        assertThat(stuCancelled.get("cancelReason").isNull()).isTrue();
        // Idempotent retry
        assertThat(send(studentA, "POST", "/shipments/" + appStudent + "/cancellation", Map.of(), 200).get("cancelledAt"))
                .isEqualTo(stuCancelled.get("cancelledAt"));

        // Staff cancel requires non-blank reason
        String appStaff = createShipment(studentA);
        send(staff1, "POST", "/shipments/" + appStaff + "/acceptance", Map.of("verified", true), 200);
        send(studentA, "POST", "/shipments/" + appStaff + "/cancellation", Map.of(), 409);
        send(staff1, "POST", "/shipments/" + appStaff + "/cancellation", Map.of("cancelReason", "   "), 400);
        var stfCancelled =
                send(staff1, "POST", "/shipments/" + appStaff + "/cancellation", Map.of("cancelReason", "  学生临时改寄  "), 200);
        assertThat(stfCancelled.get("cancelMethod").asText()).isEqualTo("STAFF_CANCEL");
        assertThat(stfCancelled.get("cancelReason").asText()).isEqualTo("学生临时改寄");

        // Concurrency 1: student cancel vs staff accept
        String race1 = createShipment(studentA);
        var fAccept =
                CompletableFuture.supplyAsync(
                        () -> raw(staff1, "POST", "/shipments/" + race1 + "/acceptance", Map.of("verified", true)).statusCode());
        int stuCancelCode = raw(studentA, "POST", "/shipments/" + race1 + "/cancellation", Map.of()).statusCode();
        assertThat(List.of(fAccept.join(), stuCancelCode)).containsExactlyInAnyOrder(200, 409);

        // Concurrency 2: staff cancel vs staff dispatch
        String race2 = createShipment(studentA);
        send(staff1, "POST", "/shipments/" + race2 + "/acceptance", Map.of("verified", true), 200);
        String raceTrack = "RACE-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        var fDisp =
                CompletableFuture.supplyAsync(
                        () ->
                                raw(
                                                staff1,
                                                "POST",
                                                "/shipments/" + race2 + "/dispatch",
                                                Map.of("companyId", "1", "trackingNo", raceTrack, "verified", true))
                                        .statusCode());
        int stfCancelCode =
                raw(staff2, "POST", "/shipments/" + race2 + "/cancellation", Map.of("cancelReason", "并发取消"))
                        .statusCode();
        assertThat(List.of(fDisp.join(), stfCancelCode)).containsExactlyInAnyOrder(200, 409);
    }

    @Test
    void correctionFieldEditAndAppendNote() throws Exception {
        String appNo = createShipment(studentA);

        // Unfinished: APPEND_NOTE rejected (409), no-op FIELD_EDIT rejected (400)
        send(
                staff1,
                "POST",
                "/shipments/" + appNo + "/corrections",
                Map.of("correctionType", "APPEND_NOTE", "correctionReason", "测试", "correctionNote", "说明"),
                409);
        send(
                staff1,
                "POST",
                "/shipments/" + appNo + "/corrections",
                Map.of("correctionType", "FIELD_EDIT", "correctionReason", "无变更", "senderName", "张同学"),
                400);

        // Valid FIELD_EDIT updating 2 fields
        var edited =
                send(
                        staff1,
                        "POST",
                        "/shipments/" + appNo + "/corrections",
                        Map.of(
                                "correctionType", "FIELD_EDIT",
                                "correctionReason", "学生现场核对地址和电话",
                                "recipientPhone", "13799998888",
                                "recipientAddress", "浙江省杭州市西湖区文三路100号"),
                        201);
        assertThat(edited.get("recipientPhone").asText()).isEqualTo("13799998888");
        assertThat(edited.get("recipientAddress").asText()).isEqualTo("浙江省杭州市西湖区文三路100号");
        assertThat(edited.at("/corrections/0/items").size()).isEqualTo(2);

        // Student and Admin details must NOT expose sensitive FIELD_EDIT items
        assertThat(send(studentA, "GET", "/shipments/" + appNo, null, 200).at("/corrections/0").has("items")).isFalse();
        assertThat(send(admin, "GET", "/shipments/" + appNo, null, 200).at("/corrections/0").has("items")).isFalse();

        // Dispatch, then test completed record rules
        send(staff1, "POST", "/shipments/" + appNo + "/acceptance", Map.of("verified", true), 200);
        String track = "CORR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        var dispatched =
                send(
                        staff1,
                        "POST",
                        "/shipments/" + appNo + "/dispatch",
                        Map.of("companyId", "3", "trackingNo", track, "verified", true),
                        200);
        // Completed record rejects FIELD_EDIT (409) and preserves original fields
        send(
                staff1,
                "POST",
                "/shipments/" + appNo + "/corrections",
                Map.of("correctionType", "FIELD_EDIT", "correctionReason", "尝试覆盖", "senderName", "篡改"),
                409);
        // Completed record requires correctionNote
        send(
                staff1,
                "POST",
                "/shipments/" + appNo + "/corrections",
                Map.of("correctionType", "APPEND_NOTE", "correctionReason", "补充", "correctionNote", "  "),
                400);
        // Valid APPEND_NOTE preserves dispatchedAt & main fields
        var appended =
                send(
                        staff1,
                        "POST",
                        "/shipments/" + appNo + "/corrections",
                        Map.of(
                                "correctionType", "APPEND_NOTE",
                                "correctionReason", "快递员复核备注",
                                "correctionNote", "已贴易碎标签并交接顺丰网点"),
                        201);
        assertThat(appended.get("dispatchedAt")).isEqualTo(dispatched.get("dispatchedAt"));
        assertThat(appended.get("senderName").asText()).isEqualTo("张同学");
        assertThat(appended.at("/corrections/0/correctionType").asText()).isEqualTo("APPEND_NOTE");
        assertThat(appended.at("/corrections/0/correctionNote").asText()).contains("易碎标签");
    }

    @Test
    void companyReferenceCheckAndStatisticsSource() throws Exception {
        String compId =
                send(admin, "POST", "/courier-companies", Map.of("companyName", "寄件引用测试公司"), 201)
                        .get("companyId")
                        .asText();
        assertThat(outboundCompanySource.hasReference(compId)).isFalse();

        String appDisp = createShipment(studentA);
        send(staff1, "POST", "/shipments/" + appDisp + "/acceptance", Map.of("verified", true), 200);
        send(
                staff1,
                "POST",
                "/shipments/" + appDisp + "/dispatch",
                Map.of(
                        "companyId", compId,
                        "trackingNo", "REF-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT),
                        "verified", true),
                200);
        assertThat(outboundCompanySource.hasReference(compId)).isTrue();
        // REQ-001 deletion check must reject referenced company
        assertThat(
                        send(admin, "POST", "/courier-companies/" + compId + "/deletion-check", null, 409)
                                .path("message")
                                .asText())
                .contains("寄件");

        // LOG-004-08 statistics check (inclusive UTC+08:00 date range, no PII in details)
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Shanghai"));
        var before = shipmentStatistics.count(today, today);
        // Appending correction note must not increase dispatched count
        send(
                staff1,
                "POST",
                "/shipments/" + appDisp + "/corrections",
                Map.of("correctionType", "APPEND_NOTE", "correctionReason", "统计核对", "correctionNote", "不增计数"),
                201);
        var after = shipmentStatistics.count(today, today);
        assertThat(after.dispatchedCount()).isEqualTo(before.dispatchedCount());

        var dispatchedItems = shipmentStatistics.dispatchedDetails(today, today);
        assertThat(dispatchedItems).anyMatch(item -> item.applicationNo().equals(appDisp));
        String serialized = json.writeValueAsString(dispatchedItems);
        assertThat(serialized).doesNotContain("张同学", "13911112222", "1158号");
    }
}
