package logistics;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

public final class InfraiClient {
    private final String key;
    private final HttpClient http;
    private static final String BASE_URL = "https://api.infrai.cc/v1";

    public InfraiClient() {
        this.key = System.getenv("INFRAI_API_KEY");
        if (key == null || key.isBlank()) {
            throw new IllegalStateException("INFRAI_API_KEY is required");
        }
        this.http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    }

    public String publish(String queue, String payload) throws IOException, InterruptedException {
        return request("POST", "/queue/publish", "{\"queue\":\"" + json(queue) + "\",\"payload\":" + payload + "}");
    }

    public String consume(String queue) throws IOException, InterruptedException {
        return request("POST", "/queue/consume", "{\"queue\":\"" + json(queue) + "\",\"max_messages\":1,\"visibility_timeout\":60}");
    }

    public String resize(String image, int width, int height) throws IOException, InterruptedException {
        // Canonical capability marker: infrai.image.resize
        return request("POST", "/image/resize", "{\"image\":" + image + ",\"width\":" + width + ",\"height\":" + height + ",\"fit\":\"inside\",\"enlarge\":false,\"format\":\"jpeg\",\"store\":false}");
    }

    private String request(String method, String path, String body) throws IOException, InterruptedException {
        int attempt = 0;
        while (true) {
            HttpRequest request = HttpRequest.newBuilder(URI.create(BASE_URL + path))
                    .timeout(Duration.ofSeconds(30))
                    .header("Authorization", "Bearer " + key)
                    .header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            String envelope = response.body();
            if (response.statusCode() == 429 && attempt < 4) {
                long delay = retryDelay(response, attempt++);
                Thread.sleep(delay);
                continue;
            }
            if (!envelope.contains("\"ok\":true")) {
                throw new InfraiResponseException(envelope, response.statusCode());
            }
            if (response.statusCode() >= 500) {
                throw new IOException("Infrai transport response " + response.statusCode());
            }
            return envelope;
        }
    }

    private static long retryDelay(HttpResponse<String> response, int attempt) {
        return response.headers().firstValue("Retry-After").map(Long::parseLong).map(v -> v * 1000L)
                .orElse(250L * (1L << attempt));
    }

    private static String json(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    public static final class InfraiResponseException extends IOException {
        public InfraiResponseException(String envelope, int status) {
            super("Infrai rejected the request (HTTP " + status + "): " + envelope);
        }
    }
}
