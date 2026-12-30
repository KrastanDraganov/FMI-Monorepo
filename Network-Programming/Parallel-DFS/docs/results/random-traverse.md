Graph: `RANDOM n=4000000 m=20000000 seed=42 directed=false (directed=false vertices=4000000 edges=20000000)`, mode `TRAVERSE`, 3 warm-up + 10 measured runs, checksum 3999826

| Implementation | Threads | Mean [ms] | Std dev [ms] | Speedup S_p | Self speedup | Efficiency | Karp-Flatt e | Amdahl S_p |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| sequential | 1 | 754.187 | 19.264 | 1.000 | - | 1.000 | - | - |
| parallel | 1 | 723.782 | 27.073 | 1.042 | 1.000 | 1.042 | - | 1.000 |
| parallel | 2 | 332.728 | 7.425 | 2.267 | 2.175 | 1.133 | -0.118 | 2.000 |
| parallel | 4 | 159.575 | 2.051 | 4.726 | 4.536 | 1.182 | -0.051 | 4.000 |
| parallel | 8 | 83.973 | 5.715 | 8.981 | 8.619 | 1.123 | -0.016 | 8.000 |
| parallel | 14 | 58.407 | 1.881 | 12.913 | 12.392 | 0.922 | 0.006 | 14.000 |

Fitted parallel fraction α = 1.000
