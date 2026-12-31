## FindClusters

```
FindClusters(list-of-data-points)
```

> split the `list-of-data-points` into clusters. The number of clusters is the one with the largest mean silhouette width. If that width isn't clearly larger than the one of as many points spread evenly over the same range, the points have no cluster structure and form one cluster. Two points at a positive distance are two clusters.

```
FindClusters(list-of-data-points, k)
```
 
> split the `list-of-data-points` into `k` clusters. Numbers are split exactly into the intervals with the least sum of squared distances to their means; points of a higher dimension, or with a `DistanceFunction`, are split by the k-means++ algorithm of David Arthur and Sergei Vassilvitski from a fixed seed.

The clusters contain the original elements in the order of the list, and the clusters are in the order of their first elements.

```
FindClusters(list-of-data-points, eps, minPts, Method->"DBSCAN", DistanceFunction->EuclideanDistance)
```

> Use the **density-based spatial clustering of applications with noise (DBSCAN)** algorithm as clustering `Method`. `eps` is the maximum radius of the neighborhood to be considered. `minPts` is the minimum number of points needed for a cluster. The `DistanceFunction` defines the function which should be used to measure the distance between 2 points.

```
FindClusters(list-of-data-points, CriterionFunction -> crit)
```

> Without a number of clusters, the mean silhouette widths decide whether the points have a cluster structure at all, and the criterion `crit` chooses how many clusters it has: `"Silhouette"` (also `Automatic`), `"CalinskiHarabasz"`, `"DaviesBouldin"` or `"Dunn"`. See [CriterionFunction](CriterionFunction.md).
   
See:  
* [Wikipedia - K-means++](https://en.wikipedia.org/wiki/K-means%2B%2B)
* [Wikipedia - K-means clustering](https://en.wikipedia.org/wiki/K-means_clustering) 
* [Wikipedia - DBSCAN](https://en.wikipedia.org/wiki/DBSCAN)
 
The points can be strings, too. Their clusters are found by average linkage with the [EditDistance](EditDistance.md).

### Examples

```
>> FindClusters({3, 4, 20, 22, 21, 50})
{{3,4},{20,22,21},{50}}

>> FindClusters({3, 4, 20, 22, 21, 50}, 2)
{{3,4,20,22,21},{50}}

>> FindClusters({10, 20, 30, 40, 50, 60, 70})
{{10,20,30,40,50,60,70}}

>> FindClusters({1, 2, 3, 20, 21, 22})
{{1,2,3},{20,21,22}}

>> FindClusters({{83.08303244924173,58.83387754182331},{45.05445510940626,23.469642649637535},{14.96417921432294,69.0264096390456},{73.53189604333602,34.896145021310076},{73.28498173551634,33.96860806993209},{73.45828098873608,33.92584423092194},{73.9657889183145,35.73191006924026},{74.0074097183533,36.81735596177168},{73.41247541410848,34.27314856695011},{73.9156256353017,36.83206791547127},{74.81499205809087,37.15682749846019},{74.03144880081527,37.57399178552441},{74.51870941207744,38.674258946906775},{74.50754595105536,35.58903978415765},{74.51322752749547,36.030572259100154},{59.27900996617973,46.41091720294207},{59.73744793841615,46.20015558367595},{58.81134076672606,45.71150126331486},{58.52225539437495,47.416083617601544},{58.218626647023484,47.36228902172297},{60.27139669447206,46.606106348801404},{60.894962462363765,46.976924697402865},{62.29048673878424,47.66970563563518},{61.03857608977705,46.212924720020965}}, 2.0, 5, Method->"DBSCAN", DistanceFunction->EuclideanDistance)

{{{73.5319,34.89615},{73.28498,33.96861},{73.45828,33.92584},{73.96579,35.73191},{74.00741,36.81736},{73.41248,34.27315},{73.91563,36.83207},{74.81499,37.15683},{74.03145,37.57399},{74.51871,38.67426},{74.50755,35.58904},{74.51323,36.03057}},{{59.27901,46.41092},{59.73745,46.20016},{58.81134,45.7115},{58.52226,47.41608},{58.21863,47.36229},{60.2714,46.60611},{60.89496,46.97692},{62.29049,47.66971},{61.03858,46.21292}}}
```

```
>> FindClusters({"kitten", "mitten", "sun", "run"})
{{kitten,mitten},{sun,run}}
```

### Related terms 
[ClusterClassify](ClusterClassify.md), [ClusteringTree](ClusteringTree.md), [BinaryDistance](BinaryDistance.md), [BrayCurtisDistance](BrayCurtisDistance.md), [ChessboardDistance](ChessboardDistance.md), [CanberraDistance](CanberraDistance.md), [CosineDistance](CosineDistance.md), [EuclideanDistance](EuclideanDistance.md), [ManhattanDistance](ManhattanDistance.md), [SquaredEuclideanDistance](SquaredEuclideanDistance.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of FindClusters](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ClusteringFunctions.java#L561)
