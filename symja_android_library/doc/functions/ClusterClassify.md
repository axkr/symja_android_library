## ClusterClassify

```
ClusterClassify({e1, e2, ...})
```

> divides the elements into clusters as [FindClusters](FindClusters.md) does and returns a `ClassifierFunction`, which gives the number of the cluster a new element belongs to.

```
ClusterClassify({e1, e2, ...}, n)
```

> uses `n` clusters, or at most `n` with `UpTo(n)`.

The elements are numbers, vectors or strings. The clusters are numbered `1, 2, ...`. A new element belongs to the cluster of the nearest of the elements `e1, e2, ...`; the distance of strings is their [EditDistance](EditDistance.md).

### Examples

```
>> c = ClusterClassify({2.0, 2.5, 31.0, 32.0, 77.0, 78.5});

>> c[{0, 40, 90}]
{1,2,3}

>> c[31.5, "Probabilities"]
<|1->0.0,2->1.0,3->0.0|>
```

### Related terms
[Classify](Classify.md), [ClusteringTree](ClusteringTree.md), [Dendrogram](Dendrogram.md), [EditDistance](EditDistance.md), [FindClusters](FindClusters.md), [Nearest](Nearest.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ClusterClassify](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClusteringFunctions.java#L1502)
