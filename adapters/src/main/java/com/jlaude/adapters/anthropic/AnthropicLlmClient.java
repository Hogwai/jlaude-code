package com.jlaude.adapters.anthropic;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.JsonValue;
import com.anthropic.core.http.StreamResponse;
import com.anthropic.helpers.MessageAccumulator;
import com.anthropic.models.messages.*;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jlaude.domain.model.*;
import com.jlaude.domain.model.ContentBlock;
import com.jlaude.domain.model.Message;
import com.jlaude.domain.model.TextDelta;
import com.jlaude.domain.model.ThinkingBlock;
import com.jlaude.ports.AuthProvider;
import com.jlaude.ports.LlmClient;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

public final class AnthropicLlmClient implements LlmClient {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private AnthropicClient client;
    private final String model;
    private final AuthProvider authProvider;

    public AnthropicLlmClient(AuthProvider authProvider, String model) {
        this.authProvider = authProvider;
        this.model = model;
        this.client = buildClient(authProvider);
    }

    public AnthropicLlmClient(AnthropicClient client, String model) {
        this.authProvider = null;
        this.model = model;
        this.client = client;
    }

    private static AnthropicClient buildClient(AuthProvider authProvider) {
        var builder = AnthropicOkHttpClient.builder();
        return switch (authProvider.mode()) {
            case API_KEY -> builder.apiKey(authProvider.getToken()).build();
            case OAUTH -> builder.authToken(authProvider.getToken())
                    .putHeader("anthropic-beta", "oauth-2025-04-20")
                    .putHeader("x-app", "cli")
                    .build();
        };
    }

    @Override
    public void stream(QueryParams params, Consumer<StreamEvent> onEvent) {
        try {
            if (authProvider != null && !authProvider.isValid()) {
                authProvider.refresh();
                this.client = buildClient(authProvider);
            }
            executeStream(params, onEvent);
        } catch (java.util.concurrent.CancellationException _) {
            // User cancelled, just stop
        } catch (Exception e) {
            if (authProvider != null && e.getMessage() != null && e.getMessage()
                                                                   .contains("401")) {
                try {
                    authProvider.refresh();
                    this.client = buildClient(authProvider);
                    executeStream(params, onEvent);
                } catch (Exception retryEx) {
                    onEvent.accept(new QueryError(
                            "Session expired. Please re-run `claude login`. (" + retryEx.getMessage() + ")"));
                }
                return;
            }
            onEvent.accept(new QueryError(e.getMessage() != null ? e.getMessage() : e.getClass()
                                                                                     .getSimpleName()));
        }
    }

    private void executeStream(QueryParams params, Consumer<StreamEvent> onEvent) {
        var sdkParams = toSdkCreateParams(params);
        var accumulator = MessageAccumulator.create();
        var toolInputBuffers = new HashMap<Integer, StringBuilder>();
        var toolIds = new HashMap<Integer, String>();
        var toolNames = new HashMap<Integer, String>();

        try (StreamResponse<RawMessageStreamEvent> stream = client.messages()
                                                                  .createStreaming(sdkParams)) {
            stream.stream()
                  .peek(accumulator::accumulate)
                  .forEach(event -> {
                      if (params.cancelled()
                                .get()) {
                          throw new java.util.concurrent.CancellationException("Stream cancelled");
                      }
                      handleStreamEvent(event, onEvent, toolInputBuffers, toolIds, toolNames);
                  });
        }

        var finalMessage = accumulator.message();
        var blocks = convertContentBlocks(finalMessage.content());
        var usage = finalMessage.usage();
        onEvent.accept(new CostUpdate(new Cost(
                usage.inputTokens(), usage.outputTokens(), 0.0)));
        onEvent.accept(new QueryComplete(new AssistantMessage(blocks)));
    }

    private void handleStreamEvent(RawMessageStreamEvent event, Consumer<StreamEvent> onEvent,
            HashMap<Integer, StringBuilder> toolInputBuffers,
            HashMap<Integer, String> toolIds,
            HashMap<Integer, String> toolNames) {
        event.contentBlockStart().ifPresent(startEvent -> {
            int index = (int) startEvent.index();
            startEvent.contentBlock().toolUse().ifPresent(toolUse -> {
                toolIds.put(index, toolUse.id());
                toolNames.put(index, toolUse.name());
                toolInputBuffers.put(index, new StringBuilder());
                onEvent.accept(new ToolUseStart(toolUse.id(), toolUse.name()));
            });
        });

        event.contentBlockDelta().ifPresent(deltaEvent -> {
            int index = (int) deltaEvent.index();
            deltaEvent.delta().text().ifPresent(textDelta ->
                onEvent.accept(new TextDelta(textDelta.text()))
            );
            deltaEvent.delta().inputJson().ifPresent(inputJson -> {
                var buffer = toolInputBuffers.get(index);
                if (buffer != null) {
                    buffer.append(inputJson.partialJson());
                }
            });
        });

        event.contentBlockStop().ifPresent(stopEvent -> {
            int index = (int) stopEvent.index();
            var id = toolIds.remove(index);
            var buffer = toolInputBuffers.remove(index);
            toolNames.remove(index);
            if (id != null && buffer != null) {
                onEvent.accept(new ToolUseEnd(id, buffer.toString()));
            }
        });

        event.messageDelta().ifPresent(messageDelta -> {
            var usage = messageDelta.usage();
            onEvent.accept(new CostUpdate(new Cost(
                    0, usage.outputTokens(), 0.0
            )));
        });
    }

