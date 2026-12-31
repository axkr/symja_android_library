## FirstPassageTimeDistribution

```
FirstPassageTimeDistribution(DiscreteMarkovProcess(alpha, m), f)
```

> returns the distribution of the first time `>= 1` at which the Markov chain is in the state `f` or in one of the states of the list `f`.

If the chain starts in `f`, it is the time of the first return. With `beta = alpha.m`, the matrix `q` of the moves between the states outside of `f` and the probabilities `r` to move into `f`, the probability of the time `k >= 2` is `beta.q^(k-2).r`. The mean `1 + beta.N.1` and the variance follow from the fundamental matrix `N = Inverse(1 - q)`. A symbolic time gives `PDF` and `CDF` if there is a single state before the target. If the target is not reached with certainty, the properties stay unevaluated.

See
* [Wikipedia - Markov chain](https://en.wikipedia.org/wiki/Markov_chain)

### Examples

```
>> Table(PDF(FirstPassageTimeDistribution(DiscreteMarkovProcess(1, {{1/2, 1/2}, {1/4, 3/4}}), 2), k), {k, 4})
{1/2,1/4,1/8,1/16}

>> {Mean(FirstPassageTimeDistribution(DiscreteMarkovProcess(1, {{1/2, 1/2}, {1/4, 3/4}}), 1)), Variance(FirstPassageTimeDistribution(DiscreteMarkovProcess(1, {{1/2, 1/2}, {1/4, 3/4}}), 1))}
{3,10}
```

### Related terms

[StationaryDistribution](StationaryDistribution.md), [SliceDistribution](SliceDistribution.md), `DiscreteMarkovProcess`

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of FirstPassageTimeDistribution](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ProcessDistributions.java#L548)
