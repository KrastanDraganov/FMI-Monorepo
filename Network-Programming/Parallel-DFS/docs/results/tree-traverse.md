Graph: `TREE n=8000000 seed=42 (directed=false vertices=8000000 edges=7999999)`, mode `TRAVERSE`, 3 warm-up + 10 measured runs, checksum 8000000

| Implementation | Threads | Mean [ms] | Std dev [ms] | Speedup S_p | Self speedup | Efficiency | Karp-Flatt e | Amdahl S_p |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| sequential | 1 | 694.781 | 19.949 | 1.000 | - | 1.000 | - | - |
| parallel | 1 | 708.266 | 25.942 | 0.981 | 1.000 | 0.981 | - | 1.000 |
| parallel | 2 | 331.058 | 4.122 | 2.099 | 2.139 | 1.049 | -0.047 | 2.000 |
| parallel | 4 | 162.772 | 1.236 | 4.268 | 4.351 | 1.067 | -0.021 | 4.000 |
| parallel | 8 | 81.262 | 0.506 | 8.550 | 8.716 | 1.069 | -0.009 | 8.000 |
| parallel | 14 | 57.856 | 2.212 | 12.009 | 12.242 | 0.858 | 0.013 | 14.000 |

Fitted parallel fraction α = 1.000
