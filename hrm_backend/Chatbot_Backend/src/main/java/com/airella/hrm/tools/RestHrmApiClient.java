package com.airella.hrm.tools;

import com.airella.hrm.security.UserContext;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;

@Component
public class RestHrmApiClient implements HrmApiClient {

    private final RestClient readRest;
    private final RestClient writeRest;
    private final Map<Service, String> baseUrls = new EnumMap<>(Service.class);

    public RestHrmApiClient(@Value("${service.user-url}") String user,
                            @Value("${service.hr-url}") String hr,
                            @Value("${service.employee-url}") String employee,
                            @Value("${service.admin-url}") String admin,
                            @Value("${service.recruitment-url}") String recruitment,
                            @Value("${service.connect-timeout-seconds:3}") int connectSeconds,
                            @Value("${service.read-timeout-seconds:10}") int readSeconds,
                            @Value("${service.write-timeout-seconds:30}") int writeSeconds) {
        baseUrls.put(Service.USER, user);
        baseUrls.put(Service.HR, hr);
        baseUrls.put(Service.EMPLOYEE, employee);
        baseUrls.put(Service.ADMIN, admin);
        baseUrls.put(Service.RECRUITMENT, recruitment);
        this.readRest = buildClient(connectSeconds, readSeconds);
        this.writeRest = buildClient(connectSeconds, writeSeconds);
    }

    private static RestClient buildClient(int connectSeconds, int readSeconds) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(connectSeconds))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(readSeconds));
        return RestClient.builder().requestFactory(factory).build();
    }

    @Override
    public JsonNode get(Service service, String path, UserContext user) {
        return readRest.get()
                .uri(baseUrls.get(service) + path)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.jwt())
                .retrieve()
                .onStatus(s -> s.value() == 401 || s.value() == 403, (req, res) -> {
                    throw new ToolDeniedException("You are not allowed to access this information.");
                })
                .body(JsonNode.class);
    }

    @Override
    public JsonNode post(Service service, String path, Object body, UserContext user) {
        return writeRest.post()
                .uri(baseUrls.get(service) + path)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.jwt())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body == null ? Map.of() : body)
                .retrieve()
                .onStatus(s -> s.value() == 401 || s.value() == 403, (req, res) -> {
                    throw new ToolDeniedException("You are not allowed to do this.");
                })
                .body(JsonNode.class);
    }

    @Override
    public JsonNode put(Service service, String path, Object body, UserContext user) {
        return writeRest.put()
                .uri(baseUrls.get(service) + path)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.jwt())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body == null ? Map.of() : body)
                .retrieve()
                .onStatus(s -> s.value() == 401 || s.value() == 403, (req, res) -> {
                    throw new ToolDeniedException("You are not allowed to do this.");
                })
                .body(JsonNode.class);
    }

    @Override
    public JsonNode patch(Service service, String path, Object body, UserContext user) {
        return writeRest.patch()
                .uri(baseUrls.get(service) + path)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.jwt())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body == null ? Map.of() : body)
                .retrieve()
                .onStatus(s -> s.value() == 401 || s.value() == 403, (req, res) -> {
                    throw new ToolDeniedException("You are not allowed to do this.");
                })
                .body(JsonNode.class);
    }
}