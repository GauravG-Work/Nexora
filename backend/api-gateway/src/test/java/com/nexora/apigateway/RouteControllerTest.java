package com.nexora.apigateway;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import static org.junit.jupiter.api.Assertions.*;

class RouteControllerTest {
    @Test void routesAndForwardsAuthorization() throws Exception {
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/", exchange -> {
            String result=exchange.getRequestURI()+" "+exchange.getRequestHeaders().getFirst("Authorization");
            byte[] bytes=result.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type","text/plain");
            exchange.sendResponseHeaders(200,bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        try {
            String base="http://127.0.0.1:"+server.getAddress().getPort();
            var controller=new RouteController(base,base,base);
            var request=new MockHttpServletRequest("GET","/api/v1/incidents");
            request.setQueryString("page=1");
            request.addHeader("Authorization","Bearer test");
            var result=controller.route(request,null);
            assertEquals(200,result.getStatusCode().value());
            assertEquals("/api/v1/incidents?page=1 Bearer test",new String(result.getBody(),java.nio.charset.StandardCharsets.UTF_8));
        } finally { server.stop(0); }
    }
}

