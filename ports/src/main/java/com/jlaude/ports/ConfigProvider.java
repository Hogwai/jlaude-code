package com.jlaude.ports;

public interface ConfigProvider {
    JlaudeConfig load();
    void save(JlaudeConfig config);
}
