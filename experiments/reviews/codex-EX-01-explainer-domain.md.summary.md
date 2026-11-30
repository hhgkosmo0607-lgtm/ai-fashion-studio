Implemented EX-01 in the scoped [explainer source and test files](/Users/oddnoise/01vscode/ai-fashion-studio-codex/backend/src/main/java/com/aifashion/explainer/): domain rules, state transitions, API views, ports, and pure domain tests.

Java sources compiled, all five new tests passed in a local runner, and `git diff --check` passed. The requested offline Gradle run could not start because the sandbox blocked Gradle’s local socket operation; the reviewer still needs to run it.

Two specification gaps remain: the referenced sample manuscripts are absent, so their copy-and-validate check could not be completed; EXPLAINER §3 says 120 characters per slide, while EX-01 and the trial tool say 160. The implementation follows EX-01’s 160-character limit.