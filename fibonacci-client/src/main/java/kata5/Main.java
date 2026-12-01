package kata5;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public class Main {
    private static final List<String> ROUTES = List.of("/api/v1/fibonacci/", "/api/v2/fibonacci/");
    private static final int TERMS = 10;

    static void main(String[] args) throws InterruptedException {
        String baseUrl = args.length > 0 ? args[0] : "http://localhost:8090";
        int requests = args.length > 1 ? Integer.parseInt(args[1]) : 6;
        try (FibonacciClient client = new FibonacciClient(baseUrl)) {
            for (String route : ROUTES) {
                check(client, route, requests);
            }
        }
    }

    private static void check(FibonacciClient client, String route, int requests) throws InterruptedException {
        System.out.println("== GET " + route + "?n=" + TERMS);
        Map<String, Integer> repliesByNode = new TreeMap<>();
        for (int i = 1; i <= requests; i++) {
            try {
                Reply reply = client.get(route, TERMS);
                System.out.printf("%d. %d | X-Node: %s | %s%n", i, reply.status(), reply.node(), reply.body());
                repliesByNode.merge(reply.node(), 1, Integer::sum);
            } catch (IOException e) {
                System.out.printf("%d. Sin respuesta (%s)%n", i, e.getClass().getSimpleName());
            }
        }
        System.out.println("Respuestas por réplica: " + repliesByNode);
        System.out.println();
    }
}