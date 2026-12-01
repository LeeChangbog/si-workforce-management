package kr.ac.dbdesign.workforce.scenario;

import java.io.IOException;
import java.util.Properties;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

@Controller
class ScenarioPerformanceController {

    private final Properties measurements;
    private final ScenarioService scenarios;

    ScenarioPerformanceController(ScenarioService scenarios) throws IOException {
        this.scenarios = scenarios;
        this.measurements = PropertiesLoaderUtils.loadProperties(
                new ClassPathResource("performance/scenario-benchmark.properties"));
    }

    @GetMapping("/scenarios/{key}/performance/{phase}")
    String performance(@PathVariable("key") String key, @PathVariable("phase") String phase,
                       @RequestParam(name = "run", defaultValue = "false") boolean run, Model model) {
        boolean competition = switch (key) {
            case "competition" -> true;
            case "leave" -> false;
            default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        };
        boolean after = switch (phase) {
            case "before" -> false;
            case "after" -> true;
            default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        };
        model.addAttribute("active", key);
        model.addAttribute("after", after);
        model.addAttribute("title", competition ? "정보 차단벽" : "휴가 중 투입");
        model.addAttribute("phase", phase);
        model.addAttribute("from", ScenarioController.DEFAULT_FROM);
        model.addAttribute("to", ScenarioController.DEFAULT_TO);
        if (!run) {
            return "scenarios/performance";
        }
        model.addAttribute("result", competition ? scenarios.runCompetition()
                : scenarios.runLeave(ScenarioController.DEFAULT_FROM, ScenarioController.DEFAULT_TO));
        model.addAttribute("measurements", measurements);
        model.addAttribute("before", measurement(key + ".before"));
        model.addAttribute("optimized", measurement(key + ".after"));
        model.addAttribute("shown", measurement(key + "." + phase));
        model.addAttribute("sql", competition ? scenarios.competitionSql() : scenarios.leaveSql());
        model.addAttribute("indexSql", competition ? """
                CREATE INDEX idx_project_client ON project (client_id);
                CREATE INDEX idx_assignment_participation_dates
                    ON assignment_history (participation_id, assigned_from, assigned_to);
                """ : """
                CREATE INDEX idx_leave_status_end_start
                    ON leave_request (request_status, leave_end_at, leave_start_at);
                CREATE INDEX idx_participation_employee ON project_participation (employee_id);
                CREATE INDEX idx_assignment_participation_dates
                    ON assignment_history (participation_id, assigned_from, assigned_to);
                """);
        return "scenarios/performance";
    }

    private Measurement measurement(String key) {
        return new Measurement(measurements.getProperty(key + ".median"),
                measurements.getProperty(key + ".buffers"), measurements.getProperty(key + ".rows"),
                measurements.getProperty(key + ".samples"), measurements.getProperty(key + ".plan"));
    }

    record Measurement(String median, String buffers, String rows, String samples, String plan) {}
}
