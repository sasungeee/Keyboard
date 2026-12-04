# Repository Guidelines

## Project Structure & Module Organization

The Keyboard workspace has no established source, test, or asset directories yet. When introducing the first module, document where its source, tests, and any runtime assets live. Follow that layout for related work and keep generated output separate from hand-edited files.

## Build, Test, and Development Commands

Document the exact setup, local run, build, and test commands when the project gains an entry point. List prerequisites and specify the working directory for commands that run outside the repository root. Verify the commands from a clean checkout before adding them to the guide.

## Coding Style & Naming Conventions

Follow the conventions of the surrounding code. When introducing a language, document its indentation and naming conventions alongside any formatter or linter configuration. Use names that describe each module's responsibility, and keep unrelated formatting changes out of feature and fix diffs.

## Testing Guidelines

When adding a test framework, document how to run the full suite and a single test, along with the project's test naming convention. Cover behavior changes and reproduce bugs in regression tests where practical. Record any coverage target once the project adopts one.

## Commit & Pull Request Guidelines

Use short, imperative commit subjects, such as “Document local setup.” In a pull request, explain the change and how you verified it, link any relevant issue, and include screenshots for visible interface changes.
