## KochCurve

```
KochCurve(n)
```

> gives the Koch curve of order `n` from `{0, 0}` to `{1, 0}` as a `Line`.

```
KochCurve(n, {theta1, theta2, ...})
```

> uses the generator made of unit steps, each taken after turning by `theta_i`.

In each of the `n` steps every segment is replaced by a copy of the generator, scaled and turned so that it runs from the start to the end of the segment. The curve has at most about a million points: the order runs up to 9 for the default generator, and up to `Log(10^6)/Log(m)` for a generator of `m` steps; a larger order prints the `maxorder` message, an order which is no non-negative integer the `intnm` message.

### Examples

```
>> KochCurve(1)
Line({{0.0,0.0},{0.333333,0.0},{0.5,0.288675},{0.666667,0.0},{1.0,0.0}})

>> Graphics(KochCurve(4))

>> Graphics(KochCurve(3, {0, Pi/2, -Pi/2, -Pi/2, Pi/2}))
```

The number of points of the Koch curve after `n = 0, 1, 2, ...` steps is `4^n + 1`: [OEIS - A052539](https://oeis.org/A052539)

```
>> Table(Length(First(KochCurve(n))), {n, 0, 5})
{2,5,17,65,257,1025}
```

### Related terms
[HilbertCurve](HilbertCurve.md), [SierpinskiCurve](SierpinskiCurve.md), [AnglePath](AnglePath.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of KochCurve](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/graphics/CurvePlots.java#L126)
