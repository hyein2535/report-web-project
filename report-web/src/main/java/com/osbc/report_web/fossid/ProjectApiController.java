package com.osbc.report_web.fossid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ProjectApiController {

    private final FossIdService fossIdService;

    // 프로젝트 리스트 호출
    public ProjectApiController(FossIdService fossIdService) {
        this.fossIdService = fossIdService;
    }

    /**
     * GET /api/projects?schema=https&domain=...&username=...&apiKey=...
     * FossID API를 호출하여 프로젝트명 목록을 반환합니다.
     */
    @GetMapping("/projects")
    public ResponseEntity<Object> listProjects(
            @RequestParam String schema,
            @RequestParam String domain,
            @RequestParam String username,
            @RequestParam String apiKey) {
        try {
            List<Map<String, Object>> projects = fossIdService.listProjects(schema, domain, username, apiKey);
            return ResponseEntity.ok(projects);
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "내부 서버 오류: " + e.getMessage()));
        }
    }

    /**
     * GET /api/scans?schema=https&domain=...&username=...&apiKey=...&projectCode=...
     * FossID API를 호출하여 특정 프로젝트의 스캔 목록을 반환합니다.
     */
    @GetMapping("/scans")
    public ResponseEntity<Object> listScans(
            @RequestParam String schema,
            @RequestParam String domain,
            @RequestParam String username,
            @RequestParam String apiKey,
            @RequestParam String projectCode) {
        try {
            List<Map<String, Object>> scans = fossIdService.listScans(schema, domain, username, apiKey, projectCode);
            return ResponseEntity.ok(scans);
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "내부 서버 오류: " + e.getMessage()));
        }
    }
}
