## NIntegrate
```
NIntegrate(f, {x,a,b})
```
> computes the numerical univariate real integral of `f` with respect to `x` from `a` to `b`.

```
NIntegrate(f, {x,a,b}, {y,c,d}, ...)
```
> computes a multidimensional integral; the bounds of an inner variable may depend on the outer ones.

```
NIntegrate(f, {x,y,...} ∈ region)
```
> integrates over a region, a curve or a surface.

```
NIntegrate(f, Element({x,y,z}, region))
```
> computes the numerical integral of `f` over the surface of the sphere `region = Sphere(center, radius)` or over the ball `region = Ball(center, radius)`.


See: 
* [Wikipedia - Numerical integration](https://en.wikipedia.org/wiki/Numerical_integration)
* [Wikipedia - Trapezoidal rule](https://en.wikipedia.org/wiki/Trapezoidal_rule)
* [Wikipedia - Romberg's method](https://en.wikipedia.org/wiki/Romberg%27s_method)
* [Wikipedia - Riemann sum](https://en.wikipedia.org/wiki/Riemann_sum)
* [Wikipedia - Simpson's rule](https://en.wikipedia.org/wiki/Simpson%27s_rule)
* [Wikipedia - Truncation error (numerical integration)](https://en.wikipedia.org/wiki/Truncation_error_(numerical_integration))
* [Wikipedia - Gauss-Kronrod quadrature formula)](https://en.wikipedia.org/wiki/Gauss%E2%80%93Kronrod_quadrature_formula)

### Examples
```   
>> NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1), {x,0,1})
-0.0208333
```

With `Method->Automatic` the integral is computed in these steps:

1. The interval is split where the symbolic form of the integrand has a kink, a jump or a pole: at the real zeros and poles of rational arguments of `Abs`, `RealAbs`, `Sign`, `UnitStep`, `HeavisideTheta`, `Max`, `Min`, `Clip` and of the conditions of `Piecewise`, where rational arguments of `Floor`, `Ceiling`, `Round`, `IntegerPart`, `FractionalPart` cross an integer, and at the real poles of a rational denominator. A factor `E^p(x)` with a polynomial `p` is split at the maxima of `p` and at 1, 3, 6 and 12 widths beside them, so that a narrow peak is not missed by every node of the rules. An infinite interval `(-Infinity, Infinity)` is split at `0`. The points of the option `Exclusions -> {c1, x == c2, ...}` are split points too; an equation `lhs == rhs` in `x` excludes the real zeros and poles of `lhs - rhs`, and in a multidimensional integral each variable takes the equations in it.
2. An integrand `g(x)*Sin(w*x+c)` or `g(x)*Cos(w*x+c)` on an infinite interval, with `g(x)` tending to `0`, is integrated from one zero of the oscillating factor to the next, and the series of these half periods is summed with Wynn's epsilon algorithm.
3. Otherwise every piece is integrated with the globally adaptive Gauss-Kronrod rule of QUADPACK (`QAGS`, and `QAGI` for an infinite piece), whose epsilon extrapolation handles integrable endpoint singularities. A piece which stops at a point where the integrand cannot be evaluated is split there. A piece which fails for another reason than divergence is tried again with the `DoubleExponential` (tanh-sinh) rule.
4. If that fails too, the integral is tried symbolically with `Integrate`. Otherwise it stays unevaluated with the message `NIntegrate::ncvb` (no convergence, e.g. a divergent integral) or `NIntegrate::slwcon` (converging too slowly).

```
>> NIntegrate(Abs(x^2-2*x), {x,-10,10})
669.3333

>> NIntegrate(1/Sqrt(x), {x,0,1})
2.0

>> NIntegrate(Sin(x)/x, {x,0,Infinity})
1.5708

>> NIntegrate(1/x, {x,0,1})
NIntegrate(1/x,{x,0,1})
```

An integral over a box in two or three dimensions may be singular at single points, and points inside the range of a variable split the range:

```
>> NIntegrate(1/Sqrt(x^2+y^2), {x,0,1}, {y,0,1})
1.76275

>> NIntegrate(x*y, {x,0,1/3,1}, {y,0,1})
0.25
```

`MinRecursion->r` halves finite ranges `r` times before the integration. `r` must not be greater than `MaxRecursion`, which is `9` by default for one variable.

The rules `DoubleExponential`, `ClenshawCurtisRule`, `GaussLobattoRule`, `NewtonCotesRule`, `Romberg`, `Simpson`, `Trapezoid` and `LegendreGauss` can be selected explicitly; they are used as requested, without switching. `LegendreGauss` is a fixed-order rule without a convergence test, it returns a finite number even for a divergent integral.

The strategies and rules `GlobalAdaptive`, `LocalAdaptive`, `GaussKronrod`, `GaussKronrodRule`, `LobattoKronrodRule`, `TrapezoidalRule`, `LevinRule`, `DoubleExponentialOscillatory`, `ExtrapolatingOscillatory`, the preprocessors `SymbolicPreprocessing`, `UnitCubeRescaling`, `OscillatorySelection`, `DuffyCoordinates`, and the multidimensional `MultidimensionalRule`, `CartesianRule`, `MonteCarlo`, `QuasiMonteCarlo`, `AdaptiveMonteCarlo`, `AdaptiveQuasiMonteCarlo`, `MultiPeriodic` are accepted and run the `Automatic` steps, which choose an adaptive rule with an error estimate for each piece. A method can be given with sub-options, `Method -> {"GlobalAdaptive", Method -> "GaussKronrodRule", "SingularityHandler" -> "IMT"}`; an unknown method is reported with `NIntegrate::badmtd` (and `NIntegrate::nsr` for an unknown rule of a strategy), an unknown sub-option with `NIntegrate::moptxn`, a sub-option which takes `True`, `False` or `Automatic` with `NIntegrate::opttfa` and another invalid value with `NIntegrate::par`, and the call stays unevaluated. An invalid value of `MaxRecursion` or `Exclusions` is reported with `NIntegrate::par`, a variable given twice with `NIntegrate::dupv`.

```
>> NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1), {x,0,1}, Method->LegendreGauss)
-0.0208333

>> NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1), {x,0,1}, Method->Simpson)
-0.0208333

>> NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1), {x,0,1}, Method->Trapezoid)
-0.0208333

>> NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1), {x,0,1}, Method->Romberg)
-0.0208333

>> NIntegrate(Exp(-x^2),{x,-Infinity,Infinity}, Method->GaussKronrod) 
1.77245

>> NIntegrate(Cos(200*x),{x,0,1}, Method->GaussKronrod) 
-0.00436649
```

Other options include `MaxIterations` (the maximum number of integrand evaluations of an adaptive rule), `MaxRecursion` (`MaxRecursion -> r` allows at most `2^r` pieces of the range), `Exclusions` (points where the range is split), `MaxPoints` (the number of points of the `LegendreGauss` rule), `PrecisionGoal` (`10^(-PrecisionGoal)` is the relative error tolerance, and the result is rounded to that many decimal places) and `AccuracyGoal` (`10^(-AccuracyGoal)` is the absolute error tolerance, `Infinity` for none)

```
>> NIntegrate((x-1)*(x-0.5)*x*(x+0.5)*(x+1), {x,0,1}, Method->Trapezoid, MaxIterations->5000)
-0.0208333
```

### Multidimensional integrals

```
NIntegrate(f, {x,a,b}, {y,c,d}, ...)
```

> integrates over several variables; the limits of a later variable may depend on the earlier ones.

A separable integrand or a polynomial over a box is integrated with one-dimensional rules per factor. Otherwise the one-dimensional rules are nested, whose cost grows exponentially with the dimension: from 5 dimensions on, a box with numeric limits is integrated with quasi-Monte Carlo points instead, if the `PrecisionGoal` is at most 6. If those points don't reach the goal, the nested rules are used.

`Method -> "QuasiMonteCarlo"` samples a Sobol sequence, shifted modulo 1 by 8 independent random vectors; the mean of the 8 estimates is the result and three standard errors of that mean are the error estimate. `Method -> "MonteCarlo"` samples pseudorandom points in the same way. The number of points is doubled until the relative error estimate is below `10^(-PrecisionGoal)` (default `10^-4` for `"QuasiMonteCarlo"`, `10^-2` for `"MonteCarlo"`) or the option `MaxPoints` (default `2^20` integrand evaluations) is reached, in which case the estimate is returned with the message `NIntegrate::maxp`. Infinite limits are mapped onto the unit interval. The sub-option `Method -> {"QuasiMonteCarlo", "RandomSeed" -> n}` sets the seed of the random shifts; without it the seed is fixed, so the result is reproducible. Limits which depend on another variable are integrated with the nested rules.

```
>> NIntegrate(1/(1+x+y+z+v+w), {x,0,1}, {y,0,1}, {z,0,1}, {v,0,1}, {w,0,1})
0.2965

>> NIntegrate(Exp(-a^2-b^2-c^2), {a,-Infinity,Infinity}, {b,0,Infinity}, {c,0,1}, Method->"QuasiMonteCarlo", PrecisionGoal->3)
1.17305
```

Integrate along a complex line:

```
>> NIntegrate(1.25+I*2.0+(-3.25+I*0.125)*x+(I*3.0)*x^2,{x, -1.75+I*4.0, 1.5+I*(-12.0)})
-1427.492+I*(-709.0664)
```

With a `WorkingPrecision` above machine precision a complex segment is integrated at that precision too, and an exact end where the integrand is singular, like `1/7` in `1/Sqrt(x - 1/7)`, is moved into the integrand `f(1/7 + t)`, so that the end cancels exactly. A real range is split at the points of `Exclusions`, at the jumps and kinks of step 1 when the integrand has them exactly at a rational, like `1/5, 2/5, ...` for `Floor(5*x)`, at the peaks of `E^p(x)` and at the real parts of complex poles close to the range, like `0` for `1/(10^-4 + x^2)`.

A multidimensional integral over constant bounds whose integrand is a product of factors in different variables - also `E^(a(x) + b(y))`, and the cosine or sine of such a sum - is the product of lower dimensional integrals. A polynomial over a box is integrated exactly by a product Gauss-Legendre rule, and an integrand which depends on `x^2 + y^2 + ...` only, over the whole space or half lines from `0`, by one radial integral. Over a box `[-a, a] x [-b, b] x ...` (or halves of it from `0`) a radial integrand is integrated radially if a cut-off like `Boole(x^2 + y^2 + ... <= c)` makes it `0` outside a ball inside the box:

```
>> NIntegrate(Exp(-(a+b+c+d+e+f)), {a,0,1}, {b,0,1}, {c,0,1}, {d,0,1}, {e,0,1}, {f,0,1})
0.0637969

>> NIntegrate(1/(1+x^2+y^2)^3, {x,-Infinity,Infinity}, {y,-Infinity,Infinity})
1.5708

>> NIntegrate(Boole(a^2+b^2+c^2+d^2 <= 1), {a,-1,1}, {b,-1,1}, {c,-1,1}, {d,-1,1})
4.9348
```

Regions: `Rectangle`, `Cuboid`, `Disk` and `Annulus` (also ellipses and sectors, in polar coordinates; radii and angles in either order, and a range of angles of more than a full turn is the whole disk, as `Area` takes them), `Triangle`, `Simplex`, `Tetrahedron`, `Polygon` (triangulated), `ParametricRegion`, the curves `Circle` and `Line`, `Sphere` and `Ball`, and every region whose condition from `RegionMember` `Reduce` splits into cylindrical cells, like `ImplicitRegion`, `RegionUnion` and `RegionIntersection`. A region which cannot be integrated over is reported with `NIntegrate::reg`.

```
>> NIntegrate(x^2+y^2, {x,y} ∈ Disk())
1.5708

>> NIntegrate(1, {x,y} ∈ ImplicitRegion(1 <= x^2+y^2 <= 4, {x,y}))
9.42478

>> NIntegrate(x^2, {x,y} ∈ Circle({0,0}, 2))
25.13274
```

Integrate over the surface of a sphere `Sphere(center, radius)` or over a ball `Ball(center, radius)` in three dimensions (Lebedev quadrature on the sphere):

```
>> NIntegrate(Exp(x), Element({x,y,z}, Sphere({1,0,0}, 2)))
247.7794

>> NIntegrate(x^2+y^2+z^2, Element({x,y,z}, Ball()))
2.51327
```

### Related terms 
[D](D.md), [DSolve](DSolve.md), [Integrate](Integrate.md), [Limit](Limit.md), [ND](ND.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of NIntegrate](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/NIntegrate.java#L164)
