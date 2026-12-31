## FindMinimum

```
FindMinimum(f, {x, xstart})
```

> searches for a local numerical minimum of `f` for the variable `x` and the start value `xstart`. 

```
FindMinimum(f, {x, xstart}, Method->methodName)
```

> searches for a local numerical minimum of `f` for the variable `x` and the start value `xstart`, with one of the following method names:

```
FindMinimum(f, {{x, xstart},{y, ystart},...})
```

> searches for a local numerical minimum of the multivariate function `f` for the variables `x, y,...` and the corresponding start values `xstart, ystart,...`. 

See
* [Wikipedia - Mathematical optimization](https://en.wikipedia.org/wiki/Mathematical_optimization)
* [Wikipedia - Rosenbrock function](https://en.wikipedia.org/wiki/Rosenbrock_function)

#### "Powell"

Implements [Powell's method](https://en.wikipedia.org/wiki/Powell%27s_method): line searches along a set of directions, without derivatives. 

This is the default method, if no `Method` is set.

#### "ConjugateGradient"

Implements the [Non-linear conjugate gradient](https://github.com/Hipparchus-Math/hipparchus/blob/main/hipparchus-optim/src/main/java/org/hipparchus/optim/nonlinear/scalar/gradient/NonLinearConjugateGradientOptimizer.java) optimizer.  
This is a derivative based method and the functions must be symbolically differentiable.

#### "SequentialQuadratic"

Implements the [Sequential Quadratic Programming](https://github.com/Hipparchus-Math/hipparchus/blob/main/hipparchus-optim/src/main/java/org/hipparchus/optim/nonlinear/vector/constrained/SQPOptimizerS2.java) optimizer. It takes equality and inequality constraints and the bounds `{x, x0, xmin, xmax}`. `<` and `>` are read as `<=` and `>=`, also in chains like `0 <= x < y <= 1`. A constraint can also be `Element({x,y,...}, region)` (the inequalities of `RegionMember`), `Element(x, Interval({a,b}))`, `Element(x, IntervalData({a,Less,LessEqual,b}))`, `Element(x, Reals)` or a vector inequality like `VectorGreaterEqual({{x,y},{a,b}})`. With a disjunction (`Or`, `Not` of a conjunction, `x != a`, a union of intervals) the result is the best extremum of its branches; an extremum on the excluded point of `x != a` is reported next to it. With integer variables `Element(x, Integers)` the result is the integer optimum of `NMinimize`. `FindMinimum(f, Element(x, domain))` with one variable is the same as `FindMinimum({f, Element(x, domain)}, x)`.

This is a derivative, multivariate based method and the functions must be symbolically differentiable.

#### Mathematica method names

`"SequentialQuadratic"` is no Mathematica method. The Mathematica method names are answered by the nearest method here: `"InteriorPoint"` by `"SequentialQuadratic"`, `"Newton"` and `"QuasiNewton"` by `"ConjugateGradient"`, `"PrincipalAxis"` by `"Powell"`.

#### "BOBYQA"

Implements [Powell's BOBYQA](https://github.com/Hipparchus-Math/hipparchus/blob/master/hipparchus-optim/src/main/java/org/hipparchus/optim/nonlinear/scalar/noderiv/BOBYQAOptimizer.java) optimizer (Bound Optimization BY Quadratic Approximation). 

The "BOBYQA" method falls back to "CMAES" if the objective function has dimension 1.

#### "CMAES"

Implements the [Covariance Matrix Adaptation Evolution Strategy (CMA-ES)](https://github.com/Hipparchus-Math/hipparchus/blob/master/hipparchus-optim/src/main/java/org/hipparchus/optim/nonlinear/scalar/noderiv/BOBYQAOptimizer.java) optimizer. 

### Constraints

Without a `Method` option a linear function with linear constraints is minimized by the simplex algorithm, and a strictly convex quadratic function with linear constraints by a quadratic programming solver; both give the global minimum. Other functions with constraints are minimized by a local search from the start values.

### Examples

```
>> FindMinimum(Sin(x), {x, 0.5}) 
{-1.0,{x->-1.5708}}

>> FindMinimum(Sin(x)*Sin(2*y), {{x, 2}, {y, 2}}, Method -> "ConjugateGradient") 
{-1.0,{x->1.5708,y->2.35619}}        

>> FindMinimum({(x+2)^2+(y+1)^2, x>=-1 && 2*x-2*y>=-1}, {x,y})
{1.0,{x->-1.0,y->-1.0}}
```

### Related terms 
[FindMaximum](FindMaximum.md), [FindRoot](FindRoot.md), [NRoots](NRoots.md), [Solve](Solve.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of FindMinimum](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/FindMinimum.java#L229)
