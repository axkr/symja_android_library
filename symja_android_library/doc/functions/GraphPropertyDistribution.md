## GraphPropertyDistribution

```
GraphPropertyDistribution(expr, g \[Distributed] gdist)
```

> returns the distribution of the property `expr` of the random graphs `g` with the distribution `gdist`.

The `EdgeCount`, the `VertexCount` and the `VertexDegree` of a vertex of `BernoulliGraphDistribution(n, p)` and `UniformGraphDistribution(n, m)` have binomial, constant and hypergeometric distributions. Other properties stay unevaluated; `RandomVariate` evaluates them on graphs sampled with `RandomGraph`.

See
* [Wikipedia - Random graph](https://en.wikipedia.org/wiki/Random_graph)

### Examples

```
>> GraphPropertyDistribution(EdgeCount(g), g \[Distributed] BernoulliGraphDistribution(6, 1/3))
BinomialDistribution(15,1/3)

>> GraphPropertyDistribution(VertexDegree(g, 1), g \[Distributed] UniformGraphDistribution(6, 4))
HypergeometricDistribution(4,5,15)
```

### Related terms

`BernoulliGraphDistribution`, `UniformGraphDistribution`, [RandomGraph](RandomGraph.md), [EdgeCount](EdgeCount.md), `VertexDegree`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of GraphPropertyDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ProcessDistributions.java#L894)
