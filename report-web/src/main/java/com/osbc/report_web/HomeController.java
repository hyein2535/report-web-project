package com.osbc.report_web;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

@Controller
public class HomeController {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    @GetMapping("/")
    public String home(Model model) {
        // 예시 레포트 목록 (추후 서비스 계층으로 분리 예정)
        List<Map<String, String>> reports = List.of(
            Map.of("name", "dependency_copyright_확인",
                   "modifiedDate", LocalDateTime.of(2026, 6, 15, 14, 32).format(FMT),
                   "type", "폴더"),
            Map.of("name", "fossid_report_hyundai",
                   "modifiedDate", LocalDateTime.of(2026, 6, 16,  9, 18).format(FMT),
                   "type", "폴더"),
            Map.of("name", "hyundai_report_vuln",
                   "modifiedDate", LocalDateTime.of(2026, 6, 17, 11,  5).format(FMT),
                   "type", "폴더")
        );

        model.addAttribute("reports", reports);
        model.addAttribute("configForm", new ConfigForm());
        return "index";
    }
}
