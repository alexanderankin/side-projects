package side.scratch.mlsserver;

import info.ankin.projects.picocli.logback.verbosity.LogbackVerbosityMixin;
import lombok.extern.slf4j.Slf4j;
import picocli.CommandLine;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;
import reactor.netty.http.server.HttpServerRequest;
import reactor.netty.http.server.HttpServerResponse;
import side.scratch.mlsdelivery.DeliveryService;
import side.scratch.mlsdelivery.Json;
import side.scratch.mlsdelivery.Publication;
import tools.jackson.core.JacksonException;

import java.io.ByteArrayOutputStream;
import java.nio.file.Path;
import java.util.concurrent.Callable;

@Slf4j
@CommandLine.Command(name = "mls-server", mixinStandardHelpOptions = true)
public final class MlsHttpServer implements Runnable {
    private static final int MAX_REQUEST_BYTES = 3 * 1024 * 1024;

    @CommandLine.Option(names = "--port", defaultValue = "8080")
    private int port;

    @CommandLine.Option(names = "--store")
    private Path store;

    @CommandLine.Mixin
    LogbackVerbosityMixin logbackVerbosityMixin;

    public static void main(String[] args) {
        System.exit(new CommandLine(new MlsHttpServer()).execute(args));
    }

    @Override
    public void run() {
        var relay = new MlsRelay(
                store == null
                        ? new InMemoryServerStore()
                        : new FileServerStore(store)
        );
        try (var server = bind(port, relay)) {
            System.out.println("MLS relay listening at http://127.0.0.1:" + server.port());
            server.server.onDispose().block();
        }
    }

    public static Listener bind(int port, DeliveryService relay) {
        var server = HttpServer.create().host("127.0.0.1").port(port)
                .route(routes -> routes
                        .post("/keys/{device}", (req, res) -> reply(res, body(req, String.class).map(wire -> () -> {
                            relay.publishKeyPackage(req.param("device"), wire);
                            return true;
                        })))
                        .post("/keys/{device}/take", (req, res) -> reply(res,
                                Mono.just(() -> relay.takeKeyPackage(req.param("device")))))
                        .post("/groups/{id}", (req, res) -> reply(res, body(req, String.class).map(creator -> () -> {
                            relay.createGroup(req.param("id"), creator);
                            return true;
                        })))
                        .post("/groups/{id}/publish", (req, res) -> reply(res, body(req, Publication.class).map(outgoing ->
                                () -> relay.publish(req.param("id"), outgoing))))
                        .get("/inbox/{device}/{after}", (req, res) -> reply(res, Mono.just(
                                () -> relay.poll(req.param("device"), Long.parseLong(req.param("after")))))))
                .bindNow();
        return new Listener(server);
    }

    public static final class Listener implements AutoCloseable {
        private final DisposableServer server;

        private Listener(DisposableServer server) {
            this.server = server;
        }

        public int port() {
            return server.port();
        }

        @Override
        public void close() {
            server.disposeNow();
        }
    }

    private static <T> Mono<T> body(HttpServerRequest request, Class<T> type) {
        return request.receive().asByteArray().collect(ByteArrayOutputStream::new, (buffer, data) -> {
            if (data.length > MAX_REQUEST_BYTES - buffer.size()) {
                throw new IllegalArgumentException("Request body too large");
            }
            buffer.writeBytes(data);
        }).map(bytes -> {
            try {
                T value = Json.MAPPER.readValue(bytes.toByteArray(), type);
                if (value == null) {
                    throw new IllegalArgumentException("Request body is required");
                }
                return value;
            } catch (JacksonException e) {
                throw new IllegalArgumentException("Invalid request JSON", e);
            }
        });
    }

    private static Mono<Void> reply(HttpServerResponse response, Mono<Callable<Object>> operation) {
        return operation.flatMap(action -> Mono.fromCallable(() -> Json.MAPPER.writeValueAsBytes(action.call()))
                        .subscribeOn(Schedulers.boundedElastic()))
                .flatMap(bytes -> response.header("Content-Type", "application/json")
                        .sendByteArray(Mono.just(bytes)).then())
                .onErrorResume(IllegalArgumentException.class, e -> response.status(400).send().then())
                .onErrorResume(e -> {
                    log.warn("MLS relay request failed", e);
                    return response.status(500).send().then();
                });
    }
}
