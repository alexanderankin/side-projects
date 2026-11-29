package side.scratch.mlsclient;

import lombok.RequiredArgsConstructor;
import picocli.CommandLine;
import picocli.CommandLine.Command;
import picocli.CommandLine.Option;
import picocli.CommandLine.Parameters;
import side.scratch.mls.CipherSuite;

import java.io.PrintWriter;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Scanner;

@Command(name = "mls-client", mixinStandardHelpOptions = true, description = "Open an interactive MLS client.")
public final class MlsCli implements Runnable {
    @Option(names = "--device", required = true)
    private String device;

    @Option(names = "--suite", defaultValue = "ML_KEM_768_ML_DSA_65")
    private CipherSuite suite;

    @Option(names = "--server", defaultValue = "http://127.0.0.1:8080")
    private URI server;

    @Option(names = "--store")
    private Path store;

    public static void main(String[] args) {
        System.exit(new CommandLine(new MlsCli()).execute(args));
    }

    @Override
    public void run() {
        ClientStore persistence = store == null ? new InMemoryClientStore() : new FileClientStore(store);
        var client = new MlsClient(device, suite, new HttpDeliveryService(server), persistence);
        var out = new PrintWriter(System.out, true, StandardCharsets.UTF_8);
        var commands = new CommandLine(new SessionCommands(client, out)).setOut(out)
                .setExecutionExceptionHandler((error, cli, parse) -> {
                    cli.getErr().println(error.getMessage());
                    return 1;
                });
        try (var input = new Scanner(System.in, StandardCharsets.UTF_8)) {
            commands.usage(out);
            while (input.hasNextLine()) {
                String line = input.nextLine().strip();
                if (line.equals("exit")) {
                    return;
                }
                if (!line.isEmpty()) {
                    commands.execute(line.split("\\s+"));
                }
            }
        }
    }

    @Command(name = "mls", mixinStandardHelpOptions = true, description = "Enter exit to close this session.")
    @RequiredArgsConstructor
    private static final class SessionCommands implements Runnable {
        private final MlsClient client;
        private final PrintWriter out;

        @Command(name = "key", description = "Print your device's public signing key.")
        void key() {
            out.println(client.publicKey());
        }

        @Command(name = "trust", description = "Pin a device's signing key obtained through a trusted channel.")
        void trust(@Parameters(index = "0", paramLabel = "DEVICE") String other,
                   @Parameters(index = "1", paramLabel = "PUBLIC_KEY") String key) {
            client.trust(other, key);
        }

        @Command(name = "publish-key", description = "Publish a one-time KeyPackage for a future invitation.")
        void publishKey(@Option(names = "--replace", description = "Retire the previous package and publish a fresh one.") boolean replace) {
            client.publishKeyPackage(replace);
        }

        @Command(name = "expect-invite", description = "Register the group ID and inviter from a trusted invitation.")
        void expectInvitation(@Parameters(index = "0", paramLabel = "GROUP") String group,
                              @Parameters(index = "1", paramLabel = "INVITER") String inviter) {
            client.expectInvitation(group, inviter);
        }

        @Command(name = "create", description = "Create a group and print its ID.")
        void create() {
            out.println(client.createGroup());
        }

        @Command(name = "add", description = "Invite a trusted device to a group.")
        void add(@Parameters(index = "0", paramLabel = "GROUP") String group,
                 @Parameters(index = "1", paramLabel = "DEVICE") String other) {
            client.add(group, other);
        }

        @Command(name = "remove", description = "Remove a device from a group.")
        void remove(@Parameters(index = "0", paramLabel = "GROUP") String group,
                    @Parameters(index = "1", paramLabel = "DEVICE") String other) {
            client.remove(group, other);
        }

        @Command(name = "update", description = "Send a Commit to refresh group keys.")
        void update(@Parameters(paramLabel = "GROUP") String group) {
            client.update(group);
        }

        @Command(name = "send", description = "Send a text payload to a group.")
        void send(@Parameters(index = "0", paramLabel = "GROUP") String group,
                  @Parameters(index = "1..*", arity = "1..*", paramLabel = "TEXT") String[] words) {
            client.send(group, String.join(" ", words));
        }

        @Command(name = "sync", description = "Retry pending publication and apply queued MLS messages.")
        void sync() {
            client.sync().forEach(this::print);
        }

        @Command(name = "groups", description = "List active group IDs.")
        void groups() {
            client.groups().forEach(out::println);
        }

        @Command(name = "history", description = "Print local sent and received messages.")
        void history() {
            client.history().forEach(this::print);
        }

        private void print(ClientState.Message message) {
            out.printf("%s %s> %s%n", message.getGroupId(), message.getSender(), message.getText());
        }

        @Override
        public void run() {
            out.println("Enter --help for commands.");
        }
    }
}
