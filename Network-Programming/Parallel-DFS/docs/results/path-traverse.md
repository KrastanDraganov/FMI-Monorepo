Graph: `PATH n=4000000 (directed=false vertices=4000000 edges=3999999)`, mode `TRAVERSE`, 3 warm-up + 10 measured runs, checksum 4000000

| Implementation | Threads | Mean [ms] | Std dev [ms] | Speedup S_p | Self speedup | Efficiency | Karp-Flatt e | Amdahl S_p |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| sequential | 1 | 12.423 | 0.588 | 1.000 | - | 1.000 | - | - |
| parallel | 1 | 19.113 | 0.522 | 0.650 | 1.000 | 0.650 | - | 1.000 |
| parallel | 2 | 18.970 | 0.454 | 0.655 | 1.008 | 0.327 | 2.054 | 1.000 |
| parallel | 4 | 18.800 | 0.395 | 0.661 | 1.017 | 0.165 | 1.684 | 1.000 |
| parallel | 8 | 18.887 | 0.293 | 0.658 | 1.012 | 0.082 | 1.595 | 1.000 |
| parallel | 14 | 18.953 | 0.630 | 0.655 | 1.008 | 0.047 | 1.566 | 1.000 |

Fitted parallel fraction α = 0.000
