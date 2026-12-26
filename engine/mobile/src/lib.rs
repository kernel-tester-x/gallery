use serde::Deserialize;
use std::path::{Component, Path, PathBuf};

uniffi::setup_scaffolding!();

const HIDDEN_TAGS: [&str; 2] = ["<tool>", "<think>"];

const CODING_KEYWORDS: [&str; 33] = [
    "create ",
    "write file",
    "edit ",
    "modify ",
    "delete file",
    "list files",
    "read file",
    "run ",
    "execute ",
    "terminal",
    "shell",
    "command",
    "python",
    "node ",
    "npm ",
    "php ",
    "gcc",
    "clang",
    "script",
    ".py",
    ".js",
    ".ts",
    ".rs",
    ".kt",
    ".java",
    ".c",
    ".cpp",
    ".php",
    ".html",
    ".json",
    ".zip",
    ".sh",
    "uploads/",
];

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

    if payload.is_empty() {
        return SseDelta {
            done: false,
            content: String::new(),
            reasoning: String::new(),
        };
    }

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
        .and_then(|c| c.into_iter().next())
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
/// for Kotlin `String.substring(0, idx)` without flashing `<tool>`, `<think>`, or any
/// trailing partial prefix (e.g. `<`, `<t`, `<to`, `<th`) of those tags.
#[uniffi::export]
pub fn safe_visible_end(text: String) -> u32 {
    let mut byte_limit = text.len();
    for tag in HIDDEN_TAGS {
        if let Some(idx) = text.find(tag) {
            if idx < byte_limit {
                byte_limit = idx;
            }
        }
    }

    let visible = &text[..byte_limit];
    for tag in HIDDEN_TAGS {
        let max_k = (tag.len() - 1).min(visible.len());
        for k in (1..=max_k).rev() {
            if visible.ends_with(&tag[..k]) {
                let candidate = visible.len() - k;
                if candidate < byte_limit {
                    byte_limit = candidate;
                }
                break;
            }
        }
    }

    let prefix = &text[..byte_limit];
    if prefix.is_ascii() {
        prefix.len() as u32
    } else {
        prefix.encode_utf16().count() as u32
    }
}

/// Fast routing gate matching Gallery's v1 behavior: plain greetings go straight
/// to streaming chat without the coding agent system prompt overhead.
#[uniffi::export]
pub fn is_coding_task_prompt(prompt: String) -> bool {
    let trimmed = prompt.trim();
    if trimmed.len() < 4 {
        return false;
    }
    let lower = trimmed.to_lowercase();
    CODING_KEYWORDS.iter().any(|kw| lower.contains(kw))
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
    fn parses_sse_content_reasoning_and_done() {
        let d = parse_sse_line(r#"data: {"choices":[{"delta":{"content":"hi"}}]}"#.to_string());
        assert!(!d.done);
        assert_eq!(d.content, "hi");
        assert!(d.reasoning.is_empty());

        let r = parse_sse_line(
            r#"data: {"choices":[{"delta":{"reasoning_content":"step 1"}}]}"#.to_string(),
        );
        assert!(!r.done);
        assert_eq!(r.reasoning, "step 1");

        assert!(parse_sse_line("data: [DONE]".to_string()).done);
        assert!(!parse_sse_line("data:   ".to_string()).done);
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
        assert!(!is_coding_task_prompt("write a short poem about rain".to_string()));
        assert!(is_coding_task_prompt("create hello.py and run it".to_string()));
        assert!(is_coding_task_prompt("write file notes.txt".to_string()));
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
    fn safe_visible_end_handles_utf16_and_partial_tags() {
        // "Hi 🚀 " = 3 + 2 (UTF-16 surrogate pair) + 1 = 6 UTF-16 code units
        let s = "Hi 🚀 <tool>{\"name\":\"run\"}</tool>".to_string();
        assert_eq!(safe_visible_end(s), 6);

        // Partial trailing prefixes of <tool> and <think>
        assert_eq!(safe_visible_end("Hello <".to_string()), 6);
        assert_eq!(safe_visible_end("Hello <to".to_string()), 6);
        assert_eq!(safe_visible_end("Hello <thi".to_string()), 6);
        assert_eq!(safe_visible_end("Hi 🚀 <th".to_string()), 6);

        // Non-matching prose with `<tool` should not be truncated mid-sentence
        let prose = "Use a <toolkit> for builds".to_string();
        assert_eq!(safe_visible_end(prose.clone()), prose.len() as u32);
    }
}
