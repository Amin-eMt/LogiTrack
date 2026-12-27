package com.logitrack.shipmentservice;

import static org.assertj.core.api.Assertions.assertThat;

import com.logitrack.shipmentservice.client.FleetServiceTokenProvider;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class FleetServiceTokenProviderTest {

    @Test
    void requestsClientCredentialsAndReusesUnexpiredToken() throws Exception {
        var requests = new AtomicInteger();
        var formBody = new AtomicReference<String>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/token", exchange -> {
            requests.incrementAndGet();
            formBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response = "{\"access_token\":\"test-token\",\"expires_in\":60}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (var output = exchange.getResponseBody()) {
                output.write(response);
            }
        });
        server.start();
        try {
            var provider = new FleetServiceTokenProvider(
                    "http://127.0.0.1:" + server.getAddress().getPort() + "/token",
                    "shipment-service", "test-secret");
            assertThat(provider.getToken()).isEqualTo("test-token");
            assertThat(provider.getToken()).isEqualTo("test-token");
            assertThat(requests).hasValue(1);
            assertThat(formBody.get()).contains("grant_type=client_credentials")
                    .contains("client_id=shipment-service")
                    .contains("client_secret=test-secret");
        } finally {
            server.stop(0);
        }
    }
}
