use serde::Deserialize;
use std::path::{Component, Path, PathBuf};

uniffi::setup_scaffolding!();

#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum EngineError {
    #[error("Invalid path: {reason}")]
    InvalidPath { reason: String },
    #[error("Parse error: {reason}")]
    ParseError { reason: String },
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct SseDelta {
    pub done: bool,
    pub content: String,
    pub reasoning: String,
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct ToolCall {
    pub name: String,
    pub args_json: String,
}

#[derive(Deserialize)]
struct OpenAiChunk {
    choices: Option<Vec<OpenAiChoice>>,
}

#[derive(Deserialize)]
struct OpenAiChoice {
    delta: Option<OpenAiDelta>,
}

#[derive(Deserialize)]
struct OpenAiDelta {
    content: Option<String>,
    reasoning_content: Option<String>,
    thinking: Option<String>,
}

#[derive(Deserialize)]
struct RawToolCall {
    name: String,
    #[serde(default)]
    args: serde_json::Value,
    #[serde(default)]
    arguments: Option<serde_json::Value>,
}

#[uniffi::export]
pub fn engine_version() -> String {
    env!("CARGO_PKG_VERSION").to_string()
}

/// Initializes Android logcat output once. Safe to call repeatedly.
#[uniffi::export]
pub fn init_logging() {
    #[cfg(target_os = "android")]
    {
        android_logger::init_once(
            android_logger::Config::default()
                .with_max_level(log::LevelFilter::Info)
                .with_tag("GalleryRust"),
        );
    }
}

/// Parses one Server-Sent Events line from llama-server (/v1/chat/completions).
#[uniffi::export]
pub fn parse_sse_line(raw_line: String) -> SseDelta {
    let trimmed = raw_line.trim();
    let payload = match trimmed.strip_prefix("data:") {
        Some(p) => p.trim(),
        None => {
            return SseDelta {
                done: false,
                content: String::new(),
                reasoning: String::new(),
            }
        }
    };

    if payload == "[DONE]" {
        return SseDelta {
            done: true,
            content: String::new(),
            reasoning: String::new(),
        };
    }

    let parsed: OpenAiChunk = match serde_json::from_str(payload) {
        Ok(v) => v,
        Err(_) => {
            return SseDelta {
                done: false,
                content: String::new(),
                reasoning: String::new(),
            }
        }
    };

    let delta = parsed
        .choices
        .and_then(|mut c| if c.is_empty() { None } else { Some(c.remove(0)) })
        .and_then(|c| c.delta);

    match delta {
        Some(d) => SseDelta {
            done: false,
            content: d.content.unwrap_or_default(),
            reasoning: d.reasoning_content.or(d.thinking).unwrap_or_default(),
        },
        None => SseDelta {
            done: false,
            content: String::new(),
            reasoning: String::new(),
        },
    }
}

/// Extracts the first `<tool>{...}</tool>` invocation from model output.
#[uniffi::export]
pub fn parse_tool_call(text: String) -> Option<ToolCall> {
    let start_tag = "<tool>";
    let end_tag = "</tool>";
    let start = text.find(start_tag)? + start_tag.len();
    let rest = &text[start..];
    let end = rest.find(end_tag)?;
    let json_slice = rest[..end].trim();

    let raw: RawToolCall = serde_json::from_str(json_slice).ok()?;
    let args_value = raw.arguments.unwrap_or(raw.args);
    let args_json = serde_json::to_string(&args_value).unwrap_or_else(|_| "{}".to_string());
    Some(ToolCall {
        name: raw.name,
        args_json,
    })
}

/// Returns the UTF-16 code-unit index up to which streamed assistant text is safe
/// for Kotlin `String.substring(0, idx)` without flashing partial `<tool>` or `<think>` tags.
#[uniffi::export]
pub fn safe_visible_end(text: String) -> u32 {
    let markers = ["<tool>", "<think>", "<tool", "<think"];
    let mut byte_limit = text.len();
    for m in markers {
        if let Some(idx) = text.find(m) {
            if idx < byte_limit {
                byte_limit = idx;
            }
        }
    }
    text[..byte_limit].encode_utf16().count() as u32
}

/// Fast routing gate matching Gallery's v1 behavior: plain greetings go straight
/// to streaming chat without the coding agent system prompt overhead.
#[uniffi::export]
pub fn is_coding_task_prompt(prompt: String) -> bool {
    let lower = prompt.trim().to_lowercase();
    if lower.is_empty() || lower.len() < 4 {
        return false;
    }
    let keywords = [
        "create ", "write ", "edit ", "run ", "execute ", "build ", "compile ",
        "fix ", "debug ", "refactor ", "install ", "script", "file ",
        ".py", ".js", ".ts", ".rs", ".kt", ".java", ".cpp", ".php", ".sh",
        "terminal", "shell", "command", "uploads/",
    ];
    keywords.iter().any(|kw| lower.contains(kw))
}

/// Validates a relative path against a sandbox root, preventing `..` traversal.
#[uniffi::export]
pub fn validate_workspace_path(root: String, relative: String) -> Result<String, EngineError> {
    let rel_path = Path::new(relative.trim());
    if rel_path.is_absolute() {
        return Err(EngineError::InvalidPath {
            reason: "Absolute paths are not allowed".to_string(),
        });
    }
    let mut clean = PathBuf::from(root.trim());
    for comp in rel_path.components() {
        match comp {
            Component::Normal(seg) => clean.push(seg),
            Component::CurDir => {}
            Component::ParentDir | Component::RootDir | Component::Prefix(_) => {
                return Err(EngineError::InvalidPath {
                    reason: "Path escapes workspace root".to_string(),
                });
            }
        }
    }
    Ok(clean.to_string_lossy().to_string())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn parses_sse_content_and_done() {
        let d = parse_sse_line(r#"data: {"choices":[{"delta":{"content":"hi"}}]}"#.to_string());
        assert!(!d.done);
        assert_eq!(d.content, "hi");
        assert!(parse_sse_line("data: [DONE]".to_string()).done);
    }

    #[test]
    fn parses_tool_call_json() {
        let text = "Working...\n<tool>{\"name\":\"write_file\",\"args\":{\"path\":\"hello.py\"}}</tool>";
        let tc = parse_tool_call(text.to_string()).expect("tool call");
        assert_eq!(tc.name, "write_file");
        assert!(tc.args_json.contains("hello.py"));
    }

    #[test]
    fn routes_plain_chat_fast() {
        assert!(!is_coding_task_prompt("hi".to_string()));
        assert!(!is_coding_task_prompt("hello how are you".to_string()));
        assert!(is_coding_task_prompt("create hello.py and run it".to_string()));
    }

    #[test]
    fn blocks_path_traversal() {
        assert!(validate_workspace_path("/data/ws".to_string(), "../etc/passwd".to_string()).is_err());
        assert_eq!(
            validate_workspace_path("/data/ws".to_string(), "uploads/hello.py".to_string()).unwrap(),
            "/data/ws/uploads/hello.py"
        );
    }

    #[test]
    fn safe_visible_end_handles_utf16_emoji() {
        // "Hi 🚀 " = 3 + 2 (UTF-16 surrogate pair) + 1 = 6 UTF-16 code units
        let s = "Hi 🚀 <tool>{\"name\":\"run\"}</tool>".to_string();
        assert_eq!(safe_visible_end(s), 6);
    }
}
