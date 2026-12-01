package kata5;

import com.google.gson.Gson;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;

public final class ConsulRegistry {
    private final URI consul;
    private final Gson gson = new Gson();

    public ConsulRegistry(String consul) {
        this.consul = URI.create(consul);
    }

    public void register(Replica replica) throws IOException, InterruptedException {
        try (HttpClient client = client()) {
            HttpResponse<String> response = client.send(requestFor(replica), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() / 100 != 2) {
                throw new IOException("Consul rechazó el registro (HTTP " + response.statusCode() + "): " + response.body());
            }
        }
    }

    private static HttpClient client() {
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
    }

    private HttpRequest requestFor(Replica replica) {
        return HttpRequest
                .newBuilder(consul.resolve("/v1/agent/service/register"))
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(jsonOf(replica)))
                .build();
    }

    private String jsonOf(Replica replica) {
        return gson.toJson(Map.of(
                "ID", replica.id(),
                "Name", replica.service(),
                "Address", replica.address(),
                "Port", replica.port(),
                "Check", Map.of(
                        "HTTP", replica.healthUrl(),
                        "Interval", "5s",
                        "Timeout", "2s",
                        "DeregisterCriticalServiceAfter", "10m"
                )
        ));
    }
}