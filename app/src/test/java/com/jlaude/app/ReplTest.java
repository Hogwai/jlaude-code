package com.jlaude.app;

import com.jlaude.adapters.registry.InMemoryToolRegistry;
import com.jlaude.adapters.terminal.JLineTerminalInput;
import com.jlaude.adapters.tools.BashTool;
import com.jlaude.domain.model.*;
import com.jlaude.ports.LlmClient;
import com.jlaude.ports.PermissionDecision;
import com.jlaude.ports.TerminalInput;
import com.jlaude.ports.TerminalOutput;
import org.junit.jupiter.api.Test;

import java.util.*;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;

class ReplTest {
    @Test void singleTurnConversation() {
        var outputLog = new ArrayList<String>();
        var fakeInput = fakeInput("hello");
        var fakeLlm = fakeLlm(events -> {
            events.accept(new TextDelta("Hi there!"));
            events.accept(new QueryComplete(new AssistantMessage(List.of(new TextBlock("Hi there!")))));
        });
        var repl = new Repl(fakeInput, loggingOutput(outputLog), fakeLlm,
                new InMemoryToolRegistry(), (_, _) -> PermissionDecision.ALLOW_ONCE,
                "system", new TokenBudget(100_000, 10_000), "claude-sonnet-4-6");
        repl.run();
        assertThat(outputLog).contains("Hi there!");
    }

    @Test void toolUseLoopExecutesToolAndContinues() {
        var outputLog = new ArrayList<String>();
        var fakeInput = fakeInput("list files");
        int[] callCount = {0};
        var fakeLlm = new LlmClient() {
            @Override public void stream(QueryParams params, Consumer<StreamEvent> onEvent) {
                callCount[0]++;
                if (callCount[0] == 1) {
                    onEvent.accept(new ToolUseStart("t1", "bash"));
                    onEvent.accept(new ToolUseEnd("t1", "{\"command\":\"echo hi\"}"));
                    onEvent.accept(new QueryComplete(new AssistantMessage(
                            List.of(new ToolUseBlock("t1", "bash", "{\"command\":\"echo hi\"}")))));
                } else {
                    onEvent.accept(new TextDelta("Here are the files."));
                    onEvent.accept(new QueryComplete(new AssistantMessage(List.of(new TextBlock("Here are the files.")))));
                }
            }
        };
        var registry = new InMemoryToolRegistry();
        registry.register(new BashTool());
        var repl = new Repl(fakeInput, loggingOutput(outputLog), fakeLlm, registry,
                (_, _) -> PermissionDecision.ALLOW_ONCE, "system", new TokenBudget(100_000, 10_000), "claude-sonnet-4-6");
        repl.run();
        assertThat(callCount[0]).isEqualTo(2);
        assertThat(outputLog).contains("Here are the files.");
    }

    @Test void callsRenderInputZoneBeforeEachReadLine() {
        var log = new ArrayList<String>();
        var fakeInput = fakeInput("hello");
        var fakeLlm = fakeLlm(events -> {
            events.accept(new TextDelta("Hi!"));
            events.accept(new QueryComplete(new AssistantMessage(List.of(new TextBlock("Hi!")))));
        });
        var trackingOutput = new TerminalOutput() {
            @Override public void renderText(String text) { log.add("text"); }
            @Override public void renderMarkdown(String md) { log.add("md"); }
            @Override public void renderToolUse(String n, String i) {}
            @Override public void renderToolResult(ToolResult r) {}
            @Override public void renderCost(Cost c) {}
            @Override public void renderSpinner(String m) {}
            @Override public void clearSpinner() {}
            @Override public void clear() {}
            @Override public void renderInputZone(String dir, String model) { log.add("inputZone:" + model); }
            @Override public void renderSeparator() { log.add("separator"); }
        };
        var repl = new Repl(fakeInput, trackingOutput, fakeLlm,
                new InMemoryToolRegistry(), (_, _) -> PermissionDecision.ALLOW_ONCE,
                "system", new TokenBudget(100_000, 10_000), "claude-sonnet-4-6");
        repl.run();
        assertThat(log).containsSubsequence("inputZone:claude-sonnet-4-6", "separator");
    }

