# Jlaude Code

![Java](https://img.shields.io/badge/Java-25-blue?logo=openjdk)
![Gradle](https://img.shields.io/badge/Gradle-9.4.1-02303a?logo=gradle)
![License](https://img.shields.io/badge/license-MIT-green)

A Java-based command-line AI assistant for software engineering tasks, powered by [Anthropic's Claude](https://www.anthropic.com/claude). Jlaude Code brings an interactive, agentic coding experience to the JVM: read files, write files, run bash commands, search codebases, and hold multi-turn conversations with Claude, all from your terminal.

> **Experimental project.** This is a personal learning project and is not intended for production use. APIs, configuration, and behaviour may change at any time without notice.

---

## Quick Start

```bash
sdk install java 25.0.2-graalce          # install GraalVM CE 25 via SDKMAN
git clone <repo-url> && cd jlaude-code
export ANTHROPIC_API_KEY="sk-ant-..."
./jlaude.sh :app:run
```

---

## Download

Pre-built native binaries are available on the [Releases](https://github.com/Hogwai/jlaude-code/releases) page. No JVM required.

| Platform | Binary |
|----------|--------|
| Linux (x86_64) | `jlaude-linux-amd64` |
| macOS (Apple Silicon) | `jlaude-macos-arm64` |
| Windows (x86_64) | `jlaude-windows-amd64.exe` |

```bash
# Example: Linux
curl -L -o jlaude https://github.com/Hogwai/jlaude-code/releases/latest/download/jlaude-linux-amd64
chmod +x jlaude
./jlaude
```

> **Alternative:** Clone and build from source with Java 25. See [Installation](#installation).

---

## Table of Contents

- [Download](#download)
- [Features](#features)
- [Requirements](#requirements)
- [Installation](#installation)
- [Authentication](#authentication)
- [Usage](#usage)
- [Available Tools](#available-tools)
- [Configuration](#configuration)
- [Architecture](#architecture)
- [Development](#development)
- [Testing](#testing)
- [Project Structure](#project-structure)
- [Roadmap](#roadmap)
- [Troubleshooting](#troubleshooting)

---

## Features

- **Interactive REPL** with streaming, multi-turn conversations
- **Agentic tool loop** where Claude autonomously invokes tools, inspects results, and continues reasoning until the task is done
- **Full file system access** to read, write, and edit files directly from the conversation
- **Shell execution** to run any bash command and feed output back to Claude
- **Code search** via glob file patterns and regex content matching
- **Permission system** with configurable per-tool permission levels; dangerous operations require explicit approval
- **Dual auth modes**: raw Anthropic API key or OAuth via your existing Claude Code session
- **Streaming output** with live cost tracking
- **Markdown rendering** with ANSI styling in the terminal
- **Native binary** via GraalVM for instant startup and zero JVM dependency
- **Java 25** with sealed interfaces, records, structured concurrency, and virtual threads

---

## Requirements

| Requirement | Version |
|-------------|---------|
| Java | 25 (via [SDKMAN](https://sdkman.io/) recommended) |
| Gradle | 9.4.1 (included via Gradle wrapper) |
| Claude CLI | Required only for OAuth auth mode |

> **Java 25 via SDKMAN:**
> ```bash
> sdk install java 25.0.2-graalce
> ```

---

## Installation

### JVM (development)

```bash
git clone <repo-url>
cd jlaude-code
./jlaude.sh :app:run
```

### Native binary (from source)

**Linux / macOS:**
```bash
sdk install java 25.0.2-graalce     # install GraalVM CE 25
./jlaude-native.sh build            # compile native binary
./jlaude-native.sh                   # run it
```

**Windows:**
```bat
winget install Oracle.GraalVM.JDK.25
set JAVA_HOME=C:\path\to\graalvm-jdk-25
jlaude-native.bat build
jlaude-native.bat
```

### Launcher scripts

| Script | Purpose |
|--------|---------|
| `jlaude.sh` | Development launcher. Sets `JAVA_HOME` to SDKMAN Java 25 and runs via Gradle. |
| `jlaude-native.sh` | Native binary launcher (Linux/macOS). Builds via GraalVM if needed, then runs the binary. |
| `jlaude-native.bat` | Native binary launcher (Windows). Uses `GRAALVM_HOME` or `JAVA_HOME`; builds via `gradlew.bat nativeCompile` then runs `jlaude.exe`. |

---

## Authentication

Jlaude Code supports two authentication modes.

### Option 1: Anthropic API Key (recommended for most users)

Set your API key as an environment variable:

```bash
export ANTHROPIC_API_KEY="sk-ant-..."
```

Or add it to the config file (see [Configuration](#configuration)).

### Option 2: OAuth via Claude Code CLI

If you have a **Claude Pro or Max subscription** and [Claude Code](https://claude.ai/claude-code) installed, Jlaude can reuse your existing session without an API key:

```bash
jlaude login
```

This checks `~/.claude/.credentials.json` for valid OAuth tokens written by `claude login`. If no tokens are found and the `claude` binary is on your PATH, it launches `claude login` automatically.

On subsequent launches, the saved `authMode` in `~/.jlaude/config.json` is used without prompting.

> **Token refresh:** Jlaude proactively refreshes OAuth tokens 5 minutes before expiry and retries once on a `401` during streaming.

---

## Usage

### Interactive REPL

```bash
jlaude
```

Start an interactive session. Type your prompt and press Enter.

| Key | Action |
|-----|--------|
| `Enter` | Submit prompt |
| `Shift+Enter` | Insert newline (multi-line input) |
| `Ctrl+C` | Interrupt current generation (stay in REPL) |
| `Ctrl+D` | Exit |

### One-shot prompt

```bash
jlaude "Explain what this project does"
jlaude -p "Refactor Main.java to use records"
```

Claude responds and exits.

### Other commands

```bash
jlaude login       # Configure authentication
jlaude --help      # Show usage information
jlaude --version   # Show version
```

### Example session

```
> What files are in the src directory?

  Using Glob tool to list files...
  Found 12 files matching src/**/*.java

  The src directory contains the following Java source files...

> Now read Main.java and suggest improvements

  Using Read tool...
  [streams response in real time]

  Here are a few improvements I'd suggest...

> Apply the first suggestion

  Using Edit tool...
  Edit applied to src/main/java/com/example/Main.java
```

---

## Available Tools

Claude can use the following tools autonomously during a session. Each tool has a configurable permission level (see [Configuration](#configuration)).

| Tool | Description | Default Permission |
|------|-------------|-------------------|
| **Bash** | Execute shell commands (120s timeout) | `ASK_USER` |
| **Read** | Read files with optional line offset/limit | `ALWAYS_ALLOW` |
| **Write** | Create or overwrite files (creates parent dirs) | `ASK_USER` |
| **Edit** | Targeted string replacement within a file | `ASK_USER` |
| **Glob** | Find files by glob pattern | `ALWAYS_ALLOW` |
| **Grep** | Search file contents by regex with glob filtering | `ALWAYS_ALLOW` |

### Permission levels

| Level | Behaviour |
|-------|-----------|
| `ALWAYS_ALLOW` | Tool runs without prompting |
| `ASK_USER` | Terminal prompt shown before each invocation |
| `DENY` | Tool is blocked; Claude is told it's unavailable |

---

## Configuration

Configuration is stored at `~/.jlaude/config.json` and is created automatically on first run.

```json
{
  "apiKey": "sk-ant-...",
  "model": "claude-sonnet-4-6",
  "authMode": "api_key",
  "permissionMode": "default",
  "systemPrompt": "You are a helpful coding assistant.",
  "toolPermissions": {
    "Bash": "ASK_USER",
    "Read": "ALWAYS_ALLOW",
    "Write": "ASK_USER",
    "Edit": "ASK_USER",
    "Glob": "ALWAYS_ALLOW",
    "Grep": "ALWAYS_ALLOW"
  }
}
```

### Configuration reference

| Key | Values | Description |
|-----|--------|-------------|
| `apiKey` | `sk-ant-...` | Anthropic API key (overridden by `ANTHROPIC_API_KEY` env var) |
| `model` | `claude-sonnet-4-6`, etc. | Claude model to use |
| `authMode` | `api_key` \| `oauth` | Authentication method |
| `permissionMode` | `default` \| `acceptEdits` \| `bypassPermissions` | Global permission preset |
| `systemPrompt` | Any string | Custom system prompt prepended to every conversation |
| `toolPermissions` | Map of tool to level | Per-tool permission overrides |

### Permission mode presets

| Mode | Behaviour |
|------|-----------|
| `default` | Use per-tool permission levels from `toolPermissions` |
| `acceptEdits` | Auto-approve all file edits; still ask for Bash |
| `bypassPermissions` | Skip all permission checks. **Use only in sandboxed/CI environments.** |

> **Warning:** `bypassPermissions` lets Claude execute any bash command and modify any file without prompting. Only use this in fully isolated environments (containers, CI) where there is no risk of unintended system changes.

### Environment variables

| Variable | Description |
|----------|-------------|
| `ANTHROPIC_API_KEY` | API key (takes precedence over config file value) |
| `JAVA_HOME` | Set automatically by `jlaude.sh` to the Java 25 SDKMAN candidate |

---

## Architecture

Jlaude Code follows **Hexagonal Architecture** (Ports & Adapters), keeping the domain pure and external dependencies at the edges.

```
+-----------------------------------------------------------+
|                         app                               |
|            REPL . Bootstrap . CLI arg parsing             |
+---------------+-------------------------------------------+
|   adapters    |  anthropic . cli . auth . config .        |
|               |  terminal . tools . registry              |
+---------------+-------------------------------------------+
|                        ports                              |
|   LlmClient . Tool . ToolRegistry . TerminalInput        |
|   TerminalOutput . AuthProvider . ConfigProvider          |
|                    PermissionHandler                      |
+-----------------------------------------------------------+
|                       domain                              |
|   Messages . ContentBlocks . StreamEvents . Tools         |
|           (zero external dependencies)                    |
+-----------------------------------------------------------+
```

### Key design decisions

**Sealed interfaces for exhaustive modelling**
`Message`, `ContentBlock`, and `StreamEvent` are sealed. All variants must be handled at compile time; new event types cannot be silently ignored.

**Dual LLM client**
- `AnthropicLlmClient` calls the Anthropic REST API directly via the official Java SDK, using either an API key or an OAuth bearer token
- `ClaudeCliLlmClient` forks the `claude` CLI subprocess and parses its streaming JSON output, enabling reuse of existing OAuth credentials without additional configuration

**Auth provider abstraction**
`AuthProvider` (`API_KEY` or `OAUTH`) is resolved at bootstrap and injected into `AnthropicLlmClient`. The client calls `isValid()` before every request and `refresh()` when the token is near expiry, with a single retry on `401`.

**Streaming via consumer callbacks**
`LlmClient.stream(params, consumer)` delivers `StreamEvent` instances as they arrive. The terminal adapter renders text deltas, tool use blocks, and cost updates in real time with no buffering.

**Agentic loop**
The REPL re-enters the LLM call after each tool result, continuing until the model returns a response with no pending tool calls. This enables multi-step tasks without user intervention.

**Virtual threads and structured concurrency (Java 25)**
The terminal spinner and tool executions run on virtual threads. `StructuredTaskScope` ensures clean cancellation on `Ctrl+C`.

**GraalVM native image**
The app compiles to a standalone binary via GraalVM native-image. JLine uses the FFM (Foreign Function & Memory) terminal provider for native compatibility. The metadata repository handles reflection configs for Jackson and OkHttp automatically.

---

## Development

```bash
# Build all modules
./gradlew build

# Run the REPL (sets JAVA_HOME automatically)
./jlaude.sh :app:run

# Build native binary (requires GraalVM CE 25)
./jlaude-native.sh build

# Clean all build outputs
./gradlew clean
```

### Adding a new tool

1. Create `adapters/src/main/java/com/jlaude/adapters/tools/MyTool.java` implementing `Tool`
2. Register it in `Bootstrap.java` via `toolRegistry.register(new MyTool())`
3. The tool is automatically included in `LlmClient` calls via `toolRegistry.allDefinitions()`

### Dependencies

Managed via the Gradle version catalog at `gradle/libs.versions.toml`:

| Library | Version | Purpose |
|---------|---------|---------|
| `anthropic-java` | 2.18.0 | Official Anthropic Java SDK |
| `jline` | 3.28.0 | Terminal line editing and history |
| `lanterna` | 3.1.2 | Terminal UI primitives |
| `jackson-databind` | 2.18.3 | JSON serialisation for config |
| `junit-jupiter` | 5.11.4 | Unit testing |
| `assertj-core` | 3.27.3 | Fluent test assertions |

---

## Testing

```bash
# Run all tests
./gradlew test

# Run tests for a specific module
./gradlew :adapters:test
./gradlew :domain:test
./gradlew :app:test
```

Tests use JUnit 5 and AssertJ. The REPL integration tests use a fake `LlmClient` implementation, keeping tests fast and deterministic without hitting the Anthropic API.

Notable test areas:
- **Domain model tests** for records and sealed interface construction
- **Tool tests** with unit tests covering happy path and error cases for each tool
- **Config provider tests** for JSON loading, env var precedence, and defaults
- **Auth provider tests** for API key and OAuth path handling
- **REPL integration tests** with full conversation loops using a stubbed LLM

---

## Project Structure

```
jlaude-code/
├── domain/                         # Pure domain models (no external deps)
│   └── src/main/java/com/jlaude/domain/
│       ├── model/                  # Message, ContentBlock, StreamEvent records
│       └── tool/                   # ToolDefinition, ToolResult
│
├── ports/                          # Interface contracts
│   └── src/main/java/com/jlaude/ports/
│       ├── LlmClient.java
│       ├── Tool.java
│       ├── ToolRegistry.java
│       ├── TerminalInput.java
│       ├── TerminalOutput.java
│       ├── AuthProvider.java
│       ├── AuthMode.java
│       ├── ConfigProvider.java
│       └── PermissionHandler.java
│
├── adapters/                       # Concrete implementations
│   └── src/main/java/com/jlaude/adapters/
│       ├── anthropic/              # Direct Anthropic API client
│       ├── cli/                    # Claude CLI subprocess client
│       ├── auth/                   # API key + OAuth providers, token refresh
│       ├── config/                 # ~/.jlaude/config.json provider
│       ├── terminal/               # JLine input, ANSI output, markdown
│       ├── tools/                  # Bash, Read, Write, Edit, Glob, Grep
│       └── registry/               # In-memory tool registry
│
├── app/                            # Application entry point
│   └── src/main/java/com/jlaude/app/
│       ├── JlaudeApp.java          # main() + CLI arg parsing
│       ├── Bootstrap.java          # Dependency wiring + first-launch auth
│       ├── Repl.java               # Conversation + agentic tool loop
│       └── TerminalPermissionHandler.java
│
├── jlaude.sh                       # Dev launcher (JVM via Gradle)
├── jlaude-native.sh                # Native binary launcher (GraalVM)
├── build.gradle.kts                # Root build config
├── settings.gradle.kts             # Module declarations
└── gradle/
    ├── libs.versions.toml          # Version catalog
    └── wrapper/                    # Gradle wrapper
```

---

## Roadmap

| Version | Feature | Description |
|---------|---------|-------------|
| V2 | Slash commands | `/help`, `/clear`, `/compact`, `/cost`, etc. |
| V2 | Conversation history | Persist and resume past sessions |
| V2 | Cost tracking | Cumulative token/cost display per session |
| V2 | Project config | `CLAUDE.md` support, per-project permissions |
| V3 | MCP client | Connect to external MCP servers |
| V3 | MCP server | Expose Jlaude as an MCP server |
| V3 | Plugin system | Dynamic tool loading via `ServiceLoader` |
| V3 | Sub-agents | Autonomous sub-conversations |
| V4 | Remote sessions | HTTP/WebSocket server mode |
| V4 | Skills | Dynamic skill loading |
| V4 | Vim mode | Vim keybindings in the REPL |
| V4 | Web UI | Browser-based interface |

---

## Troubleshooting

**`java: error: release version 25 not supported`**
You're using the wrong Java version. Ensure Java 25 is active:
```bash
sdk use java 25.0.2-graalce
java --version
```

**`ANTHROPIC_API_KEY not set` / `No authentication configured`**
On first launch with no config, Jlaude prompts you to choose an auth method. Or set the env var directly:
```bash
export ANTHROPIC_API_KEY="sk-ant-..."
```

**OAuth: `~/.claude/.credentials.json` not found**
Run `claude login` first (requires Claude Code CLI). If the `claude` binary isn't on your PATH:
```bash
npm install -g @anthropic-ai/claude-code
claude login
```

**OAuth: `Session expired`**
Your OAuth tokens have expired and the refresh failed. Re-authenticate:
```bash
claude login
```

**Gradle wrapper fails (`./gradlew: Permission denied`)**
```bash
chmod +x gradlew
```

**Build fails with `Unsupported class file major version`**
Gradle itself is running on the wrong JVM. Use `jlaude.sh` instead of `./gradlew` directly; it sets `JAVA_HOME` automatically.

---

## License

See [LICENSE](LICENSE) for details.
