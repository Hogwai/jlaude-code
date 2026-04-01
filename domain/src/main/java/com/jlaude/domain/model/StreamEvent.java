package com.jlaude.domain.model;

public sealed interface StreamEvent permits
        TextDelta, ToolUseStart, ToolUseEnd,
        ToolResultEvent, CostUpdate, QueryComplete, QueryError, PermissionDenied {}
