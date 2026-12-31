# LLM contribution guidelines

These instructions apply to AI coding agents and contributors using them in OpenRocket. Read [CONTRIBUTING.md](CONTRIBUTING.md) 
before making changes. The person submitting a PR is responsible for understanding every change, verifying it, and 
responding to review. AI assistance does not replace that responsibility.

## Changes

- Address one concrete problem per PR. Check existing issues and PRs for duplicate work. Discuss new features and broad changes with maintainers before implementing them.
- Read the relevant code and follow existing patterns. Prefer the smallest complete fix. Leave unrelated formatting, renaming, refactoring, and cleanup out of the diff.
- Do not invent requirements or add speculative abstractions, dependencies, fallback behavior, or configuration. Explain any necessary expansion of scope.
- Consider the effect of changes across all supported operating systems (Linux, macOS, and Windows), including platform differences in UI/look-and-feel, keyboard shortcuts, file paths, and native or graphics behavior.
- Choose colors in UI elements, plots, and images so that they remain distinguishable for people with color vision deficiencies (for example, vary lightness as well as hue, and prefer a colorblind-safe palette such as Okabe-Ito). Do not rely on color alone to convey information; add labels, numbers, patterns, or shapes.
- Put only files the application loads at runtime in `core/src/main/resources` or `swing/src/main/resources`; everything there is packaged into the distribution JARs. Keep editable originals, high-resolution exports, and other branding or design assets in `artwork/` (see [artwork/README.md](artwork/README.md)).
- Review the entire diff before submitting. Remove generated clutter, redundant comments, scratch files, and changes you cannot explain. Do not submit batches of speculative fixes or generate follow-up PRs without a concrete need.

## Verification

- Run checks appropriate to the change. For bug fixes, add a regression test where practical that exercises the reported failure. Test behavior, not merely the implementation's own assumptions.
- Tag tests that need a live OpenGL context (anything rendering with the 3D view) with `@Tag("requires-live-opengl")`; GitHub Actions cannot run them on Windows and macOS. See the "Tests That Need OpenGL" section of `docs/source/dev_guide/testing_and_debugging.rst`.
- For changes to `swing` code or tests, run the Swing tests both normally (`./gradlew :swing:test`) and headless (`JAVA_TOOL_OPTIONS=-Djava.awt.headless=true ./gradlew :swing:test --rerun`; on Windows, set the environment variable separately). The Ubuntu CI runner has no display, so code that needs one can pass locally and still fail there, while tests that need a display are skipped headless. Keep `--rerun`: Gradle does not track this variable and otherwise reports the headless run as up to date without running it.
- For UI changes, exercise the affected interaction when possible. For simulation or numerical changes, validate against independent expected results and explain their basis.
- Report only checks actually run and their outcomes. State failures, skipped checks, and environment limitations plainly. Never claim a fix is verified just because the code looks plausible or an LLM says it is correct.
- If AI was used for the PR, including code, tests, or the description, include the template's AI assistance section. An agent drafting or updating the PR must fill it in, naming itself and any other models used. Give the actual underlying model names (for example, "GPT 6 astra"), not just the tool, IDE, or provider. Check your system prompt and runtime metadata for the model name (separate from the agent or tool wrapper name), and include any model name supplied by the contributor; only write "Unknown (via <tool>)" if no model name is provided anywhere in your system prompt, runtime context, or by the contributor. Briefly explain what AI helped with and how its output was verified. Do not paste prompts or chat transcripts.

## PRs and review replies

Use the [PR template](.github/pull_request_template.md). Give the PR a specific title and start its body with 
`# Description` and a short summary of what changed and why. Follow the summary with `Fixes #123` only if the PR fully 
resolves that open issue; use `Related to #123` for issues that remain open, or omit the line when there is no issue. 
Keep `# Testing` and include `# AI assistance` whenever AI was used. Aim for under 200 words for routine changes; include 
more only when needed to explain correctness, tradeoffs, or risk.

Write normal, connected prose. Let the editor wrap lines naturally: do not insert hard line breaks within paragraphs or 
put each sentence on a separate line. Avoid stacks of subheadings, nested lists, decorative separators, emojis, and 
boilerplate checklists. A short list is fine when it makes several distinct points easier to read.

Describe the final change, not the agent's work log. Do not enumerate every changed file, repeat the diff, or add 
generic sections such as "Benefits", "Key improvements", or "Summary of changes". Keep review replies direct and 
answer the actual question. Update the description when the scope changes.
