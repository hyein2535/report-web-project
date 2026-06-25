package com.osbc.report_web.runner;

import com.osbc.report_web.ConfigForm;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;

@RestController
@RequestMapping("/report")
public class ReportRunnerController {

    private final ReportRunnerService reportRunnerService;

    public ReportRunnerController(ReportRunnerService reportRunnerService) {
        this.reportRunnerService = reportRunnerService;
    }

    /**
     * 1단계: 잡 등록
     * POST /report/start
     * → { "jobId": "uuid" }
     */
    @PostMapping("/start")
    public ResponseEntity<?> start(@ModelAttribute ConfigForm form) {
        try {
            String jobId = reportRunnerService.registerJob(
                    form.getReportType(), form.getSchema(), form.getDomain(),
                    form.getUsername(), form.getApiKey(), form.getProject(),
                    form.getScan(), form.getScanCode());
            return ResponseEntity.ok(Map.of("jobId", jobId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "잡 등록 실패: " + e.getMessage()));
        }
    }

    /**
     * 2단계: SSE 실시간 로그 스트리밍 + 완료/오류 이벤트
     * GET /report/stream/{jobId}   (text/event-stream)
     *
     * 이벤트 종류:
     *   message  → JAR stdout 로그 한 줄
     *   done     → { "fileName": "...", "reportType": "..." }
     *   error    → { "message": "..." }
     */
    @GetMapping(value = "/stream/{jobId}", produces = "text/event-stream")
    public SseEmitter stream(@PathVariable String jobId) {
        return reportRunnerService.streamJob(jobId);
    }

    /**
     * 3단계: 결과 파일 다운로드
     * GET /report/download?fileName=...&reportType=...
     */
    @GetMapping("/download")
    public ResponseEntity<?> download(
            @RequestParam String fileName,
            @RequestParam String reportType) {
        try {
            return reportRunnerService.downloadFile(reportType, fileName);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "다운로드 실패: " + e.getMessage()));
        }
    }
}
