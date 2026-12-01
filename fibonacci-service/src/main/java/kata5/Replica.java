package kata5;

public record Replica(String id, String service, String host, int port) {

    public String address() {
        return isLocalHost() ? "host.docker.internal" : host;
    }

    public String healthUrl() {
        return "http://" + address() + ":" + port + "/health";
    }

    private boolean isLocalHost() {
        return "localhost".equals(host) || "127.0.0.1".equals(host) || "0.0.0.0".equals(host);
    }
}