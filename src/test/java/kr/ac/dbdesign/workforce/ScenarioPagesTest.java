package kr.ac.dbdesign.workforce;

import java.io.IOException;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import kr.ac.dbdesign.workforce.scenario.ScenarioService;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:scenario_pages;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.flyway.enabled=true"
})
class ScenarioPagesTest {

    @Value("${local.server.port}")
    int port;

    @Autowired
    ScenarioService scenarioService;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PasswordEncoder passwordEncoder;

    private static final String TEST_PASSWORD = "fixture-only-password";
    private static final Pattern CSRF = Pattern.compile("name=\"_csrf\"\\s+value=\"([^\"]+)\"");


    @Test
    void scenarioQueriesRunOnTheMigratedSchema() {
        assertThat(scenarioService.runCompetition().headers()).hasSize(12);
        assertThat(scenarioService.runLeave(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31)).headers())
                .hasSize(11);
        assertThat(scenarioService.leaveSql()).startsWith("SELECT").contains(":from_at", ":to_at");
        assertThat(scenarioService.competitionSql()).startsWith("SELECT").contains("client_competition");
    }

    @Test
    void loginAndRoleProtectBothScenarioPages() throws IOException, InterruptedException {
        createUser("AUTH-EMP", "auth-employee", "EMPLOYEE");
        createUser("AUTH-MGT", "auth-manager", "MANAGEMENT");

        try (HttpClient guest = client(); HttpClient employee = client(); HttpClient manager = client()) {
            assertThat(get(guest, "/scenarios/competition").statusCode()).isEqualTo(302);
            assertThat(get(guest, "/scenarios/leave").statusCode()).isEqualTo(302);
            assertThat(submit(guest, "/login", "username=auth-manager&password=" + TEST_PASSWORD)
                    .statusCode()).isEqualTo(403);

            assertThat(signIn(employee, "auth-employee", TEST_PASSWORD).statusCode()).isEqualTo(302);
            assertThat(get(employee, "/scenarios/competition").statusCode()).isEqualTo(403);
            assertThat(get(employee, "/scenarios/leave").statusCode()).isEqualTo(403);
            assertThat(get(employee, "/scenarios/competition/performance/after").statusCode()).isEqualTo(403);

            assertThat(signIn(manager, "auth-manager", "incorrect").headers().firstValue("location"))
                    .hasValueSatisfying(value -> assertThat(value).endsWith("/login?error"));
            assertThat(get(manager, "/scenarios/competition").statusCode()).isEqualTo(302);
            assertThat(signIn(manager, "auth-manager", TEST_PASSWORD).statusCode()).isEqualTo(302);
            assertThat(get(manager, "/scenarios/competition").body())
                    .contains("조회</button>").doesNotContain("id=\"result-title\"", "실행 SQL 보기");
            assertThat(get(manager, "/scenarios/leave").body())
                    .contains("조회 시작일", "조회</button>").doesNotContain("id=\"result-title\"");
            HttpResponse<String> competition = get(manager, "/scenarios/competition?run=true");
            assertThat(competition.statusCode()).isEqualTo(200);
            assertThat(competition.body()).contains("정보 차단벽", "client_competition", "조회 결과");
            assertThat(competition.body()).containsPattern("조회 시간 <span>[0-9]+\\.[0-9]{3}</span> ms");

            for (String scenario : new String[]{"competition", "leave"}) {
                for (String phase : new String[]{"before", "after"}) {
                    String path = "/scenarios/" + scenario + "/performance/" + phase;
                    HttpResponse<String> initial = get(manager, path);
                    assertThat(initial.statusCode()).isEqualTo(200);
                    assertThat(initial.body()).contains("조회</button>")
                            .doesNotContain("id=\"result-title\"", "실행 시간 중앙값", "실행 SQL 보기");
                    HttpResponse<String> performance = get(manager, path + "?run=true");
                    assertThat(performance.statusCode()).isEqualTo(200);
                    assertThat(performance.body()).contains("시연 DB 조회 결과", "실행 SQL 보기", "실행 시간 중앙값",
                            "성능 실험 결과 및 실행계획 보기", "B-tree",
                            phase.equals("before") ? "적용 전 실행계획" : "적용 후 실행계획");
                }
            }

            HttpResponse<String> leave = get(manager, "/scenarios/leave?from=2026-01-01&to=2026-01-31");
            assertThat(leave.statusCode()).isEqualTo(200);
            assertThat(leave.body()).contains("휴가", "leave_request", "조회 결과");
            assertThat(get(manager, "/scenarios/leave?from=2026-02-01&to=2026-01-01").body())
                    .contains("조회 종료일이 시작일보다 앞설 수 없습니다.");

            assertThat(submit(manager, "/logout", "_csrf=" + csrf(get(manager, "/").body()))
                    .statusCode()).isEqualTo(302);
            assertThat(get(manager, "/scenarios/competition").statusCode()).isEqualTo(302);
        }
    }

    private void createUser(String id, String login, String role) {
        jdbc.update("""
                INSERT INTO employee (employee_id, employee_name, resident_no, education,
                                      hired_on, login_id, password_hash, employee_type)
                VALUES (?, 'Authentication fixture', ?, '학사', DATE '2020-01-01', ?, ?, 'DEV')
                """, id, "FAKE-" + id, login, passwordEncoder.encode(TEST_PASSWORD));
        jdbc.update("""
                INSERT INTO employee_role (employee_id, role_id, granted_on)
                VALUES (?, ?, DATE '2020-01-01')
                """, id, role);
    }

    private HttpResponse<String> signIn(HttpClient client, String login, String password)
            throws IOException, InterruptedException {
        String token = csrf(get(client, "/login").body());
        return submit(client, "/login", "username=" + login + "&password=" + password + "&_csrf=" + token);
    }

    private static String csrf(String html) {
        var matcher = CSRF.matcher(html);
        assertThat(matcher.find()).isTrue();
        return URLEncoder.encode(matcher.group(1), StandardCharsets.UTF_8);
    }

    private static HttpClient client() {
        return HttpClient.newBuilder()
                .cookieHandler(new CookieManager(null, CookiePolicy.ACCEPT_ALL)).build();
    }

    private HttpResponse<String> get(HttpClient client, String path) throws IOException, InterruptedException {
        return client.send(HttpRequest.newBuilder(uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> submit(HttpClient client, String path, String form)
            throws IOException, InterruptedException {
        return client.send(HttpRequest.newBuilder(uri(path))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(form)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }
}
