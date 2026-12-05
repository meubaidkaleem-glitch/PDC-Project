# Screenshots

Taken in Chromium (1440 × 900, light theme unless noted) from the packaged application in the standalone mode
([../standalone.md](../standalone.md)) on a 4-core Linux machine, after running through the API a benchmark batch
(512 × 512 matrix multiplication, sequential, 2 and 4 threads, distributed on the two local workers, three runs
each), three more experiments and a fault lab run. Every figure shown was measured; nothing is sample data.
Screenshots 17–23 (2026-12-05) show a scaling study of 512 × 512 matrix multiplication (sequential, 1, 2 and 4
threads), a complexity study of merge sort against insertion sort (n = 4,000 to 64,000) and a 96 × 64 picture
filtered for edges, all run in the same way on the same machine.

| Page | Screenshot |
|---|---|
| Sign-in | [01-sign-in.png](01-sign-in.png) |
| Overview: experiments, workers, health, measured performance by mode, live activity | [02-overview.png](02-overview.png) |
| New task with the execution strategy advisor | [03-new-task-and-advisor.png](03-new-task-and-advisor.png) |
| Experiment, live monitor: partitions, attempts, assignment timeline per worker slot | [04-experiment-live-monitor.png](04-experiment-live-monitor.png) |
| Experiment, results: verification, digest, stored value | [05-experiment-results.png](05-experiment-results.png) |
| Experiment, metrics per run and statistics | [06-experiment-metrics.png](06-experiment-metrics.png) |
| Performance analysis: speedup, efficiency, variation, time breakdown, findings | [07-performance-analysis.png](07-performance-analysis.png) |
| Batch run in order | [08-batch.png](08-batch.png) |
| Experiment history | [09-experiment-history.png](09-experiment-history.png) |
| Workers | [10-workers.png](10-workers.png) |
| Cluster topology | [11-cluster-topology.png](11-cluster-topology.png) |
| Fault lab: a worker disconnect detected and recovered | [12-fault-lab.png](12-fault-lab.png) |
| Reports | [13-reports.png](13-reports.png) |
| Settings | [14-settings.png](14-settings.png) |
| Dark theme | [15-dark-theme-analysis.png](15-dark-theme-analysis.png) |
| Phone width (390 px) | [16-phone-width.png](16-phone-width.png) |
| Studies: a complexity study of merge sort against insertion sort being set up, and the list of studies | [17-studies.png](17-studies.png) |
| Complexity study: findings, measured against declared growth, log-log charts of time and memory, head to head | [18-complexity-study.png](18-complexity-study.png) |
| Scaling study: findings, speedup with Amdahl's law and the ideal, time per level, Karp–Flatt metric | [19-scaling-study.png](19-scaling-study.png) |
| New task: a picture uploaded for the image filter, its size taken from the picture | [20-picture-upload.png](20-picture-upload.png) |
| Experiment, results: the filtered picture, verified and stored as PNG | [21-image-result.png](21-image-result.png) |
| Complexity study in the dark theme | [22-dark-theme-complexity.png](22-dark-theme-complexity.png) |
| Scaling study at phone width (390 px) | [23-phone-width-study.png](23-phone-width-study.png) |

![Performance analysis](07-performance-analysis.png)
