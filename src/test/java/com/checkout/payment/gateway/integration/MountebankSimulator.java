package com.checkout.payment.gateway.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

final class MountebankSimulator implements AutoCloseable {

  private static final Duration TIMEOUT = Duration.ofSeconds(10);
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();

  private final Process process;
  private final String bankUrl;
  private final URI imposterUrl;

  private MountebankSimulator(Process process, String adminUrl, int bankPort) {
    this.process = process;
    bankUrl = "http://127.0.0.1:" + bankPort;
    imposterUrl = URI.create(adminUrl + "/imposters/" + bankPort);
  }

  static MountebankSimulator start() throws Exception {
    Process process;
    try {
      process = new ProcessBuilder("node", "src/test/support/start-mountebank.cjs")
          .redirectError(ProcessBuilder.Redirect.INHERIT)
          .start();
    } catch (IOException e) {
      throw new IllegalStateException("Install Node.js and run npm ci before running the tests", e);
    }

    try {
      String adminPort = CompletableFuture.supplyAsync(() -> readStartupPort(process))
          .get(TIMEOUT.toSeconds(), TimeUnit.SECONDS);
      if (adminPort == null) {
        throw new IllegalStateException("Mountebank exited during startup. Run npm ci and check its output.");
      }
      String adminUrl = "http://127.0.0.1:" + Integer.parseInt(adminPort);
      JsonNode config = JSON.readTree(Path.of("imposters/bank_simulator.ejs").toFile());
      ObjectNode imposter = (ObjectNode) config.required("imposters").required(0);
      imposter.remove("port");
      imposter.put("recordRequests", true);

      JsonNode created = send(HttpRequest.newBuilder(URI.create(adminUrl + "/imposters"))
          .header("Content-Type", "application/json")
          .POST(HttpRequest.BodyPublishers.ofString(imposter.toString())), 201);
      return new MountebankSimulator(process, adminUrl, created.required("port").intValue());
    } catch (Exception e) {
      process.destroyForcibly();
      throw e;
    }
  }

  String url() {
    return bankUrl;
  }

  void clearRequests() throws Exception {
    send(HttpRequest.newBuilder(URI.create(imposterUrl + "/savedRequests")).DELETE(), 200);
  }

  ArrayNode requests() throws Exception {
    return (ArrayNode) send(HttpRequest.newBuilder(imposterUrl).GET(), 200).required("requests");
  }

  void stubDelayedApproval(Duration delay) throws Exception {
    String stub = """
        {
          "index": 0,
          "stub": {
            "predicates": [{"equals": {"method": "POST", "path": "/payments"}}],
            "responses": [{
              "is": {"statusCode": 200, "body": {"authorized": true}},
              "behaviors": [{"wait": %d}]
            }]
          }
        }
        """.formatted(delay.toMillis());
    send(HttpRequest.newBuilder(URI.create(imposterUrl + "/stubs"))
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(stub)), 200);
  }

  void removeDelayedApproval() throws Exception {
    send(HttpRequest.newBuilder(URI.create(imposterUrl + "/stubs/0")).DELETE(), 200);
  }

  private static JsonNode send(HttpRequest.Builder request, int expectedStatus) throws Exception {
    HttpResponse<String> response = HTTP.send(request.timeout(TIMEOUT)
        .header("Accept", "application/json").build(), HttpResponse.BodyHandlers.ofString());
    if (response.statusCode() != expectedStatus) {
      throw new IllegalStateException("Mountebank returned " + response.statusCode()
          + " for " + response.uri() + ": " + response.body());
    }
    return JSON.readTree(response.body());
  }

  private static String readStartupPort(Process process) {
    try {
      return process.inputReader().readLine();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  @Override
  public void close() throws InterruptedException {
    process.destroy();
    if (!process.waitFor(5, TimeUnit.SECONDS)) {
      process.destroyForcibly();
    }
  }
}
