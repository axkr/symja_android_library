## ClusteringTree

```
ClusteringTree({e1, e2, ...})
```

> returns a tree graph of the hierarchical clustering of the numbers, vectors or strings `e1, e2, ...`. The nearest two clusters are merged, step by step, until there is only one, the root of the tree.

```
ClusteringTree({e1, e2, ...}, h)
```

> joins the clusters which are nearer to each other than `h` to one leaf.

The elements can have labels, as `{e1 -> label1, ...}`, `{e1, ...} -> {label1, ...}` or as an association `<|label1 -> e1, ...|>`. The vertices are the numbers `1, 2, ...` with the root `1`. The `VertexWeight` of a vertex is the distance at which its two parts were merged, and `0` for a leaf.

Options:

* `DistanceFunction` - the distance of two elements, by default `EuclideanDistance` for numbers and vectors and `EditDistance` for strings.
* `ClusterDissimilarityFunction` - the distance of two clusters: `"Single"`, `"Average"`, `"Complete"`, `"WeightedAverage"`, `"Centroid"`, `"Median"` or `"Ward"`.

See:
* [Wikipedia - Hierarchical clustering](https://en.wikipedia.org/wiki/Hierarchical_clustering)

### Examples

```
>> EdgeList(ClusteringTree({3, 4, 8, 20}))
{1->2,1->3,2->4,2->5,4->6,4->7}
```

### Related terms
[ClusterClassify](ClusterClassify.md), [Dendrogram](Dendrogram.md), [EditDistance](EditDistance.md), [EuclideanDistance](EuclideanDistance.md), [FindClusters](FindClusters.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ClusteringTree](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClusteringFunctions.java#L1577)
