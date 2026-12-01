package kr.ac.dbdesign.workforce.dashboard;

import java.security.Principal;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/")
    public String index(Model model, Principal principal) {
        model.addAttribute("signedIn", principal != null);
        model.addAttribute("dashboard", dashboardService.loadDashboard());
        return "index";
    }
}
