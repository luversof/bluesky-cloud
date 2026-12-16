package io.github.luversof.cloud.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.io.ClassPathResource;

import com.sun.net.httpserver.HttpServer;

/** 배포로 내려간 pod 에 연결하지 못하면 다시 보내는지, application-k8sdev.yaml 의 default-filters 로 본다. */
class ConnectionRetryTest {

  private static final String FILTERS = "spring.cloud.gateway.server.webflux.default-filters";

  @Test
  void retriesOnlyWhenConnectionFails() throws Exception {
    var loopback = InetAddress.getByName("127.0.0.1");
    var errors = new AtomicInteger();
    var alive = HttpServer.create(new InetSocketAddress(loopback, 0), 0);
    alive.createContext(
        "/ok",
        exchange -> {
          var body = exchange.getRequestBody().readAllBytes();
          exchange.sendResponseHeaders(200, body.length == 0 ? -1 : body.length);
          exchange.getResponseBody().write(body);
          exchange.close();
        });
    alive.createContext(
        "/error",
        exchange -> {
          errors.incrementAndGet();
          exchange.sendResponseHeaders(500, -1);
          exchange.close();
        });
    alive.start();
    int deadPort;
    try (var socket = new ServerSocket(0, 1, loopback)) {
      deadPort = socket.getLocalPort();
    }
    int alivePort = alive.getAddress().getPort();

    try (var context =
            new SpringApplicationBuilder(TestApplication.class)
                .web(WebApplicationType.REACTIVE)
                .run(arguments(deadPort, alivePort));
        var client = HttpClient.newHttpClient()) {
      var base = "http://127.0.0.1:" + context.getEnvironment().getProperty("local.server.port");
      for (int i = 0; i < 4; i++) {
        var get = HttpRequest.newBuilder(URI.create(base + "/ok")).build();
        assertThat(client.send(get, BodyHandlers.ofString()).statusCode()).isEqualTo(200);
        var post =
            HttpRequest.newBuilder(URI.create(base + "/ok"))
                .POST(BodyPublishers.ofString("body"))
                .build();
        assertThat(client.send(post, BodyHandlers.ofString()).body()).isEqualTo("body");
      }
      // 앱이 실제로 낸 500 은 반복하지 않는다
      var error = HttpRequest.newBuilder(URI.create(base + "/error")).build();
      assertThat(client.send(error, BodyHandlers.ofString()).statusCode()).isEqualTo(500);
      assertThat(errors).hasValue(1);
    } finally {
      alive.stop(0);
    }
  }

  private static String[] arguments(int... ports) throws IOException {
    var args =
        new ArrayList<>(
            List.of(
                "--spring.config.location=optional:classpath:/none/",
                "--server.port=0",
                "--eureka.client.enabled=false",
                "--spring.cloud.kubernetes.enabled=false",
                "--spring.boot.admin.client.enabled=false",
                "--spring.cloud.gateway.server.webflux.routes[0].id=svc",
                "--spring.cloud.gateway.server.webflux.routes[0].uri=lb://svc",
                "--spring.cloud.gateway.server.webflux.routes[0].predicates[0]=Path=/**"));
    for (int i = 0; i < ports.length; i++) {
      args.add(
          "--spring.cloud.discovery.client.simple.instances.svc[%d].uri=http://127.0.0.1:%d"
              .formatted(i, ports[i]));
    }
    for (var source :
        new YamlPropertySourceLoader()
            .load("k8sdev", new ClassPathResource("application-k8sdev.yaml"))) {
      for (var name : ((EnumerablePropertySource<?>) source).getPropertyNames()) {
        if (name.startsWith(FILTERS)) {
          args.add("--" + name + "=" + source.getProperty(name));
        }
      }
    }
    return args.toArray(String[]::new);
  }

  @SpringBootConfiguration
  @EnableAutoConfiguration
  static class TestApplication {}
}
