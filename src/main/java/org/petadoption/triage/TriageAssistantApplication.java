package org.petadoption.triage;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class TriageAssistantApplication {

    /** The profile that turns on the MCP server; set here because it must exist before the context starts. */
    public static final String MCP_SERVER_PROFILE = "mcp-server";

    public static void main(String[] args) {
        var application = new SpringApplication(TriageAssistantApplication.class);
        if (args.length > 0 && args[0].equals("mcp-server")) {
            application.setAdditionalProfiles(MCP_SERVER_PROFILE);
        }
        application.run(args);
    }
}
