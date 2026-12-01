package kr.ac.dbdesign.workforce.scenario;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 데모 시나리오 2개의 SQL을 classpath 파일에서 읽어 그대로 실행한다.
 * 화면에 보여 주는 SQL과 실제로 실행하는 SQL이 같은 파일이다.
 */
@Service
public class ScenarioService {

    static final String COMPETITION_SQL = "db/queries/client_competition_violations.sql";
    static final String LEAVE_SQL = "db/queries/leave_assignment_overlaps.sql";

    private static final DateTimeFormatter TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static final List<Column> COMPETITION_COLUMNS = List.of(
            new Column("employee_id", "사번"),
            new Column("employee_name", "사원명"),
            new Column("client_a", "발주처 A"),
            new Column("project_a", "프로젝트 A"),
            new Column("a_from", "A 투입시작"),
            new Column("a_to", "A 투입종료"),
            new Column("client_b", "발주처 B (경쟁사)"),
            new Column("project_b", "프로젝트 B"),
            new Column("b_from", "B 투입시작"),
            new Column("b_to", "B 투입종료"),
            new Column("overlap_from", "겹친 기간 시작"),
            new Column("overlap_to", "겹친 기간 종료"));

    private static final List<Column> LEAVE_COLUMNS = List.of(
            new Column("employee_id", "사번"),
            new Column("employee_name", "사원명"),
            new Column("leave_type_name", "휴가종류"),
            new Column("leave_start_at", "휴가 시작"),
            new Column("leave_end_at", "휴가 종료"),
            new Column("project_name", "투입 프로젝트"),
            new Column("client_name", "발주처"),
            new Column("job_role_name", "직무"),
            new Column("assigned_from", "투입시작"),
            new Column("assigned_to", "투입종료"),
            new Column("approver_name", "승인자"));

    private final NamedParameterJdbcTemplate jdbc;

    public ScenarioService(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public ScenarioResult runCompetition() {
        return run(COMPETITION_SQL, new MapSqlParameterSource(), COMPETITION_COLUMNS);
    }

    @Transactional(readOnly = true)
    public ScenarioResult runLeave(LocalDate from, LocalDate to) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("from_at", Timestamp.valueOf(from.atStartOfDay()))
                .addValue("to_at", Timestamp.valueOf(to.plusDays(1).atStartOfDay()));
        return run(LEAVE_SQL, params, LEAVE_COLUMNS);
    }

    public String competitionSql() {
        return displaySql(readSql(COMPETITION_SQL));
    }

    public String leaveSql() {
        return displaySql(readSql(LEAVE_SQL));
    }

    private ScenarioResult run(String path, MapSqlParameterSource params, List<Column> columns) {
        String sql = readSql(path);
        long started = System.nanoTime();
        List<List<String>> rows = jdbc.query(sql, params, (rs, rowNum) -> toRow(rs, columns));
        double elapsedMillis = (System.nanoTime() - started) / 1_000_000.0;
        List<String> headers = columns.stream().map(Column::label).toList();
        return new ScenarioResult(headers, List.copyOf(rows), elapsedMillis);
    }

    private static List<String> toRow(ResultSet rs, List<Column> columns) throws SQLException {
        List<String> row = new ArrayList<>(columns.size());
        for (Column column : columns) {
            row.add(format(rs.getObject(column.key())));
        }
        return row;
    }

    private static String format(Object value) {
        if (value == null) {
            return "-";
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime().format(TIMESTAMP_FORMAT);
        }
        if (value instanceof java.time.LocalDateTime dateTime) {
            return dateTime.format(TIMESTAMP_FORMAT);
        }
        return value.toString();
    }

    private static String readSql(String path) {
        try (InputStream stream = new ClassPathResource(path).getInputStream()) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("SQL 파일을 읽을 수 없습니다: " + path, e);
        }
    }

    /** 화면 표시용: 파일 맨 위 주석 줄만 빼고 실행 SQL 본문을 그대로 보여 준다. */
    private static String displaySql(String sql) {
        return sql.lines()
                .dropWhile(line -> line.isBlank() || line.stripLeading().startsWith("--"))
                .collect(Collectors.joining("\n"))
                .strip();
    }

    record Column(String key, String label) {
    }

    public record ScenarioResult(List<String> headers, List<List<String>> rows, double elapsedMillis) {

        public int count() {
            return rows.size();
        }
    }

    /** 컨트롤러에서 템플릿으로 넘기는 시나리오 설명. */
    public record ScenarioInfo(
            String number,
            String title,
            String background,
            String actor,
            String situation,
            List<String> steps,
            String expected,
            List<String> tables) {
    }

}
