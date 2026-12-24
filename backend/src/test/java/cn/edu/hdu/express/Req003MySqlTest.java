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
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnabledIfEnvironmentVariable(named = "REQ003_MYSQL_TEST", matches = "true")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class Req003MySqlTest {
    @DynamicPropertySource
    static void isolated(DynamicPropertyRegistry registry) {
        String url = System.getenv("SPRING_DATASOURCE_URL");
        if (url == null || !url.matches("jdbc:mysql://[^/?]+/campus_express_req003_test(?:\\?.*)?"))
            throw new IllegalStateException("必须使用独立的REQ-003测试库");
        registry.add("spring.datasource.url", () -> url);
    }

    @LocalServerPort int port;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @Autowired PasswordEncoder encoder;
    private final HttpClient http = HttpClient.newHttpClient();
    private String staff, other, admin, student;
    private static final String A = "13800000001", B = "13800000002";

    @BeforeAll
    void setup() throws Exception {
        String hash = encoder.encode("TestPass0");
        for (var user :
                List.of(
                        List.of("staff001", "staff", "13800000003"),
                        List.of("admin001", "admin", "13800000005"),
                        List.of("00100001", "student", A),
                        List.of("00100002", "student", B)))
            db.update(
                    "INSERT INTO"
                        + " account(account_no,account_name,bound_phone,password_hash,role_code,must_change_password)"
                        + " VALUES(?,?,?,?,?,0) ON DUPLICATE KEY UPDATE account_name=account_name",
                    user.get(0),
                    "样例人",
                    user.get(2),
                    hash,
                    user.get(1));
        staff = login("staff001");

        admin = login("admin001");
        student = login("00100001");
        other = login("00100002");
    }

    private HttpResponse<String> raw(String cookie, String path, Object body) {
        try {
            var req =
                    HttpRequest.newBuilder(
                                    URI.create("http://localhost:" + port + "/api/v1" + path))
                            .timeout(Duration.ofSeconds(20))
                            .header("X-Request-Id", "req003-test");
            if (cookie != null) req.header("Cookie", cookie);
            if (body != null)
                req.header("Content-Type", "application/json")
                        .method(path.endsWith("/bound-phone") || path.endsWith("/current/password") ? "PUT" : "POST",
                                HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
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
        assertThat(node.path("requestId").asText()).isEqualTo("req003-test");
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
                + send(staff, "/inbounds", form(tracking + UUID.randomUUID().toString().substring(0,8), phone), 201).get("inboundNo").asText();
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

    private static final String BASE = "/student/parcels";
    private static final String DIRECT = "/student/pickups";

    private Map<String,String> direct(String code, String suffix) {
        return Map.of("submissionId",UUID.randomUUID().toString(),"pickupCode",code,"phoneSuffix",suffix);
    }

    @Test
    void newAccountNeedsPasswordChangeAndExplicitStaffLink() throws Exception {
        String serial = String.format("%06d", db.queryForObject("SELECT COUNT(*) FROM account", Integer.class));
        String number = "09" + serial;
        String phone = "13908" + serial;
        String path = create("LATE", phone);
        send(admin,"/accounts",Map.of("accountNo",number,"boundPhone",phone,"accountName","后建学生",
                "initialPassword","TestPass0","role","student"),201);
        String initial = login(number);
        send(initial,BASE,null,403);
        send(initial,DIRECT,direct("ABC123","0000"),403);
        var changed = raw(initial,"/accounts/current/password",Map.of("newPassword","ChangedPass2"));
        assertThat(changed.statusCode()).isEqualTo(200);
        String current = changed.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];
        send(initial,BASE,null,401);
        send(current,mine(path),null,404);
        assertThat(send(current,BASE,null,200).path("total").asInt()).isZero();
        send(staff,path+"/link",Map.of("submissionId",UUID.randomUUID().toString(),
                "studentNo",number,"version",0,"confirmed",true),200);
        var parcel = send(current,mine(path),null,200);
        send(current,DIRECT,direct(parcel.get("pickupCode").asText(),phone.substring(7)),200);
    }

    @Test
    void directPickupReplaysOriginalEvenAfterCodeReuse() throws Exception {
        String path = create("DIRECT", A);
        String url = mine(path);
        String code = send(student,url,null,200).get("pickupCode").asText();
        var body = direct(code.toLowerCase(Locale.ROOT),"0001");
        send(staff,DIRECT,body,403);
        send(other,DIRECT,body,403);
        var first = send(student,url+"/refusals",Map.of("version",0),200);
        send(student,DIRECT,body,409);
        send(student,url+"/refusals/"+first.get("requestNo").asText()+"/withdraw",Map.of("version",1),200);
        var result = send(student,DIRECT,body,200);
        assertThat(result.has("pickedUpAt")).isTrue();
        String second = create("REUSE", A);
        db.update("UPDATE inbound_record SET pickup_code=? WHERE inbound_no=?",code,second.substring("/inbounds/".length()));
        assertThat(send(student,DIRECT,body,200)).isEqualTo(result);
        assertThat(send(student,mine(second),null,200).get("status").asText()).isEqualTo("PENDING_PICKUP");
        send(student,DIRECT,direct(code,"0001"),200);
    }

    @Test
    void phoneRebindingDoesNotChangeInboundCredentials() throws Exception {
        String path = create("BIND", B);
        String code = send(other,mine(path),null,200).get("pickupCode").asText();
        String id = db.queryForObject("SELECT account_id FROM account WHERE account_no='00100002'",String.class);
        String change = "/accounts/"+id+"/bound-phone";
        String newPhone = "13800000004";
        var identity = new HashMap<String,Object>(Map.of("accountNo","00100002","accountName","样例人",
                "boundPhone",B,"confirmed",true));
        send(admin,change,Map.of("identity",identity,"newPhone",newPhone),200);
        try {
            var actor = login("00100002");
            send(actor,mine(path),null,200);
            var failure = raw(actor,DIRECT,direct(code,"0004"));
            assertThat(failure.statusCode()).isEqualTo(400);
            assertThat(json.readTree(failure.body()).at("/errors/0/field").asText()).isEqualTo("phoneSuffix");
            send(actor,DIRECT,direct(code,"0002"),200);
        } finally {
            identity.put("boundPhone",newPhone);
            send(admin,change,Map.of("identity",identity,"newPhone",B),200);
            other = login("00100002");
        }
    }

    @Test
    void manualReturnSharesStaffNumberWithoutCreatingRefusal() throws Exception {
        String path = create("MANUAL", A);
        var started = send(staff,path+"/returns",Map.of("version",0,"submissionId",UUID.randomUUID().toString(),
                "returnReason","包装破损","returnDestination","退回寄件人"),201);
        var result = send(student,mine(path),null,200);
        assertThat(result.get("returnNo")).isEqualTo(started.get("returnNo"));
        assertThat(result.has("requestNo")).isFalse();
        assertThat(result.has("pickupCode")).isFalse();
    }
    private String mine(String path) { return path.replace("/inbounds", BASE); }

    @Test
    void ownershipAndLimits() throws Exception {
        String path = create("PICK", A);
        String url = mine(path);
        send(null, BASE, null, 401);
        send(admin, BASE, null, 403);
        send(staff, BASE, null, 403);
        send(other, url, null, 404);
        send(other, url + "/refusals", Map.of("version",0), 403);
        var row = send(student, url, null, 200);
        assertThat(row.path("maskedName").asText()).isEqualTo("测*");
        assertThat(row.toString()).doesNotContain(A,"phoneSuffix","receiverPhone");
        var list = send(student, BASE + "?status=PENDING_PICKUP", null, 200);
        assertThat(list.path("total").asLong()).isPositive();
        assertThat(list.path("items").isArray()).isTrue();
        send(student, BASE + "?size=101", null, 400);
        send(student, BASE + "?status=INVALID", null, 400);
        assertThat(list.toString()).contains(row.path("inboundNo").asText()).doesNotContain("pickupCode");
        String code = row.get("pickupCode").asText().toLowerCase(Locale.ROOT);
        var good = Map.of("version",0,"pickupCode",code,"phoneSuffix","0001");
        String second = mine(create("SECOND", A));
        for (int i=1; i<=5; i++)
            send(student, (i%2==0 ? second : url) + "/pickup",
                 Map.of("version",0,"pickupCode",code,"phoneSuffix","1111"), i==5 ? 409 : 400);
        send(student, url + "/pickup", good, 409);
        assertThat(send(student,url,null,200).has("pickedUpAt")).isFalse();
        db.update("UPDATE pickup_attempt SET paused_until='2020-01-01' WHERE student_id=(SELECT account_id FROM account WHERE account_no='00100001')");
        var picked = send(student,url + "/pickup",good,200);
        assertThat(picked.has("pickupCode")).isFalse();
        assertThat(picked.path("status").asText()).isEqualTo("PICKED_UP");
        assertThat(send(student,url + "/pickup",good,200)).isEqualTo(picked);
        assertThat(send(staff,path,null,200).get("pickedUpAt")).isEqualTo(picked.get("pickedUpAt"));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM pickup_attempt",Integer.class)).isZero();
    }

    @Test
    void withdrawAndHandoff() throws Exception {
        String path = create("REF", A);
        String url = mine(path);
        var first = send(student,url+"/refusals",Map.of("version",0,"reason","  "),200);
        assertThat(first.has("reason")).isFalse();
        assertThat(first.has("pickupCode")).isFalse();
        String request = first.get("requestNo").asText();
        assertThat(send(student,url+"/refusals",Map.of("version",0),200)).isEqualTo(first);
        send(student,url+"/refusals/bad/withdraw",Map.of("version",1),409);
        assertThat(send(student,url,null,200)).isEqualTo(first);
        String withdraw = url+"/refusals/"+request+"/withdraw";
        var restored = send(student,withdraw,Map.of("version",1),200);
        assertThat(restored.has("withdrawnAt")).isTrue();
        assertThat(send(student,withdraw,Map.of("version",1),200)).isEqualTo(restored);
        var second = send(student,url+"/refusals",Map.of("version",2,"reason","  不需要 "),200);
        String next = second.get("requestNo").asText();
        assertThat(second.at("/previousRequests/0/requestNo").asText()).isEqualTo(request);
        assertThat(second.at("/previousRequests/0/status").asText()).isEqualTo("WITHDRAWN");
        assertThat(next).isNotEqualTo(request);
        assertThat(second.get("reason").asText()).isEqualTo("不需要");
        var started = send(staff,path+"/refusals/"+next+"/returns",
                Map.of("version",3,"submissionId",UUID.randomUUID().toString(),"returnDestination","退回寄件人"),201);
        send(student,url+"/refusals/"+next+"/withdraw",Map.of("version",3),409);
        assertThat(send(student,url,null,200).get("returnNo")).isEqualTo(started.get("returnNo"));
        assertThat(send(student,url,null,200).get("refusalStatus").asText()).isEqualTo("RETURNING");
        send(staff,"/returns/"+started.get("returnNo").asText()+"/completion",
                Map.of("version",4,"submissionId",UUID.randomUUID().toString(),"handedOver",true),200);
        assertThat(send(student,url,null,200).get("refusalStatus").asText()).isEqualTo("RETURNED");
    }

    @Test
    void correctionEndsOriginalRequest() throws Exception {
        String path = create("MOVE", A);
        String url = mine(path);
        send(student,url+"/refusals",Map.of("version",0,"reason","原学生"),200);
        var edit = change("receiverPhone", B, 1);
        edit.put("expectedAccountId",send(staff,path+"/candidate",Map.of("receiverPhone",B),200)
                .get("accountId").asText());
        send(staff,path+"/corrections",edit,201);
        send(student,url,null,404);
        var updated = send(other,url,null,200);
        assertThat(updated.toString()).doesNotContain("原学生","requestNo");
        assertThat(updated.get("status").asText()).isEqualTo("PENDING_PICKUP");
        assertThat(send(staff,path,null,200).toString()).contains("ENDED_BY_CORRECTION");
    }

    @Test
    void staffReturnAndWithdrawalAreExclusive() throws Exception {
        String path = create("HANDOFF", A);
        String url = mine(path);
        var first = send(student,url+"/refusals",Map.of("version",0),200);
        String request = first.get("requestNo").asText();
        var start = CompletableFuture.supplyAsync(() -> raw(staff,path+"/refusals/"+request+"/returns",
                Map.of("version",1,"submissionId",UUID.randomUUID().toString(),
                        "returnDestination","退回寄件人")).statusCode());
        int withdrawal = raw(student,url+"/refusals/"+request+"/withdraw",Map.of("version",1)).statusCode();
        assertThat(List.of(start.join(),withdrawal)).isIn(List.of(201,409), List.of(409,200));
        var detail = send(student,url,null,200);
        assertThat(detail.get("status").asText()).isEqualTo(withdrawal == 200 ? "PENDING_PICKUP" : "RETURNING");
        assertThat(detail.get("refusalStatus").asText()).isEqualTo(withdrawal == 200 ? "WITHDRAWN" : "RETURNING");
    }

    @Test
    void simultaneousPickupAndRefusal() throws Exception {
        String url = mine(create("RACE", A));
        String code = send(student,url,null,200).get("pickupCode").asText();
        var pickup = CompletableFuture.supplyAsync(() -> raw(student,url+"/pickup",
                Map.of("version",0,"pickupCode",code,"phoneSuffix","0001")).statusCode());
        int refusal = raw(student,url+"/refusals",Map.of("version",0)).statusCode();
        assertThat(List.of(pickup.join(),refusal)).containsExactlyInAnyOrder(200,409);
        assertThat(send(student,url,null,200).get("version").asInt()).isOne();
    }
}
