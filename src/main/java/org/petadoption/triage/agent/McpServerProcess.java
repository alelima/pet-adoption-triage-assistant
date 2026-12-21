package org.petadoption.triage.agent;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import org.petadoption.triage.TriageAssistantApplication;
import org.petadoption.triage.tools.AnalysisInputs;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Starts this application's own mcp-server command for one analysis and connects to it: the
 * agent reaches the application only through the MCP tools, as any other MCP client would.
 *
 * The server reads files, so the three inputs are written to a private temporary folder (owner
 * only), deleted when the connection closes.
 */
final class McpServerProcess implements AutoCloseable {

    /** Present only inside the packaged jar: there, the server is started through the jar. */
    private static final String JAR_LAUNCHER = "org.springframework.boot.loader.launch.JarLauncher";

    private static final Logger log = LoggerFactory.getLogger(McpServerProcess.class);

    private final Path folder;
    private final McpSyncClient client;

    /** @param serverLog empty: the server logs nothing; otherwise a file for its own logs (diagnosis) */
    McpServerProcess(AnalysisInputs inputs, JsonMapper json, Duration startupTimeout, Duration toolTimeout, String serverLog)
            throws IOException {
        this.folder = Files.createTempDirectory("triage-",
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rwx------")));
        try {
            Path application = write("application.json", inputs.application(), json);
            Path animal = write("animal.json", inputs.animal(), json);
            Path criteria = write("criteria.json", inputs.criteria(), json);

            List<String> arguments = new ArrayList<>(List.of("-cp", System.getProperty("java.class.path"), mainClass(),
                    "mcp-server", "--application=" + application, "--animal=" + animal, "--criteria=" + criteria));
            if (!serverLog.isBlank()) {
                // Into a file, never stdout: stdout carries the protocol. Identifiers only (our logs).
                arguments.addAll(List.of("--logging.threshold.console=OFF", "--logging.file.name=" + serverLog,
                        "--logging.level.root=INFO", "--logging.level.org.petadoption=INFO"));
            }
            var server = ServerParameters.builder(Path.of(System.getProperty("java.home"), "bin", "java").toString())
                    .args(arguments).build();
            this.client = McpClient.sync(new StdioClientTransport(server, new JacksonMcpJsonMapper(json)))
                    .requestTimeout(toolTimeout).initializationTimeout(startupTimeout).build();
            long start = System.nanoTime();
            client.initialize();
            log.info("[{}] MCP server ready in {} ms", inputs.application().id(), (System.nanoTime() - start) / 1_000_000);
        } catch (RuntimeException failure) {
            deleteFolder();
            throw failure;
        }
    }

    McpSyncClient client() {
        return client;
    }

    private Path write(String name, Object value, JsonMapper json) {
        Path file = folder.resolve(name);
        json.writeValue(file.toFile(), value);
        return file;
    }

    private static String mainClass() {
        try {
            Class.forName(JAR_LAUNCHER);
            return JAR_LAUNCHER;
        } catch (ClassNotFoundException notPackaged) {
            return TriageAssistantApplication.class.getName();
        }
    }

    @Override
    public void close() {
        try {
            client.closeGracefully();
        } finally {
            deleteFolder();
        }
    }

    private void deleteFolder() {
        try (Stream<Path> files = Files.walk(folder)) {
            for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(file);
        } catch (IOException ignored) {
            // A leftover temporary folder is owner-only; the OS cleans temporary files.
        }
    }
}
