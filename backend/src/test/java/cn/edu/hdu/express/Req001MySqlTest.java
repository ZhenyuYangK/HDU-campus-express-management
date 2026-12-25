package cn.edu.hdu.express;

import cn.edu.hdu.express.service.CompanyReferenceSource;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "EXPRESS_BOOTSTRAP_ADMIN_NO=admin001", "EXPRESS_BOOTSTRAP_ADMIN_NAME=验收管理员",
        "EXPRESS_BOOTSTRAP_ADMIN_PHONE=13000000001", "EXPRESS_BOOTSTRAP_ADMIN_PASSWORD=FixtureAdmin1"
})
@EnabledIfEnvironmentVariable(named = "REQ001_MYSQL_TEST", matches = "true")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class Req001MySqlTest {
    private static final String STUDENT = "00120001";
    private static final String PHONE = "13800000001";
    private static final String INITIAL = "Fixture123";
    private static final String LONG_PASSWORD = "Aa123456789012345678";
    private static final String ADMIN_PASSWORD = "FixtureAdmin2";

    @DynamicPropertySource
    static void isolatedDatabase(DynamicPropertyRegistry registry) {
        String url = System.getenv("SPRING_DATASOURCE_URL");
        if (url == null || !url.matches("jdbc:mysql://[^/?]+/campus_express_req001_test(?:\\?.*)?")) {
            throw new IllegalStateException("验收测试必须使用专用数据库campus_express_req001_test");
        }
        registry.add("spring.datasource.url", () -> url);
    }

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired TestClock clock;
    @Autowired PasswordEncoder encoder;
    private final AtomicBoolean failOutbound = TestBeans.FAIL_OUTBOUND;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final Browser admin = new Browser();

    @BeforeAll
    void prepare() throws Exception {
        assertThat(jdbc.queryForObject("SELECT VERSION()", String.class)).startsWith("8.4.");
        var initial = admin.login("admin001", "FixtureAdmin1", 200);
        assertThat(initial.path("mustChangePassword").asBoolean()).isTrue();
        assertThat(initial.path("role").asText()).isEqualTo("admin");
        admin.send("GET", "/accounts", null, 403);
        admin.send("PUT", "/accounts/current/password", Map.of("newPassword", ADMIN_PASSWORD), 200);
    }

    @Test
    void accountLifecycleAndSessionRevocation() throws Exception {
        var student = create(STUDENT, "示例学生", PHONE, "student");
        var staff = create("staff011", "员", "13800000002", "staff");
        var additionalAdmin = create("admin011", "管理员乙", "13800000003", "admin");
        String studentId = student.path("accountId").asText();

        assertThat(student.path("accountNo").asText()).isEqualTo(STUDENT);
        var page = admin.send("GET", "/accounts", null, 200);
        assertThat(page.path("items").toString()).contains("示*", "138****0001", "138****0002").doesNotContain(PHONE);
        admin.send("GET", "/accounts?size=101", null, 400);
        admin.send("GET", "/accounts?size=", null, 400);
        assertThat(errorField(400, "/accounts", account("staff022", "格式错配", "13800000004", "admin")))
                .isEqualTo("accountNo");
        assertThat(errorField(409, "/accounts", account(STUDENT, "号重复", "13800000004", "student")))
                .isEqualTo("accountNo");
        assertThat(errorField(409, "/accounts", account("00120002", "电话重复", PHONE, "student")))
                .isEqualTo("boundPhone");

        var studentBrowser = new Browser();
        assertThat(studentBrowser.login(STUDENT, INITIAL, 200).path("role").asText()).isEqualTo("student");
        String firstCookie = studentBrowser.cookie;
        var otherBrowser = new Browser();
        otherBrowser.login(PHONE, INITIAL, 200);
        studentBrowser.send("GET", "/accounts", null, 403);
        studentBrowser.send("GET", "/storage-locations", null, 403);
        studentBrowser.send("GET", "/sessions/current", null, 200);
        assertThat(studentBrowser.send("PUT", "/accounts/current/password", Map.of("newPassword", INITIAL), 400)
                .path("errors").get(0).path("field").asText()).isEqualTo("newPassword");
        for (String invalid : List.of("Aa12345", LONG_PASSWORD + "1", "abcdefgh", "12345678", "Aaa1 234", "Ａaa12345")) {
            studentBrowser.send("PUT", "/accounts/current/password", Map.of("newPassword", invalid), 400);
        }
        assertThat(studentBrowser.send("GET", "/sessions/current", null, 200).path("mustChangePassword").asBoolean()).isTrue();
        studentBrowser.send("PUT", "/accounts/current/password", Map.of("newPassword", "Aa123456"), 200);
        assertThat(studentBrowser.cookie).isNotEqualTo(firstCookie);
        otherBrowser.send("GET", "/sessions/current", null, 401);
        var stale = new Browser();
        stale.cookie = firstCookie;
        stale.send("GET", "/sessions/current", null, 401);
        otherBrowser.login(PHONE, "Aa123456", 200);
        studentBrowser.send("PUT", "/accounts/current/password",
                Map.of("oldPassword", "Wrong123", "newPassword", LONG_PASSWORD), 400);
        studentBrowser.send("PUT", "/accounts/current/password",
                Map.of("oldPassword", "Aa123456", "newPassword", LONG_PASSWORD, "accountId", staff.path("accountId").asText()), 400);
        studentBrowser.send("PUT", "/accounts/current/password",
                Map.of("oldPassword", "Aa123456", "newPassword", LONG_PASSWORD), 200);
        otherBrowser.send("GET", "/sessions/current", null, 401);

        var identity = getIdentity(studentId);
        assertThat(identity.get("accountName")).isEqualTo("示例学生");
        assertThat(identity.get("boundPhone")).isEqualTo(PHONE);
        studentBrowser.send("GET", "/accounts/" + studentId + "/identity", null, 403);
        studentBrowser.send("POST", "/accounts/" + studentId + "/password-reset",
                Map.of("identity", identity, "temporaryPassword", "FixtureTemp1"), 403);
        studentBrowser.send("PUT", "/accounts/" + studentId + "/bound-phone", Map.of(), 403);
        admin.send("POST", "/accounts/" + studentId + "/password-reset",
                Map.of("identity", Map.of("confirmed", false), "temporaryPassword", "FixtureTemp1"), 400);
        admin.send("POST", "/accounts/" + studentId + "/password-reset",
                Map.of("identity", identity, "temporaryPassword", LONG_PASSWORD), 400);
        studentBrowser.send("GET", "/sessions/current", null, 200);

        otherBrowser.login(PHONE, LONG_PASSWORD, 200);
        for (int i = 0; i < 5; i++) new Browser().login(i % 2 == 0 ? STUDENT : PHONE, "Wrong234", i == 4 ? 409 : 401);
        admin.send("POST", "/accounts/" + studentId + "/password-reset",
                Map.of("identity", identity, "temporaryPassword", "FixtureTemp2"), 200);
        assertThat(jdbc.queryForMap("SELECT failed_login_count, login_blocked_until FROM account WHERE account_no=?", STUDENT))
                .containsEntry("failed_login_count", 0).containsEntry("login_blocked_until", null);
        studentBrowser.send("GET", "/sessions/current", null, 401);
        otherBrowser.send("GET", "/sessions/current", null, 401);
        studentBrowser.login(STUDENT, LONG_PASSWORD, 401);
        assertThat(studentBrowser.login(STUDENT, "FixtureTemp2", 200).path("mustChangePassword").asBoolean()).isTrue();
        studentBrowser.send("PUT", "/accounts/current/password", Map.of("newPassword", "FixtureStudent3"), 200);

        admin.send("PUT", "/accounts/" + studentId + "/bound-phone", Map.of("identity", identity, "newPhone", "13800000002"), 409);
        admin.send("PUT", "/accounts/" + studentId + "/bound-phone", Map.of("identity", identity, "newPhone", " 13800000004"), 400);
        admin.send("PUT", "/accounts/" + studentId + "/bound-phone", Map.of("identity", identity, "newPhone", "23800000004"), 400);
        assertThat(getIdentity(studentId).get("boundPhone")).isEqualTo(PHONE);
        admin.send("PUT", "/accounts/" + studentId + "/bound-phone", Map.of("identity", identity, "newPhone", "13800000004"), 200);
        admin.send("PUT", "/accounts/" + studentId + "/bound-phone", Map.of("identity", identity, "newPhone", PHONE), 409);
        var oldNumber = new Browser();
        oldNumber.login(PHONE, "FixtureStudent3", 401);
        var newNumber = new Browser();
        assertThat(newNumber.login("13800000004", "FixtureStudent3", 200).path("accountId").asText()).isEqualTo(studentId);
        studentBrowser.send("DELETE", "/sessions/current", null, 200);
        studentBrowser.send("GET", "/sessions/current", null, 401);
        newNumber.send("GET", "/sessions/current", null, 200);

        var staffBrowser = new Browser();
        assertThat(staffBrowser.login("staff011", INITIAL, 200).path("accountId").asText()).isEqualTo(staff.path("accountId").asText());
        staffBrowser.send("PUT", "/accounts/current/password", Map.of("newPassword", "FixtureStaff3"), 200);
        staffBrowser.login("13800000002", "FixtureStaff3", 200);
        staffBrowser.send("POST", "/accounts", account("00120007", "越权", "13800000007", "student"), 403);
        staffBrowser.send("GET", "/courier-companies", null, 403);
        staffBrowser.send("GET", "/storage-locations", null, 403);

        var adminBrowser = new Browser();
        assertThat(adminBrowser.login("13800000003", INITIAL, 200).path("accountId").asText())
                .isEqualTo(additionalAdmin.path("accountId").asText());
        adminBrowser.send("PUT", "/accounts/current/password", Map.of("newPassword", "FixtureAdmin3"), 200);
        adminBrowser.login("admin011", "FixtureAdmin3", 200);
        adminBrowser.send("GET", "/accounts", null, 200);
    }

    @Test
    void loginLimitExpiresAndCountsAcrossIdentifiersConcurrently() throws Exception {
        String number = "00123456";
        String phone = "13910000001";
        create(number, "并发验收", phone, "student");
        var browser = new Browser();
        browser.login(" " + number, INITIAL, 400);
        browser.login(number, "Ａaa12345", 400);
        browser.send("POST", "/sessions", Map.of("identifier", number), 400);
        browser.send("POST", "/sessions", Map.of("identifier", 13910000001L, "password", INITIAL), 400);
        browser.login("Staff011", INITIAL, 400);

        var attacks = IntStream.range(0, 5).mapToObj(i -> CompletableFuture.supplyAsync(() ->
                raw("POST", "/sessions", Map.of("identifier", i % 2 == 0 ? number : phone, "password", "Wrong123"), null, null)
                        .statusCode())).toList();
        assertThat(attacks.stream().map(CompletableFuture::join).sorted().toList()).containsExactly(401, 401, 401, 401, 409);
        browser.login(phone, INITIAL, 409);
        clock.advance(Duration.ofMinutes(5).minusNanos(1000));
        browser.login(phone, INITIAL, 409);
        clock.advance(Duration.ofNanos(1000));
        browser.login(phone, "Wrong456", 401);
        assertThat(jdbc.queryForObject("SELECT failed_login_count FROM account WHERE account_no=?", Integer.class, number)).isEqualTo(1);
        browser.login(number, INITIAL, 200);
        assertThat(jdbc.queryForObject("SELECT failed_login_count FROM account WHERE account_no=?", Integer.class, number)).isZero();
    }

    @Test
    void databaseRejectsConcurrentDuplicateAccounts() {
        var jobs = IntStream.range(0, 2).mapToObj(i -> CompletableFuture.supplyAsync(() ->
                raw("POST", "/accounts", account("00120900", "重复测试", "1391000010" + i, "student"), admin.cookie, null)
                        .statusCode())).toList();
        assertThat(jobs.stream().map(CompletableFuture::join).sorted().toList()).containsExactly(201, 409);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM account WHERE account_no='00120900'", Integer.class)).isEqualTo(1);
    }

    @Test
    void companyReferenceChecksAndLocations() throws Exception {
        assertThat(admin.send("GET", "/storage-locations", null, 200).path("items").size()).isEqualTo(72);
        var expected = IntStream.rangeClosed('A', 'L').boxed()
                .flatMap(zone -> IntStream.rangeClosed(1, 6).mapToObj(floor -> (char) zone.intValue() + "-" + floor)).toList();
        assertThat(json.convertValue(admin.send("GET", "/storage-locations", null, 200).path("items"), String[].class))
                .containsExactlyElementsOf(expected);
        admin.send("POST", "/storage-locations", Map.of(), 405);
        var one = company("　甲 ");
        assertThat(one.path("companyName").asText()).isEqualTo("甲");
        var longName = "仓".repeat(50);
        String longId = company(longName).path("companyId").asText();
        admin.send("POST", "/courier-companies", Map.of("companyName", longName + "库"), 400);
        admin.send("POST", "/courier-companies", Map.of("companyName", "　\t"), 400);
        company("Cafe");
        admin.send("POST", "/courier-companies", Map.of("companyName", "CAFÉ"), 409);
        var races = IntStream.range(0, 2).mapToObj(i -> CompletableFuture.supplyAsync(() ->
                raw("POST", "/courier-companies", Map.of("companyName", i == 0 ? "Express" : "express"), admin.cookie, null)
                        .statusCode())).toList();
        assertThat(races.stream().map(CompletableFuture::join).sorted().toList()).containsExactly(201, 409);
        String oneId = one.path("companyId").asText();
        create("staff093", "历史经办员", "13800000093", "staff");
        jdbc.update("""
                INSERT INTO inbound_record(inbound_no,company_id,tracking_no,receiver_name,receiver_phone,
                    location_code,pickup_code,arrived_at,inbound_operator_id,package_status)
                SELECT 'RK20261217000001',?,'TEST-01','样例','13800000000','A-1','AB1234',NOW(),account_id,'RETURNED'
                FROM account WHERE account_no='staff093'
                """, oneId);
        jdbc.update("""
                INSERT INTO package_account_link(inbound_id)
                SELECT inbound_id FROM inbound_record WHERE inbound_no='RK20261217000001'
                """);
        jdbc.update("""
                INSERT INTO return_record(return_no,inbound_id,return_source,return_reason,return_destination,
                    started_at,started_by,completed_at,handler_id)
                SELECT 'TJ20261217000001',inbound_id,'人工异常','包装破损','退回寄件人',
                    arrived_at,inbound_operator_id,arrived_at,inbound_operator_id
                FROM inbound_record WHERE inbound_no='RK20261217000001'
                """);
        var renamed = admin.send("PUT", "/courier-companies/" + oneId, Map.of("companyName", "乙"), 200);
        assertThat(renamed.path("companyId").asText()).isEqualTo(oneId);
        assertThat(jdbc.queryForObject("""
                SELECT c.company_name FROM inbound_record r JOIN courier_company c USING (company_id)
                WHERE c.company_id=?
                """, String.class, oneId)).isEqualTo("乙");
        admin.send("PUT", "/courier-companies/" + oneId, Map.of("companyName", longName), 409);
        admin.send("PUT", "/courier-companies/" + oneId, Map.of("companyName", " "), 400);
        admin.send("PUT", "/courier-companies/" + oneId, Map.of("companyName", longName + "库"), 400);

        failOutbound.set(true);
        try {
            assertThat(admin.full("POST", precheck(oneId), null, 409, null).path("message").asText()).contains("收件");
            assertThat(admin.full("POST", precheck(longId), null, 500, null).path("message").asText()).contains("寄件");
        } finally {
            failOutbound.set(false);
        }
        String token = admin.send("POST", precheck(longId), null, 200).path("confirmation").asText();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM courier_company WHERE company_id=?", Integer.class, longId)).isEqualTo(1);
        create("00120093", "历史寄件学生", "13800000193", "student");
        jdbc.update("""
                INSERT INTO shipment_application(application_no,submit_token,applicant_account_id,shipment_status,
                    sender_name,sender_phone,recipient_name,recipient_phone,recipient_address,item_description,
                    submitted_at,accepted_by_account_id,accepted_at,company_id,tracking_no,dispatched_by_account_id,dispatched_at)
                SELECT 'JJ20261224000001','req001-tok-1',stu.account_id,'DISPATCHED',
                    '寄件样例','13800000193','收件样例','13900000193','杭州市钱塘区样例路1号','测试书本',
                    NOW(),stf.account_id,NOW(),?,'SHIP-01',stf.account_id,NOW()
                FROM account stu JOIN account stf ON stf.account_no='staff093'
                WHERE stu.account_no='00120093'
                """, longId);
        assertThat(admin.full("DELETE", "/courier-companies/" + longId, null, 409, token).path("message").asText()).contains("寄件");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM courier_company WHERE company_id=?", longId))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThat(admin.full("POST", precheck(longId), null, 409, null).path("message").asText()).contains("寄件");
        String unused = company("无引用").path("companyId").asText();
        String unusedPath = "/courier-companies/" + unused;
        String confirmation = admin.send("POST", precheck(unused), null, 200).path("confirmation").asText();
        admin.send("DELETE", unusedPath, null, 400);
        admin.full("DELETE", unusedPath, null, 200, confirmation);
        admin.full("DELETE", unusedPath, null, 200, confirmation);
        admin.send("POST", precheck(unused), null, 404);
        assertThatThrownBy(() -> jdbc.update("""
                INSERT INTO shipment_application(application_no,submit_token,applicant_account_id,shipment_status,
                    sender_name,sender_phone,recipient_name,recipient_phone,recipient_address,item_description,
                    submitted_at,accepted_by_account_id,accepted_at,company_id,tracking_no,dispatched_by_account_id,dispatched_at)
                SELECT 'JJ20261224000002','req001-tok-2',stu.account_id,'DISPATCHED',
                    '寄件样例','13800000193','收件样例','13900000193','杭州市钱塘区样例路1号','测试书本',
                    NOW(),stf.account_id,NOW(),?,'SHIP-02',stf.account_id,NOW()
                FROM account stu JOIN account stf ON stf.account_no='staff093'
                WHERE stu.account_no='00120093'
                """, unused))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    @Test
    void passwordEncoderUsesRandomSaltAndMeasuresCost() {
        var password = "FixtureBench1";
        assertThat(encoder.encode(password)).startsWith("$argon2id$v=19$m=19456,t=2,p=1$");
        assertThat(encoder.encode(password)).isNotEqualTo(encoder.encode(password));
        for (int i = 0; i < 4; i++) encoder.encode(password);
        long[] encode = new long[15];
        long[] match = new long[15];
        for (int i = 0; i < encode.length; i++) {
            long start = System.nanoTime();
            String hash = encoder.encode(password);
            long encoded = System.nanoTime();
            assertThat(encoder.matches(password, hash)).isTrue();
            encode[i] = Duration.ofNanos(encoded - start).toMillis();
            match[i] = Duration.ofNanos(System.nanoTime() - encoded).toMillis();
        }
        Arrays.sort(encode);
        Arrays.sort(match);
        System.out.printf("Argon2id 19MiB/t2/p1，容器15样本 encode p50=%dms p95=%dms，match p50=%dms p95=%dms%n",
                encode[7], encode[14], match[7], match[14]);
    }

    @Test
    void corsAndRequestId() {
        var allowed = http.sendAsync(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/sessions"))
                .header("Origin", System.getenv().getOrDefault("EXPRESS_FRONTEND_ORIGIN", "http://localhost:5173"))
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "content-type")
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString()).join();
        assertThat(allowed.statusCode()).isEqualTo(200);
        assertThat(allowed.headers().firstValue("Access-Control-Allow-Credentials")).contains("true");
        var denied = http.sendAsync(HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/sessions"))
                .header("Origin", "https://foreign.invalid")
                .header("Access-Control-Request-Method", "POST")
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString()).join();
        assertThat(denied.statusCode()).isEqualTo(403);
    }

    private JsonNode create(String number, String name, String phone, String role) throws Exception {
        return admin.send("POST", "/accounts", account(number, name, phone, role), 201);
    }

    private Map<String, Object> account(String number, String name, String phone, String role) {
        return Map.of("accountNo", number, "accountName", name, "boundPhone", phone, "role", role,
                "initialPassword", INITIAL);
    }

    private Map<String, Object> getIdentity(String id) throws Exception {
        var value = admin.send("GET", "/accounts/" + id + "/identity", null, 200);
        return Map.of("accountNo", value.path("accountNo").asText(), "accountName", value.path("accountName").asText(),
                "boundPhone", value.path("boundPhone").asText(), "confirmed", true);
    }

    private String errorField(int status, String path, Object body) throws Exception {
        return admin.send("POST", path, body, status).path("errors").get(0).path("field").asText();
    }

    private JsonNode company(String name) throws Exception {
        return admin.send("POST", "/courier-companies", Map.of("companyName", name), 201);
    }

    private static String precheck(String id) {
        return "/courier-companies/" + id + "/deletion-check";
    }

    private HttpResponse<String> raw(String method, String path, Object body, String cookie, String confirmation) {
        try {
            var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1" + path))
                    .timeout(Duration.ofSeconds(15)).header("X-Request-Id", "req001-test");
            if (cookie != null) request.header("Cookie", cookie);
            if (confirmation != null) request.header("X-Delete-Confirmation", confirmation);
            if (body != null) request.header("Content-Type", "application/json");
            return http.send(request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build(),
                    HttpResponse.BodyHandlers.ofString());
        } catch (Exception error) {
            throw new IllegalStateException(error);
        }
    }

    private final class Browser {
        String cookie;

        JsonNode login(String id, String password, int status) throws Exception {
            return send("POST", "/sessions", Map.of("identifier", id, "password", password), status);
        }

        JsonNode send(String method, String path, Object body, int status) throws Exception {
            var result = full(method, path, body, status, null);
            return status >= 400 ? result : result.path("data");
        }

        JsonNode full(String method, String path, Object body, int status, String confirmation) throws Exception {
            var response = raw(method, path, body, cookie, confirmation);
            var result = json.readTree(response.body());
            assertThat(response.statusCode()).as("%s %s，消息%s", method, path, result.path("message").asText()).isEqualTo(status);
            assertThat(response.headers().firstValue("X-Request-Id")).contains("req001-test");
            assertThat(result.path("requestId").asText()).isEqualTo("req001-test");
            assertThat(response.body()).doesNotContain("passwordHash", "$argon2id$", "Fixture", LONG_PASSWORD);
            response.headers().firstValue("Set-Cookie").ifPresent(header -> {
                assertThat(header).contains("EXPRESS_SESSION=", "HttpOnly", "SameSite=Lax");
                cookie = header.split(";", 2)[0];
            });
            return result;
        }
    }

    static final class TestClock extends Clock {
        // Match login_blocked_until DATETIME(6) so the exact expiry assertion has no sub-microsecond rounding.
        private final AtomicReference<Instant> time = new AtomicReference<>(
                Instant.now().truncatedTo(java.time.temporal.ChronoUnit.MICROS));
        void advance(Duration duration) { time.updateAndGet(value -> value.plus(duration)); }
        @Override public Instant instant() { return time.get(); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(instant(), zone); }
    }

    @TestConfiguration
    static class TestBeans {
        static final AtomicBoolean FAIL_OUTBOUND = new AtomicBoolean();
        @Bean @Primary TestClock testClock() { return new TestClock(); }
        @Bean static BeanPostProcessor failOutboundWrapper() {
            return new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String beanName) {
                    if (bean instanceof CompanyReferenceSource source
                            && source.side() == CompanyReferenceSource.Side.OUTBOUND) {
                        return new CompanyReferenceSource() {
                            @Override public Side side() { return Side.OUTBOUND; }
                            @Override public boolean hasReference(String id) {
                                if (FAIL_OUTBOUND.get()) throw new IllegalStateException("测试读取失败");
                                return source.hasReference(id);
                            }
                        };
                    }
                    return bean;
                }
            };
        }
    }
}
