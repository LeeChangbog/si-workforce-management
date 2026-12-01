package kr.ac.dbdesign.workforce.scenario;

import java.time.LocalDate;
import java.util.List;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import kr.ac.dbdesign.workforce.scenario.ScenarioService.ScenarioInfo;

@Controller
public class ScenarioController {

    /** 시연 데이터의 휴가가 2026년 1~5월에 있으므로 첫 달을 기본 조회 기간으로 둔다. */
    static final LocalDate DEFAULT_FROM = LocalDate.of(2026, 1, 1);
    static final LocalDate DEFAULT_TO = LocalDate.of(2026, 1, 31);

    private static final ScenarioInfo COMPETITION = new ScenarioInfo(
            "시나리오 1",
            "경쟁사 동시 투입 위반 조회 (정보 차단벽)",
            "경쟁 관계인 두 발주처의 프로젝트에 같은 개발자가 같은 기간 투입되면 고객 정보가 유출될 위험이 있다.",
            "경영진",
            "가상 A은행과 가상 B은행이 경쟁 관계로 등록되어 있고, 한 개발자가 두 은행 프로젝트에 겹치는 기간 동안 투입되어 있다.",
            List.of(
                    "발주처경쟁관계에서 경쟁 발주처 쌍을 찾는다.",
                    "각 발주처의 프로젝트와 그 프로젝트참여에서 같은 사번을 찾는다.",
                    "직무수행이력의 투입 기간이 서로 겹치고, 겹친 기간이 경쟁 관계 유효기간(등록일~해제일) 안에 있으면 위반으로 출력한다."),
            "위반한 개발자와 두 프로젝트, 겹친 기간이 조회되고 경영진은 해당 인력을 교체한다.",
            List.of("발주처경쟁관계 (client_competition)", "발주처 (client)", "프로젝트 (project)",
                    "프로젝트참여 (project_participation)", "직무수행이력 (assignment_history)", "사원 (employee)"));

    private static final ScenarioInfo LEAVE = new ScenarioInfo(
            "시나리오 2",
            "휴가 기간 중 프로젝트 투입 인력 조회",
            "승인된 휴가 기간에 프로젝트에 투입되어 있는 인력이 있으면, PM은 그 기간의 업무 공백을 미리 대비해야 한다.",
            "경영진",
            "조회 기간을 정하면 그 기간에 승인된 휴가가 있고, 휴가 날짜에 프로젝트에 투입되어 있던 직원이 조회된다.",
            List.of(
                    "조회 기간(시작일~종료일)을 입력하고 조회 버튼을 누른다.",
                    "휴가신청에서 승인(APPROVED)된 휴가 중 조회 기간과 겹치는 것을 찾는다.",
                    "신청자의 프로젝트참여와 직무수행이력에서 휴가 날짜와 투입 기간이 겹치는 투입을 찾는다."),
            "휴가 중인 직원, 휴가종류, 투입 중인 프로젝트·발주처·직무, 승인자가 조회된다.",
            List.of("휴가신청 (leave_request)", "휴가정책 (leave_policy)", "휴가종류 (leave_type)",
                    "사원 (employee)", "프로젝트참여 (project_participation)", "직무수행이력 (assignment_history)",
                    "직무 (job_role)", "프로젝트 (project)", "발주처 (client)"));

    private final ScenarioService scenarioService;

    public ScenarioController(ScenarioService scenarioService) {
        this.scenarioService = scenarioService;
    }

    @GetMapping("/scenarios/competition")
    public String competition(@RequestParam(name = "run", defaultValue = "false") boolean run, Model model) {
        model.addAttribute("active", "competition");
        model.addAttribute("info", COMPETITION);
        if (run) {
            model.addAttribute("sql", scenarioService.competitionSql());
            model.addAttribute("result", scenarioService.runCompetition());
        }
        model.addAttribute("periodForm", false);
        return "scenarios/scenario";
    }

    @GetMapping("/scenarios/leave")
    public String leave(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(name = "run", defaultValue = "false") boolean run,
            Model model) {
        LocalDate start = from != null ? from : DEFAULT_FROM;
        LocalDate end = to != null ? to : DEFAULT_TO;
        model.addAttribute("active", "leave");
        model.addAttribute("info", LEAVE);
        model.addAttribute("periodForm", true);
        model.addAttribute("from", start);
        model.addAttribute("to", end);
        if (run || from != null || to != null) {
            if (end.isBefore(start)) {
                model.addAttribute("error", "조회 종료일이 시작일보다 앞설 수 없습니다.");
            } else {
                model.addAttribute("sql", scenarioService.leaveSql());
                model.addAttribute("result", scenarioService.runLeave(start, end));
            }
        }
        return "scenarios/scenario";
    }
}
