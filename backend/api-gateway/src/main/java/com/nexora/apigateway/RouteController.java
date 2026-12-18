package com.nexora.apigateway;

import jakarta.servlet.http.HttpServletRequest;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;

@RestController
public class RouteController {
    private final RestClient client;
    private final String incidents, monitoring, remediation;
    public RouteController(@Value("${nexora.routes.incidents:http://localhost:8081}") String incidents,
                           @Value("${nexora.routes.monitoring:http://localhost:8082}") String monitoring,
                           @Value("${nexora.routes.remediation:http://localhost:8083}") String remediation) {
        this.incidents=incidents; this.monitoring=monitoring; this.remediation=remediation;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build());
        factory.setReadTimeout(Duration.ofSeconds(15));
        client=RestClient.builder().requestFactory(factory).build();
    }
    @RequestMapping(value={"/api/v1/incidents","/api/v1/incidents/**","/api/v1/services","/api/v1/detection-rules","/api/v1/telemetry","/api/v1/remediations/**"})
    public ResponseEntity<byte[]> route(HttpServletRequest request, @RequestBody(required=false) byte[] body) {
        String path=request.getRequestURI();
        String base=path.endsWith("/recommendations") || path.startsWith("/api/v1/remediations/") ? remediation :
                    (path.equals("/api/v1/detection-rules") || path.equals("/api/v1/telemetry")) ? monitoring : incidents;
        String url=base+path+(request.getQueryString()==null ? "" : "?"+request.getQueryString());
        var spec=client.method(HttpMethod.valueOf(request.getMethod())).uri(url)
            .headers(h -> {
                for (String key : new String[]{"Authorization","Content-Type","Idempotency-Key","X-Correlation-ID"})
                    if (request.getHeader(key)!=null) h.set(key,request.getHeader(key));
            });
        if (body!=null && body.length>0) spec.body(body);
        return spec.exchange((req,res) -> ResponseEntity.status(res.getStatusCode())
            .contentType(res.getHeaders().getContentType()==null ? MediaType.APPLICATION_JSON : res.getHeaders().getContentType())
            .body(res.getBody().readAllBytes()));
    }
}

