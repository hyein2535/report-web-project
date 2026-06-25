package com.osbc.report_web.runner;

import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.*;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class ReportRunnerService {

    private static final int  TIMEOUT_MINUTES = 10;
    private static final long SSE_TIMEOUT_MS  = TIMEOUT_MINUTES * 60 * 1000L;

    private final ConcurrentHashMap<String, ReportJob> pendingJobs = new ConcurrentHashMap<>();
    private final ExecutorService executor = Executors.newCachedThreadPool();

    /* ─────────────────────────────────────────────────────────────
       1단계: 잡 등록  POST /report/start
       검증 후 UUID jobId 발급 → 파라미터를 메모리에 보관
    ───────────────────────────────────────────────────────────── */
    public String registerJob(String reportType, String schema, String domain,
                              String username, String apiKey, String project, String scan, String scanCode) {
        validateReportType(reportType);
        String jobId = UUID.randomUUID().toString();
        pendingJobs.put(jobId, new ReportJob(reportType, schema, domain, username, apiKey, project, scan, scanCode));
        return jobId;
    }

    /* ─────────────────────────────────────────────────────────────
       2단계: SSE 스트리밍  GET /report/stream/{jobId}
       JAR stdout → message 이벤트 실시간 전송
       정상 종료 → done 이벤트 {fileName, reportType}
       오류     → error 이벤트 {message}
    ───────────────────────────────────────────────────────────── */
    public SseEmitter streamJob(String jobId) {
        ReportJob job = pendingJobs.remove(jobId);
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);

        if (job == null) {
            sendError(emitter, "유효하지 않은 jobId 입니다.");
            emitter.complete();
            return emitter;
        }

        AtomicReference<Process> processRef = new AtomicReference<>();

        emitter.onTimeout(() -> {
            Process p = processRef.get();
            if (p != null && p.isAlive()) p.destroyForcibly();
        });
        emitter.onError(ex -> {
            Process p = processRef.get();
            if (p != null && p.isAlive()) p.destroyForcibly();
        });

        executor.submit(() -> {
            try {
                String reportType = job.getReportType();
                File workingDir = resolveWorkingDir(reportType);

                // config.properties 갱신 (reportType별 키 분기)
                writeProperties(workingDir, job);

                // 실행 전 파일 스냅샷
                Map<String, Long> before = snapshotOutputFiles(workingDir);

                // JAR 실행 — 디렉토리 격리
                ProcessBuilder pb = buildProcessBuilder(reportType);
                pb.directory(workingDir);
                pb.redirectErrorStream(true);

                Process process = pb.start();
                processRef.set(process);

                // stdout → SSE message 이벤트 실시간 스트리밍
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(process.getInputStream(), Charset.forName("MS949")))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        emitter.send(SseEmitter.event().data(line));
                    }
                }

                boolean finished = process.waitFor(TIMEOUT_MINUTES, TimeUnit.MINUTES);
                if (!finished) {
                    process.destroyForcibly();
                    sendError(emitter, "타임아웃: " + TIMEOUT_MINUTES + "분 초과");
                    emitter.complete();
                    return;
                }

                int exitCode = process.exitValue();
                if (exitCode != 0) {
                    sendError(emitter, "JAR 비정상 종료 (exitCode=" + exitCode + ")");
                    emitter.complete();
                    return;
                }

                // 결과 파일 탐지
                File outputFile = detectNewFile(workingDir, before);
                if (outputFile == null) {
                    sendError(emitter, "출력 파일을 찾을 수 없습니다 (*.txt / *.xlsx)");
                    emitter.complete();
                    return;
                }

                // 완료 이벤트 — 파일명 + reportType 전달
                String donePayload = "{\"fileName\":\"" + escapeJson(outputFile.getName())
                                   + "\",\"reportType\":\"" + escapeJson(reportType) + "\"}";
                emitter.send(SseEmitter.event().name("done").data(donePayload));
                emitter.complete();

            } catch (IOException e) {
                sendError(emitter, "실행 오류: " + e.getMessage());
                emitter.completeWithError(e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                sendError(emitter, "실행이 중단되었습니다.");
                emitter.completeWithError(e);
            } catch (Exception e) {
                sendError(emitter, e.getMessage() != null ? e.getMessage() : "알 수 없는 오류");
                emitter.completeWithError(e);
            }
        });

        return emitter;
    }

    /* ─────────────────────────────────────────────────────────────
       3단계: 결과 파일 다운로드  GET /report/download
    ───────────────────────────────────────────────────────────── */
    public ResponseEntity<Resource> downloadFile(String reportType, String fileName) throws IOException {
        validateReportType(reportType);
        if (fileName == null || fileName.contains("/") || fileName.contains("\\") || fileName.contains("..")) {
            throw new IllegalArgumentException("유효하지 않은 파일명: " + fileName);
        }

        File workingDir = resolveWorkingDir(reportType);
        File file = new File(workingDir, fileName);
        if (!file.exists() || !file.isFile()) {
            throw new IllegalStateException("파일을 찾을 수 없습니다: " + fileName);
        }

        byte[] bytes = Files.readAllBytes(file.toPath());
        MediaType mediaType = fileName.endsWith(".xlsx")
                ? MediaType.parseMediaType(
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                : MediaType.TEXT_PLAIN;

        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(fileName).build().toString())
                .contentLength(bytes.length)
                .body(new ByteArrayResource(bytes));
    }

    /* ─────────────────────────────────────────────────────────────
       내부 유틸
    ───────────────────────────────────────────────────────────── */
    private void validateReportType(String reportType) {
        if (reportType == null || !reportType.matches("[a-zA-Z0-9_\\-]+")) {
            throw new IllegalArgumentException("유효하지 않은 reportType: " + reportType);
        }
    }

    /**
     * fossid_report_hyundai: Eclipse 빌드본 Main-Manifest 누락 우회용 -cp 방식 적용.
     * Windows: 클래스패스 구분자 세미콜론(;), 그 외: 콜론(:).
     */
    private ProcessBuilder buildProcessBuilder(String reportType) {
        if ("fossid_report_hyundai".equals(reportType)) {
            String sep = System.getProperty("os.name", "").toLowerCase().contains("win") ? ";" : ":";
            String cp  = "fossid_report_hyundai.jar" + sep + "fossid_report_hyundai_lib/*";
            return new ProcessBuilder("java", "-cp", cp, "fossid.report.main.main");
        }
        return new ProcessBuilder("java", "-jar", reportType + ".jar");
    }

    private File resolveWorkingDir(String reportType) {
        File dir = new File("./external-bin/" + reportType + "/");
        if (!dir.exists() || !dir.isDirectory()) {
            throw new IllegalStateException("레포트 폴더가 없습니다: " + dir.getAbsolutePath());
        }
        return dir;
    }

    /** reportType별 config.properties 키 명세에 맞게 분기 저장 */
    private void writeProperties(File workingDir, ReportJob job) throws IOException {
        File propFile = new File(workingDir, "config.properties");
        Properties props = new Properties();
        if (propFile.exists()) {
            try (InputStream in = new FileInputStream(propFile)) {
                props.load(in);
            }
        }

        props.setProperty("fossid.schema",   nvl(job.getSchema(),   "https"));
        props.setProperty("fossid.domain",   nvl(job.getDomain(),   ""));
        props.setProperty("fossid.username", nvl(job.getUsername(), ""));
        props.setProperty("fossid.apikey",   nvl(job.getApiKey(),   ""));

        // fossid_report_hyundai: 키 이름이 projectcode/scancode, scan은 code(ID) 값 사용
        if ("fossid_report_hyundai".equals(job.getReportType())) {
            props.setProperty("fossid.projectcode", nvl(job.getProject(),  ""));
            props.setProperty("fossid.scancode",    nvl(job.getScanCode(), ""));
        } else {
            props.setProperty("fossid.project", nvl(job.getProject(), ""));
            props.setProperty("fossid.scan",    nvl(job.getScan(),    ""));
        }

        try (OutputStream out = new FileOutputStream(propFile)) {
            props.store(out, "Generated by report-web");
        }
    }

    private Map<String, Long> snapshotOutputFiles(File dir) {
        Map<String, Long> snap = new HashMap<>();
        File[] files = dir.listFiles(f -> f.isFile()
                && (f.getName().endsWith(".txt") || f.getName().endsWith(".xlsx")));
        if (files != null) {
            for (File f : files) snap.put(f.getName(), f.lastModified());
        }
        return snap;
    }

    private File detectNewFile(File dir, Map<String, Long> before) {
        File[] files = dir.listFiles(f -> f.isFile()
                && (f.getName().endsWith(".txt") || f.getName().endsWith(".xlsx")));
        if (files == null) return null;

        File newest = null;
        long latestTime = Long.MIN_VALUE;
        for (File f : files) {
            Long prevTime = before.get(f.getName());
            boolean isNew     = (prevTime == null);
            boolean isUpdated = (prevTime != null && f.lastModified() > prevTime);
            if ((isNew || isUpdated) && f.lastModified() > latestTime) {
                latestTime = f.lastModified();
                newest = f;
            }
        }
        return newest;
    }

    private void sendError(SseEmitter emitter, String message) {
        try {
            emitter.send(SseEmitter.event().name("error")
                    .data("{\"message\":\"" + escapeJson(message) + "\"}"));
        } catch (IOException ignored) {}
    }

    private static String nvl(String s, String def) {
        return (s != null && !s.isBlank()) ? s : def;
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "\\r");
    }
}
