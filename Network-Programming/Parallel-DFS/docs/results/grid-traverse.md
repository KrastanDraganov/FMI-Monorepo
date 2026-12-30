Graph: `GRID 3000x3000 (directed=false vertices=9000000 edges=17994000)`, mode `TRAVERSE`, 3 warm-up + 10 measured runs, checksum 9000000

| Implementation | Threads | Mean [ms] | Std dev [ms] | Speedup S_p | Self speedup | Efficiency | Karp-Flatt e | Amdahl S_p |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| sequential | 1 | 59.633 | 1.609 | 1.000 | - | 1.000 | - | - |
| parallel | 1 | 60.720 | 11.632 | 0.982 | 1.000 | 0.982 | - | 1.000 |
| parallel | 2 | 52.374 | 2.296 | 1.139 | 1.159 | 0.569 | 0.757 | 1.382 |
| parallel | 4 | 36.095 | 3.113 | 1.652 | 1.682 | 0.413 | 0.474 | 1.707 |
| parallel | 8 | 26.478 | 3.646 | 2.252 | 2.293 | 0.282 | 0.365 | 1.935 |
| parallel | 14 | 27.231 | 0.627 | 2.190 | 2.230 | 0.156 | 0.415 | 2.053 |

Fitted parallel fraction α = 0.552