    @Test void callsRenderSeparatorAfterInput() {
        var separatorBeforeText = new boolean[]{false};
        var textSeen = new boolean[]{false};
        var fakeInput = fakeInput("hello");
        var fakeLlm = fakeLlm(events -> {
            events.accept(new TextDelta("Hi!"));
            events.accept(new QueryComplete(new AssistantMessage(List.of(new TextBlock("Hi!")))));
        });
        var trackingOutput = new TerminalOutput() {
            @Override public void renderText(String text) {}
            @Override public void renderMarkdown(String md) { textSeen[0] = true; }
            @Override public void renderToolUse(String n, String i) {}
            @Override public void renderToolResult(ToolResult r) {}
            @Override public void renderCost(Cost c) {}
            @Override public void renderSpinner(String m) {}
            @Override public void clearSpinner() {}
            @Override public void clear() {}
            @Override public void renderInputZone(String dir, String model) {}
            @Override public void renderSeparator() {
                if (!textSeen[0]) separatorBeforeText[0] = true;
            }
        };
        var repl = new Repl(fakeInput, trackingOutput, fakeLlm,
                new InMemoryToolRegistry(), (_, _) -> PermissionDecision.ALLOW_ONCE,
                "system", new TokenBudget(100_000, 10_000), "claude-sonnet-4-6");
        repl.run();
        assertThat(separatorBeforeText[0]).isTrue();
    }

    @Test
    void toolUseLoopSendsToolResultMessage() {
        var fakeInput = fakeInput("do something");
        var sentMessages = new ArrayList<List<Message>>();
        int[] callCount = {0};
        var fakeLlm = new LlmClient() {
            @Override
            public void stream(QueryParams params, Consumer<StreamEvent> onEvent) {
                sentMessages.add(new ArrayList<>(params.messages()));
                callCount[0]++;
                if (callCount[0] == 1) {
                    onEvent.accept(new ToolUseStart("t1", "bash"));
                    onEvent.accept(new ToolUseEnd("t1", "{\"command\":\"echo hi\"}"));
                    onEvent.accept(new QueryComplete(new AssistantMessage(
                            List.of(new ToolUseBlock("t1", "bash", "{\"command\":\"echo hi\"}")))));
                } else {
                    onEvent.accept(new TextDelta("Done."));
                    onEvent.accept(new QueryComplete(new AssistantMessage(List.of(new TextBlock("Done.")))));
                }
            }
        };
        var registry = new InMemoryToolRegistry();
        registry.register(new BashTool());
        var repl = new Repl(fakeInput, loggingOutput(new ArrayList<>()), fakeLlm, registry,
                (_, _) -> PermissionDecision.ALLOW_ONCE, "system", new TokenBudget(100_000, 10_000), "claude-sonnet-4-6");
        repl.run();

        var secondCallMsgs = sentMessages.get(1);
        var lastMsg = secondCallMsgs.getLast();
        assertThat(lastMsg).isInstanceOf(ToolResultMessage.class);
        var toolResultMsg = (ToolResultMessage) lastMsg;
        assertThat(toolResultMsg.toolResults()).hasSize(1);
        assertThat(toolResultMsg.toolResults()
                                .getFirst()
                                .toolUseId()).isEqualTo("t1");
    }

    private TerminalInput fakeInput(String... lines) {
        Queue<String> queue = new LinkedList<>(Arrays.asList(lines));
        return _ -> {
            if (queue.isEmpty()) throw new JLineTerminalInput.JlaudeExitException();
            return queue.poll();
        };
    }

    private TerminalOutput loggingOutput(List<String> log) {
        return new TerminalOutput() {
            @Override public void renderText(String text) { log.add(text); }
            @Override public void renderMarkdown(String md) { log.add(md); }
            @Override public void renderToolUse(String name, String input) { log.add("tool:" + name); }
            @Override public void renderToolResult(ToolResult r) {
                switch (r) {
                    case ToolSuccess(var output) -> log.add("result:" + output);
                    case ToolError(var error) -> log.add("error:" + error);
                }
            }
            @Override public void renderCost(Cost c) {}
            @Override public void renderSpinner(String msg) {}
            @Override public void clearSpinner() {}
            @Override public void clear() {}
            @Override public void renderInputZone(String dir, String model) {}
            @Override public void renderSeparator() {}
        };
    }

    private LlmClient fakeLlm(Consumer<Consumer<StreamEvent>> behavior) {
        return (_, onEvent) -> behavior.accept(onEvent);
    }
}
