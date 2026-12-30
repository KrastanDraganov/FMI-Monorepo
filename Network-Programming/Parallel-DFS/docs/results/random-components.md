Graph: `RANDOM n=4000000 m=20000000 seed=42 directed=false (directed=false vertices=4000000 edges=20000000)`, mode `COMPONENTS`, 3 warm-up + 10 measured runs, checksum 173

| Implementation | Threads | Mean [ms] | Std dev [ms] | Speedup S_p | Self speedup | Efficiency | Karp-Flatt e | Amdahl S_p |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| sequential | 1 | 693.465 | 32.642 | 1.000 | - | 1.000 | - | - |
| parallel | 1 | 784.333 | 32.750 | 0.884 | 1.000 | 0.884 | - | 1.000 |
| parallel | 2 | 510.189 | 79.710 | 1.359 | 1.537 | 0.680 | 0.471 | 1.816 |
| parallel | 4 | 229.772 | 2.661 | 3.018 | 3.414 | 0.755 | 0.108 | 3.068 |
| parallel | 8 | 110.781 | 2.409 | 6.260 | 7.080 | 0.782 | 0.040 | 4.681 |
| parallel | 14 | 77.829 | 4.130 | 8.910 | 10.078 | 0.636 | 0.044 | 6.043 |

Fitted parallel fraction α = 0.899
