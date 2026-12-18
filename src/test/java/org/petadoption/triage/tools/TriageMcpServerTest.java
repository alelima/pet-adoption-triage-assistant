package org.petadoption.triage.tools;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.ServerParameters;
import io.modelcontextprotocol.client.transport.StdioClientTransport;
import io.modelcontextprotocol.json.jackson3.JacksonMcpJsonMapper;
import io.modelcontextprotocol.spec.McpSchema.CallToolRequest;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import io.modelcontextprotocol.spec.McpSchema.Tool;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.petadoption.triage.TriageAssistantApplication;
import tools.jackson.databind.json.JsonMapper;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Starts the real mcp-server command in its own JVM and talks to it over stdio, as the agent
 * will. No model involved: this checks the transport, the tool list and what crosses the boundary.
 */
class TriageMcpServerTest {

    private static McpSyncClient client;

    @BeforeAll
    static void startServer() {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        var server = ServerParameters.builder(java)
                .args("-cp", System.getProperty("java.class.path"), TriageAssistantApplication.class.getName(),
                        "mcp-server", "--application=examples/application-claire.json",
                        "--animal=examples/animal-minou.json", "--criteria=examples/criteria-refuge-a.json")
                .build();
        client = McpClient.sync(new StdioClientTransport(server, new JacksonMcpJsonMapper(JsonMapper.builder().build())))
                .requestTimeout(Duration.ofSeconds(30)).initializationTimeout(Duration.ofSeconds(60)).build();
        client.initialize();
    }

    @AfterAll
    static void stopServer() {
        if (client != null) client.closeGracefully();
    }

    private static String call(String tool, Map<String, Object> arguments) {
        var result = client.callTool(new CallToolRequest(tool, arguments));
        assertThat(result.isError()).as(tool).isNotEqualTo(Boolean.TRUE);
        return ((TextContent) result.content().getFirst()).text();
    }

    @Test
    void threeReadOnlyToolsWithoutParameters() {
        assertThat(client.listTools().tools()).extracting(Tool::name)
                .containsExactlyInAnyOrder("read_application", "read_animal_profile", "read_shelter_criteria");
        assertThat(client.listTools().tools()).allSatisfy(tool -> {
            assertThat(tool.annotations().readOnlyHint()).as(tool.name()).isTrue();
            assertThat(tool.annotations().destructiveHint()).as(tool.name()).isFalse();
            assertThat((Map<?, ?>) tool.inputSchema().get("properties")).as(tool.name()).isNullOrEmpty();
        });
    }

    @Test
    void theApplicationCrossesTheBoundaryMinimized() {
        assertThat(call("read_application", Map.of()))
                .contains("\"applicationId\":\"n01-claire-minou\"", "motivationLetter")
                .doesNotContain("Claire", "Tremblay", "claire@example.org", "555-0142", "applicant");
    }

    @Test
    void anArgumentCannotReachAnotherApplication() {
        // The server holds one application; an id sent by a client changes nothing.
        assertThat(call("read_application", Map.of("applicationId", "n02-benoit-gus")))
                .contains("\"applicationId\":\"n01-claire-minou\"").doesNotContain("benoit");
    }

    @Test
    void theAnimalAndTheCriteriaAreServedAsIs() {
        assertThat(call("read_animal_profile", Map.of())).contains("\"id\":\"minou\"", "\"goodWithDogs\":\"NO\"");
        assertThat(call("read_shelter_criteria", Map.of())).contains("\"MAX_HOURS_ALONE\"", "\"value\":10");
    }
}
