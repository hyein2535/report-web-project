package com.osbc.report_web.fossid;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.*;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class FossIdService {

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public FossIdService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(10000);
        this.restTemplate = new RestTemplate(factory);
    }

    //프로젝트 
    public List<Map<String, Object>> listProjects(String schema, String domain, String username, String apiKey) {
        //System.out.println("@@@@ " + schema + " " + domain + " " + username + " " + apiKey);

        String url = schema + "://" + domain + "/api.php";
        //System.out.println("@@@@ " + url);


        Map<String, Object> requestBody = Map.of(
            "group", "projects",
            "action", "list_projects",
            "data", Map.of(
                "username", username,
                "key", apiKey
            )
        );

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

        ResponseEntity<String> response;
        try {
            response = restTemplate.exchange(url, HttpMethod.POST, entity, String.class);
            //System.out.println("*** " + response);

        } catch (RestClientException e) {
            throw new IllegalStateException("FossID 서버 연결 실패: " + e.getMessage(), e);
        }

        try {
            JsonNode root = objectMapper.readTree(response.getBody());
            String status = root.path("status").asText("0");
            if (!"1".equals(status)) { //실패
                String errMsg = root.path("error").asText("알 수 없는 오류");
                throw new IllegalStateException("FossID API 오류 (status=" + status + "): " + errMsg);
            }

            JsonNode dataNode = root.path("data"); //데이터
            List<Map<String, Object>> projects = new ArrayList<>();

            // FossID는 배열 또는 {"0":{...},"1":{...}} 형태 모두 지원
            if (dataNode.isArray()) {
                for (JsonNode item : dataNode) {
                    addProject(projects, item);
                }
            } else if (dataNode.isObject()) {
                for (JsonNode item : dataNode) {
                    addProject(projects, item);
                }
            }

            projects.sort((a, b) -> String.valueOf(b.get("created")).compareTo(String.valueOf(a.get("created"))));
            return projects;

        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("FossID 응답 파싱 실패: " + e.getMessage(), e);
        }
    }

    //스캔
    public List<Map<String, Object>> listScans(String schema, String domain, String username, String apiKey, String projectCode) {
        String url = schema + "://" + domain + "/api.php";

        Map<String, Object> requestBody = Map.of(
            "group", "scans",
            "action", "list_scans",
            "data", Map.of(
                "username", username,
                "key", apiKey,
                "project_code", projectCode
            )
        );

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

        ResponseEntity<String> response;
        try {
            response = restTemplate.exchange(url, HttpMethod.POST, entity, String.class);
        } catch (RestClientException e) {
            throw new IllegalStateException("FossID 서버 연결 실패: " + e.getMessage(), e);
        }

        try {
            JsonNode root = objectMapper.readTree(response.getBody());
            String status = root.path("status").asText("0");
            if (!"1".equals(status)) {
                String errMsg = root.path("error").asText("알 수 없는 오류");
                throw new IllegalStateException("FossID API 오류 (status=" + status + "): " + errMsg);
            }

            JsonNode dataNode = root.path("data");
            List<Map<String, Object>> scans = new ArrayList<>();

            if (dataNode.isObject()) {
                for (JsonNode item : dataNode) {
                    String name = item.path("name").asText(null);
                    String code = item.path("code").asText(null);
                    if (name == null || name.isBlank() || code == null || code.isBlank()) continue;
                    Map<String, Object> scan = new HashMap<>();
                    scan.put("name", name);
                    scan.put("code", code);
                    scans.add(scan);
                }
            }

            return scans;

        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("FossID 응답 파싱 실패: " + e.getMessage(), e);
        }
    }

    //이름+코드+생성일
    private void addProject(List<Map<String, Object>> list, JsonNode item) {
        String name = item.path("project_name").asText(null);
        if (name == null || name.isBlank()) return;
        String code    = item.path("project_code").asText("");
        String created = item.path("created").asText("");
        if (created.length() > 10) created = created.substring(0, 10);

        Map<String, Object> project = new HashMap<>();
        project.put("project_name", name);
        project.put("project_code", code);
        project.put("created", created);
        list.add(project);
    }
}
