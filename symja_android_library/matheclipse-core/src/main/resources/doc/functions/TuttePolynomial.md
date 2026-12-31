## TuttePolynomial

```
TuttePolynomial(g, {x, y})
TuttePolynomial(g)
```

> computes the Tutte polynomial of a graph. The first form writes it in `x` and `y`, the second one gives it as a function of the formal symbols `\[FormalX]` and `\[FormalY]`. The edge directions are ignored. `T(1,1)` is the number of spanning trees, and `(-1)^(n-1) z T(1-z, 0)` the chromatic polynomial of a connected graph with `n` vertices.

See:
* [Wikipedia - Tutte polynomial](https://en.wikipedia.org/wiki/Tutte_polynomial)

### Examples

```
>> TuttePolynomial(CycleGraph(4),{x,y})
x+x^2+x^3+y

>> TuttePolynomial(CycleGraph(3))
Function({x,y},x+x^2+y)

>> TuttePolynomial(PetersenGraph(),{1,1})
2000
```

The number of spanning trees of a graph is the value of its Tutte polynomial at `{1, 1}`. For complete graphs with `n = 2, 3, 4, ...` vertices it is `n^(n - 2)`: [OEIS - A000272](https://oeis.org/A000272)

```
>> Table(TuttePolynomial(CompleteGraph(n), {1, 1}), {n, 2, 6})
{1,3,16,125,1296}
```

### Related terms
`ChromaticPolynomial`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TuttePolynomial](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-graphtheory/src/main/java/org/matheclipse/graphtheory/reflection/TuttePolynomial.java#L30)
