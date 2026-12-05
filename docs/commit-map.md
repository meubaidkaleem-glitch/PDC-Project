# Commit map of `feature/application-gui`

On 2026-12-05 every commit of this branch after the initial commit was rewritten to add two co-author lines,
crediting the other two members of the team:

```
Co-authored-by: Asim1234554321 <291867851+Asim1234554321@users.noreply.github.com>
Co-authored-by: rizwan1611 <291834508+rizwan1611@users.noreply.github.com>
```

Nothing else changed: the files, the author, the existing `Co-Authored-By` line for Claude, and the dates are the same
(except the pinned submodule commits, which now point to the rewritten Core and Distributed commits). A commit's hash
covers its message, so every hash changed. The documents on this branch cite the earlier hashes, which are the commits
CI ran on and the release was built from. This table gives the current hash of each, oldest first.

The tag `v0.1.0` still points to `146a89d`, the commit the release packages were built from; its rewritten copy is
`47e6cd9`, with the same files.

| Current | Before 2026-12-05 | Date | Subject |
|---|---|---|---|
| `504ac87` | `5daac38` | 2026-11-23 | docs(architecture): inspect the components and record the application architecture |
| `c4c5051` | `a9b83fc` | 2026-11-23 | build(integration): pin Core and Distributed as submodules and build them in one reactor |
| `8610422` | `464714c` | 2026-11-24 | build(integration): pin Distributed fc5f20e with result delivery and worker administration |
| `8e09d4c` | `16edd57` | 2026-11-24 | feat(api): add the backend: schema, experiments, Core and Distributed integration, advisor, events and workers |
| `22f29d2` | `28a8ca8` | 2026-11-24 | fix(api): open SSE streams at once, keep Core's violation paths, answer 401/403 as problems |
| `7d70722` | `b61b066` | 2026-11-24 | feat(gui): add the React interface for tasks, experiments, live monitoring and workers |
| `de66606` | `89d317b` | 2026-11-24 | ci(gui): build and test the frontend in CI and ship it in the backend jar; document testing |
| `d6e8123` | `e05188c` | 2026-11-24 | feat(analysis): compare experiments with speedup, efficiency and compatibility checks |
| `329652b` | `79ba5f6` | 2026-11-24 | feat(reports): experiment and comparison reports in PDF, CSV and JSON; history export |
| `e9a16a4` | `985e2eb` | 2026-11-24 | feat(faultlab): run fault scenarios on an isolated coordinator and show detection and recovery |
| `b3daea3` | `2c5f303` | 2026-11-24 | feat(batches): templates and batches that run their experiments one after another |
| `a354ebe` | `eb3b542` | 2026-11-24 | feat(settings): settings page with the default scheduling policy, limits, password and users |
| `d4d1800` | `346e993` | 2026-11-24 | test(e2e): Playwright journey against the packaged jar, MySQL and worker processes |
| `9126c84` | `a1dda6a` | 2026-11-24 | fix(execution): serialise the state changes of an experiment; retry deadlocked transactions |
| `2e49be5` | `94a562a` | 2026-11-24 | fix(security): apply the session timeout; throttle repeated failed sign-ins |
| `f5179ce` | `c538afa` | 2026-11-24 | refactor(execution): rebuild stored tasks in one place; make the restart test robust |
| `7d37faa` | `fff0348` | 2026-11-24 | build(deploy): Docker images, Docker Compose with MySQL and scalable workers, smoke test |
| `4f4d67e` | `2c5ae67` | 2026-11-24 | docs: user guide, deployment, configuration, security, workers, fault tolerance, report |
| `cda96fa` | `2c083f7` | 2026-11-24 | docs(report): record the CI run of the final code commit |
| `e5f0801` | `38352ac` | 2026-11-25 | Add a standalone mode for single-computer installations |
| `a858c46` | `7809b50` | 2026-11-25 | Fix a flaky fault lab scenario and errors logged at shutdown |
| `e159f1d` | `3000f80` | 2026-11-25 | Package DistriCompute for Windows and Linux with a bundled Java runtime |
| `559ae29` | `5ef5f3c` | 2026-11-25 | Document the standalone packages; fix the package test on non-root CI |
| `18528d4` | `b8754fe` | 2026-11-25 | Count the workers correctly in the Windows package test |
| `9371745` | `f876a4e` | 2026-11-25 | Let the launchers skip the browser; bound the second-start wait |
| `17c451e` | `232150a` | 2026-11-25 | docs(report): record the Windows package test run |
| `43391ca` | `5446b2e` | 2026-11-25 | Wait for the live stream in the experiment page test |
| `47e6cd9` | `146a89d` | 2026-11-25 | Publish releases from the workflow by hand, under stable file names |
| `3d4b65d` | `5850e42` | 2026-11-25 | docs: record the v0.1.0 release and its verification |