    private List<ContentBlock> convertContentBlocks(
            List<com.anthropic.models.messages.ContentBlock> sdkBlocks) {
        var result = new ArrayList<ContentBlock>();
        for (var block : sdkBlocks) {
            block.text().ifPresent(textBlock ->
                result.add(new com.jlaude.domain.model.TextBlock(textBlock.text()))
            );
            block.toolUse().ifPresent(toolUse ->
                result.add(new com.jlaude.domain.model.ToolUseBlock(
                        toolUse.id(), toolUse.name(), toolUse._input().toString()))
            );
        }
        return result;
    }

    private MessageCreateParams toSdkCreateParams(QueryParams params) {
        var builder = MessageCreateParams.builder()
                .model(model)
                .maxTokens(params.budget().maxOutputTokens());

        if (params.systemPrompt() != null && !params.systemPrompt().isEmpty()) {
            builder.system(params.systemPrompt());
        }

        builder.messages(toSdkMessages(params.messages()));

        for (var tool : params.tools()) {
            builder.addTool(toSdkTool(tool));
        }

        return builder.build();
    }

    static Tool toSdkTool(ToolDefinition def) {
        try {
            var schemaMap = MAPPER.readValue(def.inputSchema(),
                    new TypeReference<Map<String, Object>>() {});

            var propertiesBuilder = Tool.InputSchema.Properties.builder();

            @SuppressWarnings("unchecked")
            var properties = (Map<String, Object>) schemaMap.get("properties");
            if (properties != null) {
                for (var entry : properties.entrySet()) {
                    propertiesBuilder.putAdditionalProperty(
                            entry.getKey(), JsonValue.from(entry.getValue()));
                }
            }

            var inputSchemaBuilder = Tool.InputSchema.builder()
                    .type(JsonValue.from("object"))
                    .properties(propertiesBuilder.build());

            @SuppressWarnings("unchecked")
            var required = (List<String>) schemaMap.get("required");
            if (required != null) {
                inputSchemaBuilder.required(required);
            }

            var toolBuilder = Tool.builder()
                    .name(def.name())
                    .inputSchema(inputSchemaBuilder.build());

            if (def.description() != null && !def.description().isEmpty()) {
                toolBuilder.description(def.description());
            }

            return toolBuilder.build();

        } catch (Exception e) {
            throw new RuntimeException("Failed to parse tool schema for " + def.name(), e);
        }
    }

    static List<MessageParam> toSdkMessages(List<Message> messages) {
        var result = new ArrayList<MessageParam>();
        for (var message : messages) {
            switch (message) {
                case UserMessage user -> result.add(
                        MessageParam.builder()
                                .role(MessageParam.Role.USER)
                                .content(user.content())
                                .build()
                );
                case AssistantMessage assistant -> {
                    var blockParams = new ArrayList<ContentBlockParam>();
                    for (var block : assistant.blocks()) {
                        switch (block) {
                            case com.jlaude.domain.model.TextBlock text -> blockParams.add(
                                    ContentBlockParam.ofText(TextBlockParam.builder()
                                            .text(text.text())
                                            .build())
                            );
                            case com.jlaude.domain.model.ToolUseBlock toolUse -> {
                                var inputBuilder = ToolUseBlockParam.Input.builder();
                                var parsedInput = parseJsonMap(toolUse.input());
                                for (var entry : parsedInput.entrySet()) {
                                    inputBuilder.putAdditionalProperty(
                                            entry.getKey(), JsonValue.from(entry.getValue()));
                                }
                                blockParams.add(
                                    ContentBlockParam.ofToolUse(ToolUseBlockParam.builder()
                                            .id(toolUse.toolId())
                                            .name(toolUse.toolName())
                                            .input(inputBuilder.build())
                                            .build())
                                );
                            }
                            case ThinkingBlock _ -> {
                                // Thinking blocks are not sent back to the API
                            }
                            case com.jlaude.domain.model.ToolResultBlock _ -> {
                                // ToolResultBlock does not appear in AssistantMessage blocks
                            }
                        }
                    }
                    result.add(MessageParam.builder()
                            .role(MessageParam.Role.ASSISTANT)
                                           .contentOfBlockParams(blockParams)
                                           .build()
                    );
                }
                case ToolResultMessage toolResultMsg -> {
                    var blockParams = new ArrayList<ContentBlockParam>();
                    for (var tr : toolResultMsg.toolResults()) {
                        blockParams.add(
                                ContentBlockParam.ofToolResult(ToolResultBlockParam.builder()
                                                                                   .toolUseId(tr.toolUseId())
                                                                                   .content(tr.content())
                                                                                   .isError(tr.isError())
                                                                                   .build())
                        );
                    }
                    result.add(MessageParam.builder()
                                           .role(MessageParam.Role.USER)
                            .contentOfBlockParams(blockParams)
                            .build()
                    );
                }
                case SystemMessage _ -> {
                    // System messages are handled via the system parameter, not message list
                }
            }
        }
        return result;
    }

    private static Map<String, Object> parseJsonMap(String json) {
        try {
            return MAPPER.readValue(json, new TypeReference<>() {
            });
        } catch (Exception _) {
            return Map.of();
        }
    }
}
