# RommSaveSyncer

## Project context

Read the working copy of docs/PLAN.md for status, scope and the relevant milestone before project work. Consult GLOSSARY.md for domain terms, docs/adr/ for decisions and docs/spikes/ for experiment results. Check the plan for superseded guidance before relying on older docs or agent memory.

The current direction is AYN Thor Android save exchange with CabinetOS through RomM. Respect the plan's approval status. Distinguish proposed milestones from implemented behavior by checking source, Gradle configuration and tests. Preserve unrelated worktree changes.

## Automatic delegation

The lead should spawn the following subagents automatically whenever their conditions apply, unless the user directs otherwise. Handle simple lookups and trivial edits directly.

- **research** for uncertain APIs, version compatibility, emulator behavior, conflicting evidence or design tradeoffs. Resolve blocking questions before coding.
- **coding** for scoped feature implementation, bug fixes or substantial refactors. Assign explicit file or module ownership and acceptance criteria.
- **qa** for independent review of behavior changes, regression investigations and verification requests. Have QA inspect the finished diff and rerun affected checks after fixes.

Only the lead delegates. Parallelize independent work, keep edits disjoint and serialize conflicting Gradle runs. If named roles are unavailable, give ordinary subagents the corresponding instructions in .codex/agents/<role>.toml. If delegation is unavailable, perform the same checks locally.

The lead integrates changes, resolves findings and reports verification results and gaps. Never treat a skipped check as a pass.
