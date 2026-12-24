#!/usr/bin/env python3
"""PreToolUse hook：在 Java／TypeScript 程式碼裡找符號時，要求改用 LSP 工具。

只攔「在程式碼中以文字搜尋類別／方法名稱」：PascalCase（至少兩段，如 PlaceOrderUsecase）或
camelCase（如 findById）。一般單字、regex、設定檔／文件／SQL 的搜尋、過濾其他指令的輸出，以及對應
language server 沒安裝時都放行。確實需要文字搜尋（統計出現次數、字串常數、註解）時，Bash 指令加上
`# lsp-bypass: <理由>`，或讓 Grep 的 glob／type 只涵蓋非程式檔。

任何解析錯誤一律放行（fail-open），不讓 hook 本身擋住工作。
"""

import json
import os
import re
import shlex
import shutil
import subprocess
import sys

LANGUAGE_SERVERS = {"java": "jdtls", "ts": "typescript-language-server"}
CODE_EXTENSIONS = {
    "java": "java",
    "ts": "ts",
    "tsx": "ts",
    "js": "ts",
    "jsx": "ts",
    "mts": "ts",
    "cts": "ts",
}
SEARCH_COMMAND = re.compile(r"(?:^|[;&|(]\s*|\bxargs\s+)(?:git\s+grep|grep|egrep|rg|ag|ack)\b")
PASCAL_CASE = re.compile(r"^[A-Z][a-z0-9]+(?:[A-Z][a-z0-9]*)+$")
CAMEL_CASE = re.compile(r"^[a-z][a-z0-9]*(?:[A-Z][a-z0-9]*)+$")
EXTENSION = re.compile(r"\.([A-Za-z0-9]+)\b")
ASSIGNMENT = re.compile(r"^[A-Za-z_]\w*=")
SEARCH_TOOLS = {"grep", "egrep", "rg", "ag", "ack"}
SHELL_PREFIXES = {"if", "then", "else", "elif", "while", "until", "do", "!", "{", "time", "command", "sudo"}
PATTERN_FLAGS = {"-e", "--regexp"}
FILTER_FLAGS = {"-g", "--glob", "-t", "--type", "--include"}
OTHER_VALUE_FLAGS = {"--file", "--exclude", "--exclude-dir", "--max-count", "--context", "--after-context", "--before-context"}


def symbol_in(text):
    """Return the identifier if text is a single code-symbol search term."""
    term = re.sub(r"^(?:\\b|\\<|\^)+|(?:\\b|\\>|\$)+$", "", text.strip())
    if PASCAL_CASE.match(term) or CAMEL_CASE.match(term):
        return term
    return None


def languages_in(texts):
    """搜尋範圍涵蓋的程式語言；沒有任何副檔名或 type 限制時回傳 None（視為全部）。"""
    found, restricted = set(), False
    for text in filter(None, texts):
        text = text.split("=", 1)[-1]
        extensions = EXTENSION.findall(text) or ([text] if re.fullmatch(r"[A-Za-z0-9]{1,10}", text) else [])
        for extension in extensions:
            restricted = True
            if extension.lower() in CODE_EXTENSIONS:
                found.add(CODE_EXTENSIONS[extension.lower()])
    return found if restricted else None


def available(languages):
    return [language for language in languages if shutil.which(LANGUAGE_SERVERS[language])]


def deny(symbol, languages):
    reason = (
        f"在 {'/'.join(sorted(languages))} 程式碼中以文字搜尋符號 `{symbol}`：請改用 LSP 工具。"
        "找定義用 goToDefinition／workspaceSymbol，找使用處用 findReferences，找實作用 goToImplementation，"
        "找呼叫者用 incomingCalls。只有需要純文字結果（統計次數、字串常數、註解、非程式檔）時才用文字搜尋："
        "Grep 請把 glob／type 限定在非程式檔；Bash 指令請加上 `# lsp-bypass: <理由>`。"
    )
    json.dump(
        {
            "hookSpecificOutput": {
                "hookEventName": "PreToolUse",
                "permissionDecision": "deny",
                "permissionDecisionReason": reason,
            }
        },
        sys.stdout,
        ensure_ascii=False,
    )
    sys.exit(0)


def path_languages(path, cwd):
    """路徑底下有哪些程式語言；無法判斷時視為全部。"""
    everything = set(LANGUAGE_SERVERS)
    extension = os.path.splitext(path)[1].lstrip(".").lower()
    by_extension = {CODE_EXTENSIONS[extension]} if extension in CODE_EXTENSIONS else set()
    target = os.path.join(cwd, os.path.expanduser(path))
    if not os.path.isdir(target):
        return by_extension if extension.isalnum() else everything
    # 不在 git repo 內（例如暫存目錄）或只有被忽略的檔案（例如 build 產物）時，LSP 也幫不上忙。
    listing = subprocess.run(
        ["git", "-C", target, "ls-files", "-co", "--exclude-standard"],
        capture_output=True,
        text=True,
        timeout=3,
    )
    extensions = {os.path.splitext(name)[1].lstrip(".").lower() for name in listing.stdout.splitlines()}
    return {CODE_EXTENSIONS[found] for found in extensions if found in CODE_EXTENSIONS}


