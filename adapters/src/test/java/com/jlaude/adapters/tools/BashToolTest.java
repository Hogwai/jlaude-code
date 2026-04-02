package com.jlaude.adapters.tools;

import com.jlaude.domain.model.ToolError;
import com.jlaude.domain.model.ToolSuccess;
import com.jlaude.ports.ToolContext;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class BashToolTest {
    @Test void executesSimpleCommand() {
        var result = new BashTool().execute("{\"command\":\"echo hello\"}", null);
        assertThat(result).isInstanceOf(ToolSuccess.class);
        assertThat(((ToolSuccess) result).output()).isEqualTo("hello");
    }

    @Test void capturesStdErr() {
        var result = new BashTool().execute("{\"command\":\"echo err >&2\"}", null);
        assertThat(result).isInstanceOf(ToolSuccess.class);
        assertThat(((ToolSuccess) result).output()).contains("err");
    }

    @Test void returnsErrorForNonZeroExitCode() {
        var result = new BashTool().execute("{\"command\":\"exit 1\"}", null);
        assertThat(result).isInstanceOf(ToolError.class);
        assertThat(((ToolError) result).error()).contains("exit code 1");
    }

    @Test void respectsTimeout() {
        var result = new BashTool().execute("{\"command\":\"sleep 300\",\"timeout\":500}", null);
        assertThat(result).isInstanceOf(ToolError.class);
        assertThat(((ToolError) result).error()).containsIgnoringCase("timeout");
    }

    @Test
    void largeOutputDoesNotDeadlock() {
        var tool = new BashTool();
        var result = tool.execute("{\"command\":\"yes | head -100000\"}", ctx());
        assertThat(result).isInstanceOf(ToolSuccess.class);
        var output = ((ToolSuccess) result).output();
        assertThat(output.lines()
                         .count()).isEqualTo(100000);
    }

    private ToolContext ctx() {
        return new ToolContext(Path.of(System.getProperty("user.dir")), null, null);
    }
}
