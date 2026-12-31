## CriterionFunction

```
FindClusters(data, CriterionFunction -> crit)
```

> is an option of `FindClusters`, which chooses the number of clusters by the criterion `crit` when no number is given.

The partitions into 2 up to 10 clusters are compared. The mean silhouette widths always decide whether the points have a cluster structure at all; points spread evenly are one cluster. The criterion then picks the number of clusters with the best score:

* `Automatic`, `"Silhouette"` - the largest mean silhouette width
* `"CalinskiHarabasz"` - the largest ratio of the variance between the cluster centroids to the variance within the clusters, each divided by its degrees of freedom
* `"DaviesBouldin"` - the smallest mean over the clusters of the largest ratio of the spreads of two clusters to the distance of their centroids
* `"Dunn"` - the largest ratio of the least distance between points of different clusters to the largest distance within a cluster
* `"StandardDeviation"` - the elbow of the pooled standard deviation within the clusters
* `"RSquared"` - the elbow of the fraction of the variance the clusters explain

A single point split off as a cluster has no spread, so the Calinski-Harabasz and Davies-Bouldin indices don't count partitions with such a cluster. The pooled standard deviation and the explained variance improve with every further cluster; their elbow is the number of clusters whose factor of improvement over one cluster less is largest compared with the factor one cluster more brings.

Any other value prints `FindClusters::nocrit` and leaves the call unevaluated.

`CriterionFunction` has no evaluation of its own.

See:
* [Wikipedia - Silhouette (clustering)](https://en.wikipedia.org/wiki/Silhouette_(clustering))
* [Wikipedia - Calinski-Harabasz index](https://en.wikipedia.org/wiki/Calinski%E2%80%93Harabasz_index)
* [Wikipedia - Davies-Bouldin index](https://en.wikipedia.org/wiki/Davies%E2%80%93Bouldin_index)
* [Wikipedia - Dunn index](https://en.wikipedia.org/wiki/Dunn_index)

### Examples

```
>> FindClusters({1, 1.2, 1.4, 5, 5.3, 5.5, 9, 9.1, 9.4, 20, 20.5}, CriterionFunction -> "Dunn")
{{1,1.2,1.4},{5,5.3,5.5},{9,9.1,9.4},{20,20.5}}

>> FindClusters({1, 2, 3, 4, 5, 6, 7, 8}, CriterionFunction -> "CalinskiHarabasz")
{{1,2,3,4,5,6,7,8}}
```

### Related terms
[FindClusters](FindClusters.md)

### Github

* [Implementation of CriterionFunction](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClusteringFunctions.java)
