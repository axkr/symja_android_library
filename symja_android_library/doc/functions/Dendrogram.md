## Dendrogram

```
Dendrogram({e1, e2, ...})
```

> draws the tree of an agglomerative clustering of numbers or vectors: the leaves along the bottom, each merge as an orthogonal link at the distance of the merged clusters.

```
Dendrogram({e1 -> l1, ...})
```

> labels the leaves; `Dendrogram(data -> labels)` too.

`DistanceFunction` measures the distance of two elements (default `EuclideanDistance`). `ClusterDissimilarityFunction` measures the distance of two clusters: `"Single"` (default, the nearest members), `"Complete"` (the farthest), `"Average"` or `"Ward"`. The leaves keep the order of the data where the tree allows it. The links are drawn in light gray, with `AspectRatio -> 1/Sqrt(2)`.

### Examples

```
>> Dendrogram({1, 2, 5, 6, 12})
```

```
>> Dendrogram({{1, 1}, {1, 2}, {10, 10}, {10, 11}, {5, 5}} -> {"a", "b", "c", "d", "e"})
```

### Related terms 
[FindClusters](FindClusters.md), [EuclideanDistance](EuclideanDistance.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Dendrogram](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/ChartExtras.java#L527)
