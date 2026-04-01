package com.jlaude.adapters.anthropic;

import com.anthropic.models.messages.MessageParam;
import com.jlaude.domain.model.*;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AnthropicLlmClientTest {

    @Test
    void convertsToolDefinitionToSdkFormat() {
        var def = new ToolDefinition(
                "bash", "Bash", "Execute commands",
                """
                {"type":"object","properties":{"command":{"type":"string","description":"The command to run"}},"required":["command"]}
                """,
                PermissionLevel.ASK_USER
        );

        var sdkTool = AnthropicLlmClient.toSdkTool(def);

        assertThat(sdkTool).isNotNull();
        assertThat(sdkTool.name()).isEqualTo("bash");
        assertThat(sdkTool.description()).hasValue("Execute commands");
        assertThat(sdkTool.inputSchema()).isNotNull();
        assertThat(sdkTool.inputSchema().required()).hasValue(List.of("command"));
    }

    @Test
    void convertsToolDefinitionWithoutRequiredField() {
        var def = new ToolDefinition(
                "list", "List", "List files",
                """
                {"type":"object","properties":{"path":{"type":"string"}}}
                """,
                PermissionLevel.ALWAYS_ALLOW
        );

        var sdkTool = AnthropicLlmClient.toSdkTool(def);

        assertThat(sdkTool).isNotNull();
        assertThat(sdkTool.name()).isEqualTo("list");
        assertThat(sdkTool.inputSchema().required()).isEmpty();
    }

    @Test
    void convertsUserMessageToSdkFormat() {
        var messages = List.<Message>of(new UserMessage("hello"));

        var sdkMessages = AnthropicLlmClient.toSdkMessages(messages);

        assertThat(sdkMessages).hasSize(1);
        assertThat(sdkMessages.getFirst().role()).isEqualTo(MessageParam.Role.USER);
    }

    @Test
    void convertsAssistantMessageWithTextBlockToSdkFormat() {
        var messages = List.<Message>of(
                new AssistantMessage(List.of(new TextBlock("hi there")))
        );

        var sdkMessages = AnthropicLlmClient.toSdkMessages(messages);

        assertThat(sdkMessages).hasSize(1);
        assertThat(sdkMessages.getFirst().role()).isEqualTo(MessageParam.Role.ASSISTANT);
    }

    @Test
    void convertsMultipleMessagesToSdkFormat() {
        var messages = List.<Message>of(
                new UserMessage("hello"),
                new AssistantMessage(List.of(new TextBlock("hi there"))),
                new UserMessage("how are you?")
        );

        var sdkMessages = AnthropicLlmClient.toSdkMessages(messages);

        assertThat(sdkMessages).hasSize(3);
        assertThat(sdkMessages.get(0).role()).isEqualTo(MessageParam.Role.USER);
        assertThat(sdkMessages.get(1).role()).isEqualTo(MessageParam.Role.ASSISTANT);
        assertThat(sdkMessages.get(2).role()).isEqualTo(MessageParam.Role.USER);
    }

    @Test
    void skipsSystemMessagesInConversion() {
        var messages = List.<Message>of(
                new SystemMessage("You are helpful"),
                new UserMessage("hello")
        );

        var sdkMessages = AnthropicLlmClient.toSdkMessages(messages);

        assertThat(sdkMessages).hasSize(1);
        assertThat(sdkMessages.getFirst().role()).isEqualTo(MessageParam.Role.USER);
    }

    @Test
    void convertsAssistantMessageWithToolUseBlock() {
        var messages = List.<Message>of(
                new AssistantMessage(List.of(
                        new ToolUseBlock("tool-1", "bash", "{\"command\":\"ls\"}")
                ))
        );

        var sdkMessages = AnthropicLlmClient.toSdkMessages(messages);

        assertThat(sdkMessages).hasSize(1);
        assertThat(sdkMessages.getFirst().role()).isEqualTo(MessageParam.Role.ASSISTANT);
    }

    @Test
    void convertsToolDefinitionWithMultipleProperties() {
        var def = new ToolDefinition(
                "edit", "Edit", "Edit a file",
                """
                {"type":"object","properties":{"file":{"type":"string"},"content":{"type":"string"},"line":{"type":"integer"}},"required":["file","content"]}
                """,
                PermissionLevel.ASK_USER
        );

        var sdkTool = AnthropicLlmClient.toSdkTool(def);

        assertThat(sdkTool.name()).isEqualTo("edit");
        assertThat(sdkTool.inputSchema().required()).hasValue(List.of("file", "content"));
        assertThat(sdkTool.inputSchema().properties()).isPresent();
    }
}