def require_lsp(patterns, filters, paths, cwd):
    symbol = next((s for s in map(symbol_in, patterns) if s), None)
    if not symbol:
        return
    scope = languages_in([f for f in filters if f and not f.startswith("!")])
    scope = set(LANGUAGE_SERVERS) if scope is None else scope
    if scope:
        scope = scope & set().union(*(path_languages(path, cwd) for path in paths or ["."]))
    languages = available(scope)
    if languages:
        deny(symbol, languages)


def check_grep(tool_input, cwd):
    path = tool_input.get("path")
    require_lsp(
        [tool_input.get("pattern", "")],
        [tool_input.get("glob"), tool_input.get("type")],
        [path] if path else [],
        cwd,
    )


def split_commands(command):
    """把 shell 指令拆成 (words, 是否接在 pipe 後面)；重新導向的目標不算在 words 裡。"""
    lexer = shlex.shlex(re.sub(r"(?m)^\s*#.*$", "", command), posix=True, punctuation_chars=";|&()<>\n")
    lexer.whitespace = " \t\r"
    lexer.whitespace_split = True
    lexer.commenters = ""
    words, piped, skip_target = [], False, False
    for token in lexer:
        if token and set(token) <= set("<>&") and set(token) & set("<>"):
            if words and words[-1].isdigit():
                words.pop()
            skip_target = True
        elif token and set(token) <= set(";|&()\n"):
            if words:
                yield words, piped
                piped = False
            words, skip_target = [], False
            piped = token.strip("\n") in ("|", "|&") or (piped and not token.strip("\n"))
        elif skip_target:
            skip_target = False
        else:
            words.append(token)
    if words:
        yield words, piped


def parse_search(tool, arguments):
    """回傳 (patterns, filters, paths, recursive)。"""
    patterns, filters, operands, recursive = [], [], [], False
    value_flags = "ABCmefgtTjMr" if tool == "rg" else "ABCmefdD"
    pending, only_operands = None, False
    for argument in arguments:
        if pending:
            (patterns if pending in PATTERN_FLAGS else filters if pending in FILTER_FLAGS else []).append(argument)
            pending = None
        elif only_operands or argument == "-" or not argument.startswith("-"):
            if argument.startswith("#"):
                break
            operands.append(argument)
        elif argument == "--":
            only_operands = True
        elif argument.startswith("--"):
            name, has_value, value = argument.partition("=")
            recursive = recursive or name in ("--recursive", "--dereference-recursive")
            if has_value:
                (patterns if name in PATTERN_FLAGS else filters if name in FILTER_FLAGS else []).append(value)
            elif name in PATTERN_FLAGS | FILTER_FLAGS | OTHER_VALUE_FLAGS:
                pending = name
        else:
            for index, flag in enumerate(argument[1:], 1):
                if flag in value_flags:
                    value = argument[index + 1 :]
                    if value:
                        name = "-" + flag
                        (patterns if name in PATTERN_FLAGS else filters if name in FILTER_FLAGS else []).append(value)
                    else:
                        pending = "-" + flag
                    break
                recursive = recursive or flag in "rR"
    if not patterns and operands:
        patterns.append(operands.pop(0))
    return patterns, filters, operands, recursive


def check_bash(tool_input, cwd):
    command = tool_input.get("command", "")
    if "lsp-bypass:" in command or not SEARCH_COMMAND.search(command):
        return
    upstream = []
    for words, piped in split_commands(command):
        if not piped:
            upstream = []
        while words and (words[0] in SHELL_PREFIXES or ASSIGNMENT.match(words[0])):
            words = words[1:]
        if not words:
            continue
        if words[0] == "cd" and len(words) > 1:
            cwd = os.path.join(cwd, os.path.expanduser(words[1]))
            continue
        from_xargs = words[0] == "xargs"
        if from_xargs:
            start = next((i for i, word in enumerate(words) if word in SEARCH_TOOLS), None)
            words = words[start:] if start else words
        if words[:2] == ["git", "grep"]:
            words = words[1:]
            tool = "git grep"
        else:
            tool = words[0]
        if tool != "git grep" and tool not in SEARCH_TOOLS:
            upstream += [word for word in words[1:] if "*" in word]
            continue
        patterns, filters, paths, recursive = parse_search(tool, words[1:])
        if from_xargs:
            filters += upstream
        elif not paths:
            # 沒給路徑：grep 讀 stdin，rg／ag／ack 只有接在 pipe 後面時才讀 stdin。
            reads_stdin = not recursive if tool in ("grep", "egrep") else piped and tool != "git grep"
            if reads_stdin:
                continue
        require_lsp(patterns, filters, paths, cwd)


def main():
    try:
        event = json.load(sys.stdin)
        tool_input = event.get("tool_input") or {}
        cwd = event.get("cwd") or os.getcwd()
        if event.get("tool_name") == "Grep":
            check_grep(tool_input, cwd)
        elif event.get("tool_name") == "Bash":
            check_bash(tool_input, cwd)
    except SystemExit:
        raise
    except Exception:
        pass
    sys.exit(0)


if __name__ == "__main__":
    main()
