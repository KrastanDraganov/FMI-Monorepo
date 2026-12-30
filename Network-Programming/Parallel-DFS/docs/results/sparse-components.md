Graph: `RANDOM n=4000000 m=2000000 seed=42 directed=false (directed=false vertices=4000000 edges=2000000)`, mode `COMPONENTS`, 3 warm-up + 10 measured runs, checksum 2000003

| Implementation | Threads | Mean [ms] | Std dev [ms] | Speedup S_p | Self speedup | Efficiency | Karp-Flatt e | Amdahl S_p |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| sequential | 1 | 169.497 | 9.020 | 1.000 | - | 1.000 | - | - |
| parallel | 1 | 265.637 | 20.333 | 0.638 | 1.000 | 0.638 | - | 1.000 |
| parallel | 2 | 121.130 | 1.592 | 1.399 | 2.193 | 0.700 | 0.429 | 1.802 |
| parallel | 4 | 57.371 | 1.878 | 2.954 | 4.630 | 0.739 | 0.118 | 3.007 |
| parallel | 8 | 30.171 | 0.300 | 5.618 | 8.804 | 0.702 | 0.061 | 4.519 |
| parallel | 14 | 20.947 | 0.827 | 8.092 | 12.681 | 0.578 | 0.056 | 5.761 |

Fitted parallel fraction α = 0.890
