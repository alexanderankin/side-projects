package side.scratch.mlsclient;

import lombok.SneakyThrows;
import side.scratch.mls.MlsDevice;
import side.scratch.mlsdelivery.Delivery;
import side.scratch.mlsdelivery.DeliveryEncoding;
import side.scratch.mlsdelivery.DeliveryService;
import side.scratch.mlsdelivery.Json;
import side.scratch.mlsdelivery.Publication;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

public final class HttpDeliveryService implements DeliveryService {
    private final URI base;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public HttpDeliveryService(URI base) {
        this.base = base;
    }

    @Override
    public void createGroup(String groupId, String creator) {
        request("/groups/" + DeliveryEncoding.groupId(groupId), creator, Boolean.class);
    }

    @Override
    public void publishKeyPackage(String device, String wire) {
        request("/keys/" + MlsDevice.validateDeviceId(device), wire, Boolean.class);
    }

    @Override
    public String takeKeyPackage(String device) {
        return request("/keys/" + MlsDevice.validateDeviceId(device) + "/take", "", String.class);
    }

    @Override
    public boolean publish(String groupId, Publication publication) {
        return request("/groups/" + DeliveryEncoding.groupId(groupId) + "/publish", publication, Boolean.class);
    }

    @Override
    public List<Delivery> poll(String device, long after) {
        return List.of(request("/inbox/" + MlsDevice.validateDeviceId(device) + "/" + after, null, Delivery[].class));
    }

    @SneakyThrows
    private <T> T request(String path, Object body, Class<T> type) {
        var request = HttpRequest.newBuilder(base.resolve(path)).timeout(Duration.ofSeconds(15));
        if (body != null) {
            request.header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(Json.MAPPER.writeValueAsBytes(body)));
        }
        HttpResponse<byte[]> response;
        try {
            response = http.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw e;
        }
        if (response.statusCode() != 200) {
            throw new IllegalStateException("Relay returned HTTP " + response.statusCode());
        }
        return Json.MAPPER.readValue(response.body(), type);
    }
}
