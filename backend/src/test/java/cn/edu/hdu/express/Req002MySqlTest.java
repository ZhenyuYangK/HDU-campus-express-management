package cn.edu.hdu.express;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import cn.edu.hdu.express.common.exception.ApiException;
import cn.edu.hdu.express.repository.InboundRepository;
import cn.edu.hdu.express.service.InboundStatistics;
import cn.edu.hdu.express.service.ParcelOperations;
import cn.edu.hdu.express.service.ParcelOperations.Action;
import cn.edu.hdu.express.service.PickupCodeGenerator;
import cn.edu.hdu.express.service.StudentParcelPort;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.CompletableFuture;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnabledIfEnvironmentVariable(named = "REQ002_MYSQL_TEST", matches = "true")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class Req002MySqlTest {
    @DynamicPropertySource
    static void isolated(DynamicPropertyRegistry registry) {
        String url = System.getenv("SPRING_DATASOURCE_URL");
        if (url == null || !url.matches("jdbc:mysql://[^/?]+/campus_express_req002_test(?:\\?.*)?"))
            throw new IllegalStateException("必须使用独立的REQ-002测试库");
        registry.add("spring.datasource.url", () -> url);
    }

    @LocalServerPort int port;
    @Autowired JdbcTemplate db;
    @MockitoSpyBean InboundRepository repository;
    @Autowired InboundStatistics stats;
    @Autowired ParcelOperations operations;
    @Autowired TransactionTemplate transactions;
    @Autowired ObjectMapper json;
    @Autowired PasswordEncoder encoder;
    @MockitoBean StudentParcelPort students;
    @MockitoSpyBean PickupCodeGenerator codes;
    private final HttpClient http = HttpClient.newHttpClient();
    private String staff, other, admin, student;
    private static final String A = "13800000001", B = "13800000002";

    @BeforeAll
    void setup() throws Exception {
        assertThat(db.queryForObject("SELECT VERSION()", String.class)).startsWith("8.4.");
        String hash = encoder.encode("TestPass0");
        for (var user :
                List.of(
                        List.of("staff001", "staff", "13800000003"),
                        List.of("staff002", "staff", "13800000004"),
                        List.of("admin001", "admin", "13800000005"),
                        List.of("00100001", "student", A),
                        List.of("00100002", "student", B)))
            db.update(
                    "INSERT INTO"
                        + " account(account_no,account_name,bound_phone,password_hash,role_code,must_change_password)"
                        + " VALUES(?,?,?,?,?,0)",
                    user.get(0),
                    "样例人",
                    user.get(2),
                    hash,
                    user.get(1));
        staff = login("staff001");
        other = login("staff002");
        admin = login("admin001");
        student = login("00100001");
        var empty = send(staff, "/inbounds", null, 200);
        assertThat(empty.path("total").asInt(-1)).isZero();
        assertThat(empty.path("items").isArray()).isTrue();
        assertThat(empty.path("items").size()).isZero();
    }

    @BeforeEach
    void history() {
        when(students.history(anyString()))
                .thenReturn(new StudentParcelPort.History(List.of(), null));
    }

    private HttpResponse<String> raw(String cookie, String path, Object body) {
        try {
            var req =
                    HttpRequest.newBuilder(
                                    URI.create("http://localhost:" + port + "/api/v1" + path))
                            .timeout(Duration.ofSeconds(20))
                            .header("X-Request-Id", "req002-test");
            if (cookie != null) req.header("Cookie", cookie);
            if (body != null)
                req.header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
            return http.send(req.build(), HttpResponse.BodyHandlers.ofString());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private String login(String account) {
        var r = raw(null, "/sessions", Map.of("identifier", account, "password", "TestPass0"));
        assertThat(r.statusCode()).isEqualTo(200);
        return r.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];
    }

    private JsonNode send(String cookie, String path, Object body, int status) throws Exception {
        var r = raw(cookie, path, body);
        JsonNode node = json.readTree(r.body());
        assertThat(r.statusCode()).as("%s %s", path, node.path("message")).isEqualTo(status);
        assertThat(node.path("requestId").asText()).isEqualTo("req002-test");
        if (status >= 400) assertThat(node.path("data").isNull()).isTrue();
        return node.path("data");
    }

    private Map<String, Object> form(String tracking, String phone) {
        return new HashMap<>(
                Map.of(
                        "submissionId",
                        UUID.randomUUID().toString(),
                        "companyId",
                        "1",
                        "trackingNo",
                        tracking,
                        "receiverName",
                        "测试员",
                        "receiverPhone",
                        phone,
                        "locationCode",
                        "A-1"));
    }

    private String create(String tracking, String phone) throws Exception {
        return "/inbounds/"
                + send(staff, "/inbounds", form(tracking, phone), 201).get("inboundNo").asText();
    }

    private Map<String, Object> change(String field, String value, int version) {
        return new HashMap<>(
                Map.of(
                        "submissionId",
                        UUID.randomUUID().toString(),
                        "field",
                        field,
                        "value",
                        value,
                        "version",
                        version,
                        "reason",
                        "面单复核"));
    }


    @Test
    void ambiguousMatchAndLookupFailure() throws Exception {
        // Real accounts have unique phones. Exercise the defensive branch with two JDBC rows.
        var source = mock(JdbcTemplate.class);
        var phone = "13971000001";
        when(source.query(anyString(), org.mockito.ArgumentMatchers.<RowMapper<InboundRepository.Student>>any(),
                eq(phone))).thenReturn(List.of(
                        new InboundRepository.Student("1", "甲", phone),
                        new InboundRepository.Student("2", "乙", phone)));
        var lookup = new InboundRepository(source);
        doAnswer(call -> lookup.student(phone, true, true))
                .when(repository).student(phone, true, true);
        String path = create("AMBIGUOUS", phone);
        verify(source).query(anyString(), org.mockito.ArgumentMatchers.<RowMapper<InboundRepository.Student>>any(),
                eq(phone));
        var detail = send(staff, path, null, 200);
        assertThat(detail.at("/record/linkStatus").asText()).isEqualTo("待关联");
        assertThat(detail.has("studentNo")).isFalse();

        doThrow(new IllegalStateException("student lookup failed")).doCallRealMethod()
                .when(repository).student(A, true, true);
        var request = form("LOOKUP-FAIL", A);
        send(staff, "/inbounds", request, 500);
        assertThat(send(staff, "/inbounds?keyword=LOOKUP-FAIL", null, 200).path("total").asInt(-1)).isZero();
        assertThat(send(staff, "/inbounds", request, 201).path("linkStatus").asText()).isEqualTo("已关联");
    }

    @Test
    void failureBeforeCommitDoesNotLeaveReceipt() throws Exception {
        var request = form("COMMIT-FAIL", A);
        var key = request.get("submissionId").toString();
        doAnswer(call -> {
            call.callRealMethod();
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void beforeCommit(boolean readOnly) {
                    throw new IllegalStateException("injected before commit");
                }
            });
            return null;
        }).doCallRealMethod().when(repository).save(anyString(), eq("register"), eq(key), anyString());
        send(staff, "/inbounds", request, 500);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM inbound_record WHERE tracking_no='COMMIT-FAIL'",
                Integer.class)).isZero();
        assertThat(db.queryForObject("SELECT COUNT(*) FROM inbound_submission WHERE submission_id=?",
                Integer.class, key)).isZero();
        var receipt = send(staff, "/inbounds", request, 201);
        assertThat(send(staff, "/inbounds", request, 200)).isEqualTo(receipt);
    }

    @Test
    void listFailureAndFilterBoundaries() throws Exception {
        var path = create("Q".repeat(30), A);
        var item = send(staff, path, null, 200);
        assertThat(item.path("operator").asText()).isEqualTo("staff001");
        assertThat(item.at("/record/packageStatus").asText()).isEqualTo("PENDING_PICKUP");
        assertThat(item.at("/record/arrivedAt").asText()).endsWith("+08:00");
        assertThat(item.at("/record/returnInfo").isMissingNode()).isTrue();
        doThrow(new IllegalStateException("list read failed")).doCallRealMethod()
                .when(repository).search(any());
        String query = "/inbounds?keyword=" + "Q".repeat(30) + "&size=100";
        send(staff, query, null, 500);
        assertThat(send(staff, query, null, 200).path("total").asInt()).isOne();
        for (String filter : List.of("page=0", "size=0", "startDate=2026-12-31&endDate=2026-12-30"))
            send(staff, "/inbounds?" + filter, null, 400);
        send(staff, "/inbounds", form("Q".repeat(31), A), 400);
        var invalid = form("BAD-LOCATION", A);
        invalid.put("locationCode", "A-7");
        send(staff, "/inbounds", invalid, 400);
        assertThat(db.queryForObject(
                "SELECT COUNT(*) FROM inbound_record WHERE tracking_no IN (?,?)",
                Integer.class, "Q".repeat(31), "BAD-LOCATION")).isZero();
        assertThat(send(staff, path, null, 200)).isEqualTo(item);
    }

    @Test
    void linkAndReturnPreconditions() throws Exception {
        String linked = create("ALREADY-LINKED", A);
        String pending = create("RETURN-ONLY", "13971000002");
        var link = Map.of("submissionId", "link-pre", "version", 0,
                "confirmed", true, "studentNo", "00100001");
        send(staff, linked + "/link", link, 409);
        var start = new HashMap<String, Object>(Map.of(
                "submissionId", "missing-destination", "version", 0, "returnReason", "包装破损"));
        send(staff, pending + "/returns", start, 400);
        start.put("returnDestination", "退回寄件人");
        start.put("returnReason", "学生拒收");
        send(staff, pending + "/returns", start, 400);
        assertThat(send(staff, pending, null, 200).at("/record/returnInfo").isMissingNode()).isTrue();
        start.put("returnReason", "包装破损");
        send(admin, pending + "/returns", start, 403);
        send(staff, pending + "/returns", start, 201);
        var retry = new HashMap<String, Object>(link);
        retry.put("version", 1);
        send(staff, pending + "/link", retry, 409);
        var result = send(staff, pending, null, 200);
        assertThat(result.at("/record/linkStatus").asText()).isEqualTo("待关联");
        assertThat(result.at("/record/returnInfo/refusalRequestNo").isMissingNode()).isTrue();
        assertThat(result.at("/record/returnInfo/returnSource").asText()).isEqualTo("人工异常");
    }

    @Test
    void unicodeAndLiteralKeywordSearch() throws Exception {
        String name = "校_!园" + "𠮷".repeat(46);
        var body = form("KWD-09001", "13968888001");
        body.put("receiverName", name);
        String no = send(staff, "/inbounds", body, 201).get("inboundNo").asText();
        for (String word : List.of("校_!园", "𠮷", name, " kwd-09001 ", "9688880")) {
            String query = "/inbounds?keyword=" + java.net.URLEncoder.encode(
                    word, java.nio.charset.StandardCharsets.UTF_8);
            var staffList = send(staff, query + "&pendingOnly=true", null, 200);
            assertThat(staffList.get("total").asLong()).isOne();
            assertThat(staffList.at("/items/0/inboundNo").asText()).isEqualTo(no);
            var adminList = send(admin, query, null, 200);
            assertThat(adminList.at("/items/0/receiverName").asText()).isEqualTo("校*");
            assertThat(adminList.toString()).doesNotContain("13968888001", name);
        }
        var tooLong = java.net.URLEncoder.encode(name + "字", java.nio.charset.StandardCharsets.UTF_8);
        send(staff, "/inbounds?keyword=" + tooLong, null, 400);
        send(admin, "/inbounds?keyword=" + "a".repeat(51), null, 400);
        assertThat(send(staff, "/inbounds?keyword=%25_", null, 200).path("total").asInt()).isZero();
    }

    @Test
    void competingCodesAndNumberExhaustion() throws Exception {
        var second = form("CODE-RACE-B", B);
        second.put("companyId", "2");
        doReturn("K1Q91Z", "K1Q91Z", "K1Q92Z").when(codes).next(null);
        var first = CompletableFuture.supplyAsync(
                () -> raw(staff, "/inbounds", form("CODE-RACE-A", A)));
        var secondResult = send(other, "/inbounds", second, 201);
        var firstResult = first.join();
        assertThat(firstResult.statusCode()).isEqualTo(201);
        assertThat(List.of(json.readTree(firstResult.body()).at("/data/pickupCode").asText(),
                secondResult.get("pickupCode").asText())).containsExactlyInAnyOrder("K1Q91Z", "K1Q92Z");
        assertThat(db.queryForObject(
                "SELECT COUNT(*) FROM inbound_record WHERE tracking_no LIKE 'CODE-RACE-%'",
                Integer.class)).isEqualTo(2);

        // Exercise the daily limit without modifying the sequence used by other tests.
        transactions.executeWithoutResult(tx -> {
            LocalDate day = LocalDate.of(2099, 12, 31);
            db.update("INSERT INTO inbound_daily_sequence(kind,business_day,last_no) VALUES('RK',?,999998)", day);
            assertThat(repository.number("RK", day)).isEqualTo("RK20991231999999");
            assertThatThrownBy(() -> repository.number("RK", day))
                    .isInstanceOf(ApiException.class).hasMessageContaining("已用尽");
            assertThat(repository.number("TJ", day)).isEqualTo("TJ20991231000001");
            tx.setRollbackOnly();
        });
    }

    @Test
    void terminalSaveRaceAndReadFailure() throws Exception {
        String path = create("END-VERSION", A);
        var started = send(staff, path + "/returns", Map.of(
                "submissionId", "end-version", "version", 0,
                "returnReason", "包装破损", "returnDestination", "退回原快递公司"), 201);
        String target = "/returns/" + started.get("returnNo").asText();
        var completion = Map.of("submissionId", "handoff", "version", 1, "handedOver", true);
        var receipt = send(other, target + "/completion", completion, 200);
        send(staff, target + "/corrections", change("returnDestination", "退回寄件人", 1), 409);
        send(staff, path + "/corrections", change("receiverName", "旧编辑", 1), 409);
        var note = Map.of("submissionId", "end-note", "version", 2, "reason", "复核", "note", "核实交接");
        send(staff, target + "/corrections", note, 201);
        send(staff, target + "/corrections", note, 200);
        assertThat(send(other, target + "/completion", completion, 200)).isEqualTo(receipt);
        when(students.history(anyString())).thenThrow(new IllegalStateException("history unavailable"))
                .thenReturn(new StudentParcelPort.History(List.of(), null));
        send(staff, path, null, 500);
        var result = send(staff, path, null, 200);
        assertThat(result.at("/record/returnInfo/returnDestination").asText()).isEqualTo("退回原快递公司");
        assertThat(result.at("/record/returnInfo/completedAt")).isEqualTo(receipt.get("eventTime"));
        assertThat(result.at("/record/version").asInt()).isEqualTo(3);
        assertThat(result.get("corrections").size()).isOne();
        assertThat(result.at("/corrections/0/note").asText()).isEqualTo("核实交接");
        assertThat(send(admin, path, null, 200).toString()).doesNotContain("核实交接", "复核");
    }

    @Test
    void ownedTransitionsAndWithdrawalRace() throws Exception {
        String path = create("WITHDRAW", A);
        String no = path.substring("/inbounds/".length());
        String owner =
                db.queryForObject(
                        "SELECT account_id FROM account WHERE bound_phone=?", String.class, A);
        String otherStudent =
                db.queryForObject(
                        "SELECT account_id FROM account WHERE bound_phone=?", String.class, B);
        assertThat(operations.owned(owner, 1, 100)).anyMatch(p -> p.inboundNo().equals(no));
        assertThat(operations.owned(otherStudent, 1, 100)).noneMatch(p -> p.inboundNo().equals(no));
        assertThatThrownBy(
                        () ->
                                transactions.executeWithoutResult(
                                        t -> operations.lockOwned(no, otherStudent)))
                .isInstanceOf(ApiException.class);
        transactions.executeWithoutResult(
                t -> {
                    assertThat(operations.lockOwned(no, owner).phoneSuffix()).isEqualTo("0001");
                    operations.apply(no, owner, 0, Action.REFUSE);
                });
        var pending =
                CompletableFuture.supplyAsync(
                        () ->
                                raw(
                                                staff,
                                                path + "/refusals/JS-03/returns",
                                                Map.of(
                                                        "submissionId",
                                                        "vs-withdraw",
                                                        "version",
                                                        1,
                                                        "returnDestination",
                                                        "退回寄件人"))
                                        .statusCode());
        boolean withdrawn;
        try {
            transactions.executeWithoutResult(t -> operations.apply(no, owner, 1, Action.WITHDRAW));
            withdrawn = true;
        } catch (ApiException e) {
            assertThat(e.status().value()).isEqualTo(409);
            withdrawn = false;
        }
        assertThat(pending.join()).isEqualTo(withdrawn ? 409 : 201);
        var current = send(staff, path, null, 200).path("record");
        assertThat(current.get("version").asLong()).isEqualTo(2);
        assertThat(current.get("packageStatus").asText())
                .isEqualTo(withdrawn ? "PENDING_PICKUP" : "RETURNING");
        assertThat(current.has("returnInfo")).isEqualTo(!withdrawn);
        if (withdrawn) {
            transactions.executeWithoutResult(t -> operations.apply(no, owner, 2, Action.PICK_UP));
            send(staff, path + "/corrections", change("receiverName", "旧提交", 2), 409);
        }
    }

    @Test
    void datesStatisticsAndPaging() throws Exception {
        var day = LocalDate.of(2024, 2, 29);
        var before = stats.count(day, day.plusDays(1));
        create("EDGE-A", "13933333333");
        create("EDGE-B", B);
        create("EDGE-C", B);
        db.update(
                "UPDATE inbound_record SET arrived_at='2024-02-29 00:00:00' WHERE tracking_no IN"
                        + " ('EDGE-A','EDGE-B')");
        db.update(
                "UPDATE inbound_record SET arrived_at='2024-03-01 00:00:00' WHERE"
                        + " tracking_no='EDGE-C'");
        var result = stats.count(day, day.plusDays(1));
        assertThat(result.arrivals()).isEqualTo(2);
        assertThat(result.currentPending()).isEqualTo(before.currentPending() + 3);
        String query = "/inbounds?startDate=2024-02-29&endDate=2024-02-29&keyword=EDGE&size=1";
        var first = send(staff, query, null, 200);
        assertThat(first.path("total").asInt()).isEqualTo(2);
        assertThat(first.at("/items/0/trackingNo").asText()).isEqualTo("EDGE-B");
        assertThat(send(staff, query + "&page=2", null, 200).at("/items/0/trackingNo").asText())
                .isEqualTo("EDGE-A");
        assertThat(send(staff, query + "&pendingOnly=true", null, 200).path("total").asInt())
                .isOne();
        send(staff, "/inbounds?startDate=2025-02-29&endDate=2025-03-02", null, 400);
    }

    @Test
    void companyDeleteAndRegister() throws Exception {
        String id =
                send(admin, "/courier-companies", Map.of("companyName", "并发公司"), 201)
                        .path("companyId")
                        .asText();
        var body = form("DELETION", B);
        body.put("companyId", id);
        var registration =
                CompletableFuture.supplyAsync(() -> raw(staff, "/inbounds", body).statusCode());
        boolean deleted;
        try {
            deleted = db.update("DELETE FROM courier_company WHERE company_id=?", id) == 1;
        } catch (org.springframework.dao.DataIntegrityViolationException ex) {
            deleted = false;
        }
        assertThat(registration.join()).isEqualTo(deleted ? 404 : 201);
        assertThat(
                        db.queryForObject(
                                "SELECT COUNT(*) FROM inbound_record WHERE company_id=?",
                                Integer.class,
                                id))
                .isEqualTo(deleted ? 0 : 1);
    }

    @Test
    void versionAndRollback() throws Exception {
        String path = create("VALIDATE", A);
        for (Object v : List.of(0.1, "0", -1)) {
            var input = change("receiverName", "新姓名", 0);
            input.put("version", v);
            send(staff, path + "/corrections", input, 400);
        }
        assertThat(
                        send(staff, path + "/corrections", change("receiverName", "测试员", 0), 200)
                                .path("changed")
                                .asBoolean())
                .isFalse();
        var bad = form("FAIL-LINK", A);
        // Reject only new links in this isolated schema, without server-level trigger privileges.
        long last = db.queryForObject(
                "SELECT COALESCE(MAX(inbound_id),0) FROM package_account_link", Long.class);
        db.execute("ALTER TABLE package_account_link ADD CONSTRAINT test_link_failure"
                + " CHECK (inbound_id <= " + last + ")");
        try {
            send(staff, "/inbounds", bad, 500);
            assertThat(
                            db.queryForObject(
                                    "SELECT COUNT(*) FROM inbound_record WHERE"
                                            + " tracking_no='FAIL-LINK'",
                                    Integer.class))
                    .isZero();
        } finally {
            db.execute("ALTER TABLE package_account_link DROP CHECK test_link_failure");
        }
        send(staff, "/inbounds", bad, 201);
    }

    @Test
    void permissionsAndQueries() throws Exception {
        send(null, "/inbounds", null, 401);
        send(admin, "/inbounds", form("ADMIN", A), 403);
        send(student, "/inbounds", null, 403);
        send(staff, "/storage-locations", null, 403);
        assertThat(send(staff, "/inbounds/options", null, 200).get("locations").size())
                .isEqualTo(72);
        String path = create("  001a-b ", A);
        var d = send(staff, path, null, 200);
        assertThat(d.at("/record/trackingNo").asText()).isEqualTo("001A-B");
        assertThat(d.path("studentNo").asText()).isEqualTo("00100001");
        assertThat(d.at("/record/receiverPhone").asText()).isEqualTo(A);
        assertThat(d.path("pickupCode").asText()).matches("[A-Z0-9]{6}");
        assertThat(send(admin, path, null, 200).toString())
                .doesNotContain(A, "pickupCode", "studentNo")
                .contains("138****0001");
        var page = send(staff, "/inbounds?keyword=001a-b&page=1&size=2", null, 200);
        assertThat(page.path("total").asInt()).isEqualTo(1);
        assertThat(page.toString()).contains("测*").doesNotContain(A);
        assertThat(send(staff, "/inbounds?keyword=%25", null, 200).path("total").asInt()).isZero();
        send(staff, "/inbounds?startDate=2026-12-10", null, 400);
        send(staff, "/inbounds?size=101", null, 400);
        send(staff, "/inbounds/RK20261217000000", null, 404);
        send(staff, "/inbounds/invalid", null, 400);
        send(
                staff,
                "/returns/invalid/completion",
                Map.of("submissionId", "invalid", "version", 0, "handedOver", true),
                400);
        var emptyName = form("BADNAME", A);
        emptyName.put("receiverName", " ");
        send(staff, "/inbounds", emptyName, 400);
        send(staff, "/inbounds", form("AA B", A), 400);
        send(staff, "/inbounds", form("AA", " " + A), 400);
    }

    @Test
    void duplicateAndConcurrency() throws Exception {
        var f = form("RACE", A);
        var a = CompletableFuture.supplyAsync(() -> raw(staff, "/inbounds", f).statusCode());
        var z = raw(other, "/inbounds", form("race", B));
        assertThat(List.of(a.join(), z.statusCode())).containsExactlyInAnyOrder(201, 409);
        var hit = send(staff, "/inbounds/check?companyId=1&trackingNo=RACE", null, 200);
        String path =
                "/inbounds/" + hit.at("/open/inboundNo").asText() + "/duplicate-confirmations";
        for (boolean flag : List.of(true, false))
            send(
                    staff,
                    path,
                    Map.of(
                            "submissionId",
                            "dup" + flag,
                            "companyId",
                            "1",
                            "trackingNo",
                            "race",
                            "isDuplicate",
                            flag),
                    201);
        assertThat(
                        db.queryForObject(
                                "SELECT COUNT(*) FROM inbound_record WHERE tracking_no='RACE'",
                                Integer.class))
                .isOne();
        var otherCompany = form("race", A);
        otherCompany.put("companyId", "2");
        send(staff, "/inbounds", otherCompany, 201);
    }

    @Test
    void idempotencyAndCodeRetry() throws Exception {
        var body = form("RETRY", A);
        var receipt = send(staff, "/inbounds", body, 201);
        assertThat(send(staff, "/inbounds", body, 200)).isEqualTo(receipt);
        body.put("trackingNo", "NEW");
        send(staff, "/inbounds", body, 409);
        String used = receipt.path("pickupCode").asText();
        doReturn(used, "Z9Z9Z9").when(codes).next(null);
        assertThat(send(staff, "/inbounds", form("COLLIDE", B), 201).get("pickupCode").asText())
                .isEqualTo("Z9Z9Z9");
        doReturn(used).when(codes).next(null);
        send(staff, "/inbounds", form("EXHAUST", A), 500);
        assertThat(
                        db.queryForObject(
                                "SELECT COUNT(*) FROM inbound_record WHERE tracking_no='EXHAUST'",
                                Integer.class))
                .isZero();
    }

    @Test
    void manualReturnAndReentry() throws Exception {
        var begin = LocalDate.of(2000, 1, 1);
        var end = LocalDate.of(2100, 1, 1);
        var before = stats.count(begin, end);
        String path = create("RETURN", "13700000000");
        String old = send(staff, path, null, 200).get("pickupCode").asText();
        var start =
                new HashMap<String, Object>(
                        Map.of(
                                "submissionId",
                                "manual",
                                "version",
                                0,
                                "returnReason",
                                "其他",
                                "returnDestination",
                                "退回寄件人"));
        send(staff, path + "/returns", start, 400);
        start.put("reasonDetail", "包装核实");
        var ret = send(staff, path + "/returns", start, 201);
        assertThat(ret.get("returnNo").asText()).matches("TJ[0-9]{14}");
        assertThat(send(staff, path + "/returns", start, 200)).isEqualTo(ret);
        String r = "/returns/" + ret.path("returnNo").asText();
        send(staff, path + "/corrections", change("receiverPhone", B, 1), 409);
        send(staff, r + "/corrections", change("returnReason", "学生拒收", 1), 400);
        send(staff, r + "/corrections", change("returnDestination", "退回原快递公司", 1), 201);
        var done = Map.of("submissionId", "end", "version", 2, "handedOver", true);
        send(
                other,
                r + "/completion",
                Map.of("submissionId", "end", "version", 2, "handedOver", false),
                400);
        assertThat(send(other, r + "/completion", done, 200).path("packageStatus").asText())
                .isEqualTo("RETURNED");
        send(other, r + "/completion", done, 200);
        var after = stats.count(begin, end);
        assertThat(after.completedReturns()).isEqualTo(before.completedReturns() + 1);
        assertThat(after.currentPending()).isEqualTo(before.currentPending());
        var detail = send(staff, path, null, 200).at("/record/returnInfo");
        assertThat(detail.get("startedBy").asText()).isEqualTo("staff001");
        assertThat(detail.get("completedBy").asText()).isEqualTo("staff002");
        send(staff, path + "/corrections", change("receiverName", "新姓名", 3), 409);
        send(
                staff,
                path + "/corrections",
                Map.of("submissionId", "note", "version", 3, "note", "补记", "reason", "核对"),
                201);
        var again = form("RETURN", A);
        again.put("sameParcel", true);
        again.put("previousInboundNo", ret.get("inboundNo").asText());
        assertThat(send(staff, "/inbounds", again, 201).get("pickupCode").asText())
                .isNotEqualTo(old);
    }

    private void closeManual(String path) throws Exception {
        var started = send(staff, path + "/returns", Map.of(
                "submissionId", UUID.randomUUID().toString(), "version", 0,
                "returnReason", "错分错投", "returnDestination", "退回寄件人"), 201);
        send(other, "/returns/" + started.path("returnNo").asText() + "/completion", Map.of(
                "submissionId", UUID.randomUUID().toString(), "version", 1, "handedOver", true), 200);
    }

    @Test
    void chooseEarlierIndependentParcelAndRejectReusedHistory() throws Exception {
        String first = create("MULTI-OLD", A);
        String firstNo = send(staff, first, null, 200).at("/record/inboundNo").asText();
        closeManual(first);
        String second = create("MULTI-OLD", B);
        closeManual(second);
        var check = send(staff, "/inbounds/check?companyId=1&trackingNo=multi-old", null, 200);
        assertThat("/inbounds/" + check.at("/lastClosed/inboundNo").asText()).isEqualTo(second);

        var item = form("multi-old", A);
        item.put("sameParcel", true);
        item.put("previousInboundNo", firstNo);
        item.put("companyId", "2");
        send(staff, "/inbounds", item, 409);
        item.put("companyId", "1");
        item.put("trackingNo", "OTHER-TRACK");
        send(staff, "/inbounds", item, 409);
        item.put("trackingNo", "multi-old");
        var issued = send(staff, "/inbounds", item, 201);
        String third = "/inbounds/" + issued.path("inboundNo").asText();
        assertThat(send(staff, third, null, 200).path("previousInboundNo").asText()).isEqualTo(firstNo);
        assertThat(send(staff, "/inbounds", item, 200)).isEqualTo(issued);
        closeManual(third);
        item.put("submissionId", UUID.randomUUID().toString());
        var duplicate = raw(staff, "/inbounds", item);
        assertThat(duplicate.statusCode()).isEqualTo(409);
        assertThat(duplicate.body()).contains("已有后续入库");
        assertThat(send(staff, "/inbounds?keyword=MULTI-OLD", null, 200).path("total").asInt())
                .isEqualTo(3);
    }

    @Test
    void manualLinkAndCorrections() throws Exception {
        String path = create("LINK", "13600000000");
        send(staff, path + "/candidate", Map.of("studentNo", "00100001"), 409);
        db.update(
                """
                INSERT INTO account(account_no,account_name,bound_phone,password_hash,role_code)
                SELECT '00100003','测试生','13600000000',password_hash,'student' FROM account WHERE account_no='00100001'
                """);
        var before = send(staff, path, null, 200);
        var candidate = send(staff, path + "/candidate", Map.of("studentNo", "00100003"), 200);
        assertThat(candidate.get("matched").asBoolean()).isTrue();
        var link =
                Map.of(
                        "submissionId",
                        "link",
                        "studentNo",
                        "00100003",
                        "version",
                        0,
                        "confirmed",
                        true);
        db.update("UPDATE account SET bound_phone='13733333333' WHERE account_no='00100003'");
        send(staff, path + "/link", link, 409);
        db.update("UPDATE account SET bound_phone='13600000000' WHERE account_no='00100003'");
        var concurrent =
                CompletableFuture.supplyAsync(() -> raw(staff, path + "/link", link).statusCode());
        int second = raw(other, path + "/link", link).statusCode();
        assertThat(List.of(concurrent.join(), second)).containsExactlyInAnyOrder(200, 409);
        var after = send(staff, path, null, 200);
        assertThat(after.get("pickupCode")).isEqualTo(before.get("pickupCode"));
        assertThat(after.at("/record/arrivedAt")).isEqualTo(before.at("/record/arrivedAt"));
        send(staff, path + "/corrections", change("locationCode", "A-0", 1), 400);
        send(staff, path + "/corrections", change("receiverName", "新姓名", 1), 201);
        send(staff, path + "/corrections", change("receiverName", "过期", 1), 409);
        send(staff, path + "/corrections", change("locationCode", "L-6", 2), 201);
        create("OTHER", A);
        send(staff, path + "/corrections", change("trackingNo", "other", 3), 409);
        assertThat(send(staff, path, null, 200).path("corrections").size()).isEqualTo(2);
        assertThat(send(admin, path, null, 200).toString())
                .doesNotContain("beforeValue", "afterValue", "新姓名");
    }

    private String refused(String tracking) throws Exception {
        var path = create(tracking, A);
        db.update(
                "UPDATE inbound_record SET package_status='REFUSED_PENDING_RETURN' WHERE"
                        + " tracking_no=?",
                tracking);
        return path;
    }

    @Test
    void unchangedPhonePreviewFollowsExistingLinkEvenAfterReassignment() throws Exception {
        String linked = create("ORIGINAL-OWNER", A);
        String pending = create("LATE-OWNER", "13970000001");
        String originalId = db.queryForObject(
                "SELECT account_id FROM account WHERE account_no='00100001'", String.class);
        db.update("UPDATE account SET bound_phone='13970000001' WHERE account_no='00100001'");
        try {
            var late = send(staff, pending + "/candidate", Map.of("receiverPhone", "13970000001"), 200);
            assertThat(late.path("matched").asBoolean()).isFalse();
            assertThat(late.has("accountId")).isFalse();
            db.update("UPDATE account SET bound_phone=? WHERE account_no='00100002'", A);
            var current = send(staff, linked + "/candidate", Map.of("receiverPhone", A), 200);
            assertThat(current.path("accountId").asText()).isEqualTo(originalId);
            assertThat(current.path("maskedName").asText()).isEqualTo("样*");
            var edit = change("receiverPhone", A, 0);
            edit.put("expectedAccountId", originalId);
            assertThat(send(staff, linked + "/corrections", edit, 200).get("changed").asBoolean()).isFalse();
            var detail = send(staff, linked, null, 200);
            assertThat(detail.at("/record/version").asLong()).isZero();
            assertThat(detail.path("studentNo").asText()).isEqualTo("00100001");
            assertThat(detail.path("corrections").size()).isZero();
        } finally {
            db.update("UPDATE account SET bound_phone=? WHERE account_no='00100002'", B);
            db.update("UPDATE account SET bound_phone=? WHERE account_no='00100001'", A);
        }
    }

    @Test
    void candidateMustStillMatchWhenSaving() throws Exception {
        String path = create("REBIND", A);
        String candidatePhone = "13977770000";
        String owner = send(staff, path + "/candidate", Map.of("receiverPhone", B), 200)
                .path("accountId").asText();
        var edit = change("receiverPhone", B, 0);
        edit.put("expectedAccountId", owner);
        db.update("UPDATE account SET bound_phone=? WHERE account_no='00100002'", candidatePhone);
        try {
            send(staff, path + "/corrections", edit, 409);
            var unchanged = send(staff, path, null, 200);
            assertThat(unchanged.path("studentNo").asText()).isEqualTo("00100001");
            assertThat(unchanged.path("corrections").size()).isZero();
            assertThat(unchanged.at("/record/receiverPhone").asText()).isEqualTo(A);
            var preview = send(staff, path + "/candidate", Map.of("receiverPhone", B), 200);
            assertThat(preview.path("matched").asBoolean()).isFalse();
            edit.put("expectedAccountId", "NONE");
            edit.put("submissionId", UUID.randomUUID().toString());
            send(staff, path + "/corrections", edit, 201);
        } finally {
            db.update("UPDATE account SET bound_phone=? WHERE account_no='00100002'", B);
        }
        var corrected = send(staff, path, null, 200);
        assertThat(corrected.has("studentNo")).isFalse();
        assertThat(corrected.at("/record/linkStatus").asText()).isEqualTo("待关联");
        assertThat(corrected.at("/record/receiverPhone").asText()).isEqualTo(B);
        assertThat(corrected.at("/corrections/0/previousAccountId").isTextual()).isTrue();
    }

    @Test
    void rollbackAndTransfer() throws Exception {
        var path = refused("TRANSFER");
        var bad = change("receiverPhone", "13900000000", 0);
        bad.put("expectedAccountId", "NONE");
        send(staff, path + "/corrections", bad, 409);
        var change = change("receiverPhone", B, 0);
        String owner =
                send(staff, path + "/candidate", Map.of("receiverPhone", B), 200)
                        .path("accountId")
                        .asText();
        change.put("expectedAccountId", owner);
        when(students.endByCorrection(any(), any(), any(), any(), any()))
                .thenThrow(ApiException.conflict("模拟申请冲突"))
                .thenAnswer(
                        invocation -> {
                            assertThat(
                                            TransactionSynchronizationManager
                                                    .isActualTransactionActive())
                                    .isTrue();
                            return "JS-01";
                        });
        send(staff, path + "/corrections", change, 409);
        var original = send(staff, path, null, 200);
        assertThat(original.get("studentNo").asText()).isEqualTo("00100001");
        assertThat(original.path("corrections").size()).isZero();
        send(staff, path + "/corrections", change, 201);
        var updated = send(staff, path, null, 200);
        assertThat(updated.get("studentNo").asText()).isEqualTo("00100002");
        assertThat(updated.get("pickupCode")).isEqualTo(original.get("pickupCode"));
        assertThat(updated.at("/record/packageStatus").asText()).isEqualTo("PENDING_PICKUP");
        assertThat(updated.at("/corrections/0/newAccountId").asText()).isEqualTo(owner);
    }

    @Test
    void sameSubmissionAndTerminalRace() throws Exception {
        var body = form("DOUBLE", A);
        var first = CompletableFuture.supplyAsync(() -> raw(staff, "/inbounds", body));
        var second = raw(staff, "/inbounds", body);
        assertThat(List.of(first.join().statusCode(), second.statusCode()))
                .containsExactlyInAnyOrder(201, 200);
        var receipt = json.readTree(second.body()).path("data");
        assertThat(json.readTree(first.join().body()).path("data")).isEqualTo(receipt);
        String no = receipt.path("inboundNo").asText();
        String owner =
                db.queryForObject(
                        "SELECT account_id FROM account WHERE bound_phone=?", String.class, A);
        var ret =
                CompletableFuture.supplyAsync(
                        () ->
                                raw(
                                        other,
                                        "/inbounds/" + no + "/returns",
                                        Map.of(
                                                "submissionId",
                                                "pick-race",
                                                "version",
                                                0,
                                                "returnReason",
                                                "包装破损",
                                                "returnDestination",
                                                "退回寄件人")));
        boolean picked;
        try {
            transactions.executeWithoutResult(t -> operations.apply(no, owner, 0, Action.PICK_UP));
            picked = true;
        } catch (ApiException ex) {
            assertThat(ex.status().value()).isEqualTo(409);
            picked = false;
        }
        assertThat(ret.join().statusCode()).isEqualTo(picked ? 409 : 201);
        var row = send(staff, "/inbounds/" + no, null, 200).path("record");
        assertThat(row.path("packageStatus").asText())
                .isEqualTo(picked ? "PICKED_UP" : "RETURNING");
        assertThat(row.has("returnInfo")).isEqualTo(!picked);
        send(staff, "/inbounds/" + no + "/corrections", change("receiverName", "过期提交", 0), 409);
    }

    @Test
    void studentRefusalRollback() throws Exception {
        String path = refused("REFUSAL");
        String url = path + "/refusals/JS-02/returns";
        var data =
                Map.of(
                        "submissionId",
                        "reject",
                        "version",
                        0,
                        "returnDestination",
                        "退回寄件人",
                        "returnReason",
                        "包装破损");
        doThrow(ApiException.conflict("申请已撤回"))
                .doNothing()
                .when(students)
                .startReturn(any(), any(), eq("JS-02"), any());
        send(staff, url, data, 409);
        assertThat(send(staff, path, null, 200).at("/record/returnInfo").isMissingNode()).isTrue();
        String no = send(staff, url, data, 201).get("returnNo").asText();
        var done = Map.of("submissionId", "finish", "version", 1, "handedOver", true);
        doThrow(new IllegalStateException())
                .doNothing()
                .when(students)
                .finishReturn(any(), any(), eq("JS-02"), any());
        send(staff, "/returns/" + no + "/completion", done, 500);
        assertThat(send(staff, path, null, 200).at("/record/packageStatus").asText())
                .isEqualTo("RETURNING");
        send(staff, "/returns/" + no + "/completion", done, 200);
    }

    @Test
    void returnTimeBoundariesAndSource() throws Exception {
        // 与到站日错开，让错误地按到站时间或开始时间筛选也能被识别。
        for (String key : List.of("A", "B", "C")) {
            closeManual(create("WINDOW-" + key, A));
        }
        assertThat(db.update("""
                UPDATE inbound_record i JOIN return_record r ON i.inbound_id=r.inbound_id
                SET i.arrived_at='2024-02-27 12:00:00',
                    r.started_at=CASE i.tracking_no
                        WHEN 'WINDOW-A' THEN '2024-02-28 23:59:59'
                        WHEN 'WINDOW-B' THEN '2024-02-29 00:00:00'
                        ELSE '2024-03-01 00:00:00' END,
                    r.completed_at=CASE i.tracking_no
                        WHEN 'WINDOW-A' THEN '2024-02-29 00:00:00'
                        WHEN 'WINDOW-B' THEN '2024-02-29 23:59:59'
                        ELSE '2024-03-01 00:00:00' END
                WHERE i.tracking_no IN ('WINDOW-A','WINDOW-B','WINDOW-C')
                """)).isPositive();
        String query = "/inbounds?keyword=WINDOW-&startDate=2024-02-29&endDate=2024-02-29"
                + "&packageStatus=RETURNED&timeField=";
        for (var user : List.of(staff, admin)) {
            var started = send(user, query + "startedAt&returnSource=人工异常", null, 200);
            assertThat(started.required("total").asInt()).isOne();
            assertThat(started.at("/items/0/trackingNo").asText()).isEqualTo("WINDOW-B");
            var completed = send(user, query + "completedAt&returnSource=人工异常", null, 200);
            assertThat(completed.required("total").asInt()).isEqualTo(2);
            assertThat(completed.at("/items/0/trackingNo").asText()).isEqualTo("WINDOW-B");
            assertThat(completed.at("/items/1/trackingNo").asText()).isEqualTo("WINDOW-A");
            var excluded = send(user, query + "completedAt&returnSource=学生拒收", null, 200);
            assertThat(excluded.required("total").asInt()).isZero();
        }
    }

    @Test
    void duplicateAuditActorAndTime() throws Exception {
        String path = create("AUDIT-CONFIRM", A);
        var before = send(staff, path, null, 200);
        for (boolean same : List.of(true, false)) {
            var result = send(other, path + "/duplicate-confirmations", Map.of(
                    "submissionId", UUID.randomUUID().toString(), "companyId", "1",
                    "trackingNo", "AUDIT-CONFIRM", "isDuplicate", same), 201);
            var saved = db.queryForMap("""
                    SELECT a.account_no,d.confirmed_at
                    FROM inbound_duplicate_confirmation d JOIN account a ON a.account_id=d.confirmed_by
                    JOIN inbound_record i ON i.inbound_id=d.inbound_id
                    WHERE i.tracking_no='AUDIT-CONFIRM' AND d.is_duplicate=?
                    """, same);
            assertThat(saved.get("account_no")).isEqualTo("staff002");
            assertThat(saved.get("confirmed_at")).isEqualTo(
                    java.time.OffsetDateTime.parse(result.required("eventTime").asText()).toLocalDateTime());
        }
        assertThat(send(staff, path, null, 200)).isEqualTo(before);
    }

    @Test
    void linkReceiptHistorySurvivesCorrectionAndReplay() throws Exception {
        String path = create("AUDIT-LINK", "13689000001");
        db.update("""
                INSERT INTO account(account_no,account_name,bound_phone,password_hash,role_code)
                SELECT '00189123','核对员','13689000001',password_hash,'student'
                FROM account WHERE account_no='00100001'
                """);
        var preview = send(other, path + "/candidate", Map.of("studentNo", "00189123"), 200);
        assertThat(preview.required("maskedBoundPhone").asText()).isEqualTo("136****0001");
        assertThat(preview.toString()).doesNotContain("13689000001");
        var link = Map.of("submissionId", "link-t46", "version", 0,
                "studentNo", "00189123", "confirmed", true);
        var receipt = send(other, path + "/link", link, 200);
        assertThat(send(other, path + "/link", link, 200)).isEqualTo(receipt);
        var history = send(staff, path, null, 200).required("linkHistory");
        assertThat(history.size()).isEqualTo(2);
        assertThat(history.at("/0/linkStatus").asText()).isEqualTo("待关联");
        assertThat(history.at("/0/operator").asText()).isEqualTo("staff001");
        assertThat(history.at("/1/operator").asText()).isEqualTo("staff002");
        assertThat(history.at("/1/eventTime")).isEqualTo(receipt.required("eventTime"));
        var candidate = send(staff, path + "/candidate", Map.of("receiverPhone", B), 200);
        assertThat(candidate.has("maskedBoundPhone")).isFalse();
        var correction = change("receiverPhone", B, 1);
        correction.put("expectedAccountId", candidate.required("accountId").asText());
        send(staff, path + "/corrections", correction, 201);
        var changed = send(staff, path, null, 200);
        assertThat(changed.required("studentNo").asText()).isEqualTo("00100002");
        assertThat(changed.required("linkHistory")).isEqualTo(history);
        assertThat(send(admin, path, null, 200).has("linkHistory")).isFalse();
    }

    @Test
    void returnLookupAndCompletionOrder() throws Exception {
        String first = create("BYTIME-A", A);
        String second = create("BYTIME-B", B);
        String open = create("BYTIME-C", A);
        closeManual(first);
        closeManual(second);
        String tj = send(staff, first, null, 200).at("/record/returnInfo/returnNo").asText();
        assertThat(tj).matches("TJ[0-9]{14}");
        send(null, "/inbounds/" + tj, null, 401);
        send(student, "/inbounds/" + tj, null, 403);
        send(staff, "/inbounds/TJ123", null, 400);
        send(staff, "/inbounds/TJ20000101000000", null, 404);
        db.update("""
                UPDATE inbound_record i JOIN return_record r USING(inbound_id)
                SET i.arrived_at='2024-01-01 12:00:00', r.started_at='2024-01-02 12:00:00',
                    r.completed_at=IF(i.tracking_no='BYTIME-A','2024-01-04 12:00:00','2024-01-03 12:00:00')
                WHERE i.tracking_no IN ('BYTIME-A','BYTIME-B')
                """);
        String query = "/inbounds?keyword=BYTIME-&size=1";
        for (var user : List.of(staff, admin)) {
            assertThat(send(user, "/inbounds/" + tj, null, 200)).isEqualTo(send(user, first, null, 200));
            var found = send(user, "/inbounds?keyword=" + tj.toLowerCase(Locale.ROOT), null, 200);
            assertThat(found.required("total").asInt()).isOne();
            assertThat(found.at("/items/0/returnInfo/returnNo").asText()).isEqualTo(tj);
            assertThat(send(user, query, null, 200).at("/items/0/trackingNo").asText()).isEqualTo("BYTIME-C");
            int page = 0;
            for (String path : List.of(first, second, open)) {
                var rows = send(user, query + "&timeField=completedAt&page=" + ++page, null, 200);
                assertThat(rows.required("total").asInt()).isEqualTo(3);
                assertThat("/inbounds/" + rows.at("/items/0/inboundNo").asText()).isEqualTo(path);
            }
        }
        db.update("""
                UPDATE return_record r JOIN inbound_record i USING(inbound_id)
                SET r.completed_at='2024-01-04 12:00:00' WHERE i.tracking_no='BYTIME-B'
                """);
        assertThat(send(staff, query + "&timeField=completedAt", null, 200)
                .at("/items/0/trackingNo").asText()).isEqualTo("BYTIME-B");
    }
}
