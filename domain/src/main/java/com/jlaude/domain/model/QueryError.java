package com.jlaude.domain.model;

public record QueryError(String error) implements StreamEvent {}
