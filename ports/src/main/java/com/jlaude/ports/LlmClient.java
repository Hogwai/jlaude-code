package com.jlaude.ports;

import com.jlaude.domain.model.QueryParams;
import com.jlaude.domain.model.StreamEvent;

import java.util.function.Consumer;

public interface LlmClient {
    void stream(QueryParams params, Consumer<StreamEvent> onEvent);
}
