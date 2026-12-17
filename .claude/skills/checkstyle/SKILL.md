---
name: checkstyle
description: Run the Java style check for this repo and fix the violations. Use after changing Java files, before opening a pull request, or when the style check fails on a pull request.
allowed-tools: Bash(make checkstyle)
---

# Checkstyle

Run every command from the repo root.

1. Run `make checkstyle`. It checks every module, including tests.
2. If it reports violations, fix each one in the Java file. Each `[ERROR]` line gives the file, line number, message and check name. Maven stops at the first module that fails, so more can appear after a fix.
3. Run it again, and repeat until it passes.

The conventions are described in `.claude/rules/java/style.md`. Checkstyle doesn't catch everything in there.

## Report

Say whether the check passed, which files changed and what was fixed. If it fails for another reason, such as a Maven error, report that instead of changing code.

## Rules

- Only fix what the check reports. Don't reformat or refactor the surrounding code.
- Keep behavior the same. If a fix would change what the code does, such as replacing `==` with `equals` or adding a `break` to a `switch` case, point it out in the report.
- Don't edit `checkstyle.xml`, and don't suppress a check to make it pass. If a violation can't reasonably be fixed, explain why and ask.
- Don't commit the changes.
