package com.jlaude.domain.model;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DomainModelTest {

    @Test
    void messageHierarchyIsSealed() {
        var user = new UserMessage("hello");
        var assistant = new AssistantMessage(List.of(new TextBlock("hi")));
        var system = new SystemMessage("you are helpful");

        assertThat(user).isInstanceOf(Message.class);
        assertThat(assistant).isInstanceOf(Message.class);
        assertThat(system).isInstanceOf(Message.class);
    }

    @Test
    void contentBlockHierarchyIsSealed() {
        var text = new TextBlock("hello");
        var toolUse = new ToolUseBlock("id-1", "bash", "{\"command\":\"ls\"}");
        var thinking = new ThinkingBlock("let me think...");

        assertThat(text).isInstanceOf(ContentBlock.class);
        assertThat(toolUse).isInstanceOf(ContentBlock.class);
        assertThat(thinking).isInstanceOf(ContentBlock.class);
    }

    @Test
    void toolResultBlockIsContentBlock() {
        var block = new ToolResultBlock("tool-1", "file contents here", false);
        assertThat(block).isInstanceOf(ContentBlock.class);
        assertThat(block.toolUseId()).isEqualTo("tool-1");
        assertThat(block.content()).isEqualTo("file contents here");
        assertThat(block.isError()).isFalse();
    }

    @Test
    void toolResultBlockErrorCase() {
        var block = new ToolResultBlock("tool-2", "not found", true);
        assertThat(block.isError()).isTrue();
    }

    @Test
    void toolResultMessageIsMessage() {
        var blocks = List.of(
                new ToolResultBlock("t1", "output1", false),
                new ToolResultBlock("t2", "error", true)
        );
        var msg = new ToolResultMessage(blocks);
        assertThat(msg).isInstanceOf(Message.class);
        assertThat(msg.toolResults()).hasSize(2);
    }

    @Test
    void toolResultHierarchyIsSealed() {
        var success = new ToolSuccess("output");
        var error = new ToolError("something went wrong");

        assertThat(success).isInstanceOf(ToolResult.class);
        assertThat(error).isInstanceOf(ToolResult.class);
        assertThat(success.output()).isEqualTo("output");
        assertThat(error.error()).isEqualTo("something went wrong");
    }

    @Test
    void costAddition() {
        var a = new Cost(100, 50, 0.01);
        var b = new Cost(200, 100, 0.02);
        var total = a.add(b);

        assertThat(total.inputTokens()).isEqualTo(300);
        assertThat(total.outputTokens()).isEqualTo(150);
        assertThat(total.dollars()).isCloseTo(0.03, org.assertj.core.data.Offset.offset(0.0001));
    }

    @Test
    void streamEventExhaustiveSwitch() {
        StreamEvent event = new TextDelta("hello");

        String result = switch (event) {
            case TextDelta(var text) -> "text: " + text;
            case ToolUseStart(_, var toolName) -> "tool start: " + toolName;
            case ToolUseEnd(var toolId, _) -> "tool end: " + toolId;
            case ToolResultEvent _ -> "tool result";
            case CostUpdate(var cost) -> "cost: " + cost.dollars();
            case QueryComplete _ -> "complete";
            case QueryError(var error) -> "error: " + error;
            case PermissionDenied(var toolName, _, _, _) -> "denied: " + toolName;
        };

        assertThat(result).isEqualTo("text: hello");
    }

    @Test
    void queryParamsConstruction() {
        var params = new QueryParams(
                List.of(new UserMessage("hello")),
                List.of(),
                "system prompt",
                new TokenBudget(100_000, 10_000)
        );

        assertThat(params.messages()).hasSize(1);
        assertThat(params.systemPrompt()).isEqualTo("system prompt");
        assertThat(params.budget().maxInputTokens()).isEqualTo(100_000);
    }

    @Test
    void toolDefinitionConstruction() {
        var def = new ToolDefinition(
                "bash",
                "Bash",
                "Execute shell commands",
                "{\"type\":\"object\",\"properties\":{\"command\":{\"type\":\"string\"}},\"required\":[\"command\"]}",
                PermissionLevel.ASK_USER
        );

        assertThat(def.name()).isEqualTo("bash");
        assertThat(def.requiredPermission()).isEqualTo(PermissionLevel.ASK_USER);
    }
}
