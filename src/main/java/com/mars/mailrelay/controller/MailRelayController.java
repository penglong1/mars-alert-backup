package com.mars.mailrelay.controller;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import org.apache.http.impl.client.HttpClients;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import javax.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

/**
 * Mars Alert 将规则请求转发到 MAIL_RELAY_URL 指定的独立邮件转发服务。
 */
@RestController
@RequestMapping("/api/mars_alert/mail-relay")
public class MailRelayController {
    private static final Logger LOG = LoggerFactory.getLogger(MailRelayController.class);
    private static final MediaType JSON_UTF8 = new MediaType("application", "json", StandardCharsets.UTF_8);
    private final RestTemplate restTemplate = createClient();

    private static RestTemplate createClient() {
        HttpComponentsClientHttpRequestFactory factory = new HttpComponentsClientHttpRequestFactory(
                HttpClients.custom().disableRedirectHandling().disableAutomaticRetries().build());
        factory.setConnectTimeout(3000);
        factory.setConnectionRequestTimeout(3000);
        factory.setReadTimeout(10000);
        return new RestTemplate(factory);
    }

    @RequestMapping(value = "/rules", method = {RequestMethod.GET, RequestMethod.POST},
            produces = "application/json;charset=UTF-8")
    public ResponseEntity<String> collection(HttpServletRequest request,
                                             @RequestBody(required = false) String body) {
        return forward(HttpMethod.valueOf(request.getMethod()), "/api/rules", body);
    }

    @RequestMapping(value = "/rules/{id}", method = {RequestMethod.PUT, RequestMethod.DELETE},
            produces = "application/json;charset=UTF-8")
    public ResponseEntity<String> item(HttpServletRequest request, @PathVariable("id") String id,
                                       @RequestBody(required = false) String body) {
        return forward(HttpMethod.valueOf(request.getMethod()), "/api/rules/" + id, body);
    }

    @RequestMapping(value = "/rules/{id}/status", method = RequestMethod.PATCH,
            produces = "application/json;charset=UTF-8")
    public ResponseEntity<String> status(@PathVariable("id") String id,
                                         @RequestBody(required = false) String body) {
        return forward(HttpMethod.PATCH, "/api/rules/" + id + "/status", body);
    }

    private ResponseEntity<String> forward(HttpMethod method, String path, String body) {
        String base = System.getenv("MAIL_RELAY_URL");
        if (base == null || base.trim().isEmpty()) {
            return error(HttpStatus.SERVICE_UNAVAILABLE, "MAIL_RELAY_URL is not configured");
        }
        String token = System.getenv("MAIL_RELAY_API_TOKEN");
        HttpHeaders headers = new HttpHeaders();
        headers.setAccept(Collections.singletonList(MediaType.APPLICATION_JSON));
        if (body != null) {
            headers.setContentType(JSON_UTF8);
        }
        if (token != null && !token.isEmpty()) {
            headers.set("X-Relay-Token", token);
        }
        try {
            ResponseEntity<String> response = restTemplate.exchange(
                    base.trim().replaceAll("/+$", "") + path,
                    method,
                    new HttpEntity<String>(body, headers),
                    String.class);
            if (!response.getStatusCode().is2xxSuccessful()) {
                LOG.warn("Mail relay returned unexpected status {} for {}", response.getStatusCodeValue(), method);
                return error(HttpStatus.BAD_GATEWAY, "mail-relay upstream returned an unexpected status");
            }
            if (response.getBody() == null || response.getBody().trim().isEmpty()
                    || !MediaType.APPLICATION_JSON.isCompatibleWith(response.getHeaders().getContentType())) {
                LOG.warn("Mail relay returned an empty or non-JSON response for {}", method);
                return error(HttpStatus.BAD_GATEWAY, "mail-relay upstream returned an empty or non-JSON response");
            }
            return ResponseEntity.status(response.getStatusCode())
                    .contentType(JSON_UTF8)
                    .cacheControl(CacheControl.noStore())
                    .body(response.getBody());
        } catch (HttpStatusCodeException upstream) {
            HttpStatus status = upstream.getStatusCode();
            if ((status == HttpStatus.BAD_REQUEST || status == HttpStatus.NOT_FOUND)
                    && upstream.getResponseHeaders() != null
                    && MediaType.APPLICATION_JSON.isCompatibleWith(upstream.getResponseHeaders().getContentType())) {
                return ResponseEntity.status(status)
                        .contentType(JSON_UTF8)
                        .body(upstream.getResponseBodyAsString());
            }
            LOG.warn("Mail relay returned HTTP {} for {}", status.value(), method);
            return error(HttpStatus.BAD_GATEWAY, "mail-relay upstream returned HTTP " + status.value());
        } catch (RestClientException error) {
            LOG.warn("Mail relay request failed for {} ({})", method, error.getClass().getSimpleName());
            return error(HttpStatus.BAD_GATEWAY, "mail-relay service unavailable");
        }
    }

    private ResponseEntity<String> error(HttpStatus status, String message) {
        return ResponseEntity.status(status)
                .contentType(JSON_UTF8)
                .body(JsonNodeFactory.instance.objectNode().put("message", message).toString());
    }
}
