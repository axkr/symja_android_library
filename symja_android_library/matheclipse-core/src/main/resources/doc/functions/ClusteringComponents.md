## ClusteringComponents

```
ClusteringComponents(array, n)
```

> replaces each element of `array` by the number of its cluster, with `n` clusters.

The clusters of `FindClusters` are numbered in the order of their first element. `ClusteringComponents(array, n, level)` clusters the parts at `level`, by default the lowest level.

See
* [Wikipedia - Cluster analysis](https://en.wikipedia.org/wiki/Cluster_analysis)

### Examples

```
>> ClusteringComponents({100, 3, 101, 4, 200}, 3)
{1,2,1,2,3}

>> ClusteringComponents({{1, 50}, {2, 51}}, 2)
{{1,2},{1,2}}
```

### Related terms

[FindClusters](FindClusters.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ClusteringComponents](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClusteringFunctions.java#L1409)
