package kata5;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

public final class FibonacciClient implements AutoCloseable {
    private final URI baseUrl;
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    public FibonacciClient(String baseUrl) {
        this.baseUrl = URI.create(baseUrl);
    }

    public Reply get(String route, int terms) throws IOException, InterruptedException {
        HttpResponse<String> response = client.send(requestFor(route, terms), HttpResponse.BodyHandlers.ofString());
        return new Reply(response.statusCode(), response.headers().firstValue("X-Node").orElse("-"), response.body());
    }

    private HttpRequest requestFor(String route, int terms) {
        return HttpRequest.newBuilder(baseUrl.resolve(route + "?n=" + terms))
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();
    }

    @Override
    public void close() {
        client.close();
    }
}