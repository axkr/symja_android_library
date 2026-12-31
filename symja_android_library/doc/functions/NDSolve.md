## NDSolve

```
NDSolve({equation-list}, functions, t)
```
> attempts to solve the linear differential `equation-list` for the `functions` and the time-dependent-variable `t`. Returns an `InterpolatingFunction` function object.

See:  
* [Wikipedia - Ordinary differential equation](https://en.wikipedia.org/wiki/Ordinary_differential_equation)

### Examples

Example taken from [Tutorial — Differential Equations](https://socialinnovationsimulation.com/2013/07/19/tutorial-differential-equations-2/)

```
>> model=NDSolve({x'(t) == 10*(y(t) - x(t)), y'(t) == x(t)*(28 - z(t)) - y(t), z'(t) == x(t)*y(t) - 8/3*z(t), x(0)== 0, y(0) == 1, z(0) == 0}, {x, y, z}, {t, 0, 20})
{{x->InterpolatingFunction({{0.0,20.0}},<>),y->InterpolatingFunction({{0.0,20.0}},<>),z->InterpolatingFunction({{0.0,20.0}},<>)}}

{{x->InterpolatingFunction({{0.0,20.0}},<>),y->InterpolatingFunction({{0.0,20.0}},<>),z->InterpolatingFunction({{0.0,20.0}},<>)}}
```

An `InterpolatingFunction` prints as the range it is defined on. Bind one to a symbol to sample the solution - only an identifier can head a function application, so `(y /. Part(m, 1))(0.5)` would be read as a multiplication instead:

```
>> m = NDSolve({y'(x) == y(x), y(0) == 1}, y, {x, 0, 1}); f = y /. Part(m, 1); f(0.5)
1.64872

1.64872
```

Equations of higher order are reduced automatically:

```
>> s = NDSolve({y''(x) + y(x) == 0, y(0) == 1, y'(0) == 0}, y, {x, 0, 4}); g = y /. Part(s, 1); g(N(Pi))
-1.0

-1.0
```

The initial conditions may be given at any point of the range, not only at its start. Here they are given at `t == 1` and the equation is integrated in both directions to cover `{t, 0, 2}`:

```
>> h = NDSolve({w'(t) == w(t), w(1) == 1}, w, {t, 0, 2}); fw = w /. Part(h, 1); {fw(0.0), fw(2.0)}
{0.367879,2.71828}

{0.367879,2.71828}
```

Plot the interpolating function and the sine function.

```
>> Plot({Evaluate(z(t) /.model)}, {t, 0, 20})
```

A solution which blows up before the end of the requested range comes back defined only on the range which could be integrated, rather than not at all. `y'(t) == y(t)^2, y(0) == 1` is `1/(1-t)`, whose pole at `t == 1` stops the stepping well short of the requested `t == 2`:

```
>> b = NDSolve({y'(t) == y(t)^2, y(0) == 1}, y, {t, 0, 2}); fb = y /. Part(b, 1); fb(0.5)
NDSolve: At t == 1.0, step size is effectively zero; singularity or stiff system suspected.2.0

2.0
```

This is what a shooting method needs: it guesses initial values whose trajectory diverges all the time, and failing the whole call on such a guess would break the search which made it. An `NDSolve::ndsz` message reports where the stepping gave up, and sampling the solution beyond that point extrapolates and says so.

### Options

`AccuracyGoal` sets the absolute and `PrecisionGoal` the relative local error, each as a number of digits. `Automatic` asks for twelve digits of both, which is tighter than the default Mathematica uses at machine precision, because the accuracy of a located event is bounded by it.

```
>> f=NDSolveValue({y'(x)==y(x),y(0)==1},y,{x,0,1},AccuracyGoal->6,PrecisionGoal->6);f(1.0)
2.71828

2.71828
```

`Method` selects the time integration method: `"ExplicitRungeKutta"`, `"Adams"`, `"Extrapolation"`, `"FixedStep"`, `"StiffnessSwitching"` or `"BDF"`. By default (and with `"StiffnessSwitching"`) an explicit Runge-Kutta method is used until its steps are bounded by stability rather than accuracy - a stiff system - and a linearly implicit Rosenbrock method of order 4 takes over from there; `"BDF"` uses the Rosenbrock method throughout. Without `AccuracyGoal` and `PrecisionGoal` the stiff method works to about 8 digits. A named explicit method never switches.

```
>> f=NDSolveValue({y'(x)==y(x),y(0)==1},y,{x,0,1},Method->"Adams");f(1.0)
2.71828

2.71828
```

Methods which are built of simple steps keep a property of the solution. With `StartingStepSize` their steps have this size, otherwise the step size is controlled. For `"DoubleStep"` it is only the size of the first step:

* `"SymplecticPartitionedRungeKutta"` for Hamiltonian systems, with `"DifferenceOrder"` 1, 2, 3, 4, 6, 8 or 10 and `"PositionVariables"`
* `{"Projection", Method->m, "Invariants"->{...}}` keeps the given expressions constant
* `{"OrthogonalProjection", Method->m, "Dimensions"->{n,p}}` keeps the columns of a matrix orthonormal
* `{"Splitting", "Equations"->{eqs1,eqs2}, Method->{m1,m2}, "DifferenceOrder"->n}`
* `{"Composition", Method->{...}, "Coefficients"->{...}}`
* `{"DoubleStep", Method->m}`, `"LocallyExact"` and `"ExplicitModifiedMidpoint"`

```
>> NDSolveValue({q''(t)==-q(t),q(0)==1,q'(0)==0},q(2),{t,0,2},Method->{"SymplecticPartitionedRungeKutta","DifferenceOrder"->4})
-0.416147

-0.416147
```

`DiscreteVariables -> {d1, d2, ...}` names functions which keep their value between the actions of `WhenEvent` entries. Each one is integrated with `d'(t) == 0`, so it needs an initial value and changes only where an event sets it. A discrete variable which isn't asked for is left out of the result.

```
>> s=NDSolve({x'(t)==a(t),x(0)==0,a(0)==1,WhenEvent(Mod(t,1)==0,a(t)->-a(t))},x,{t,0,3},DiscreteVariables->{a});{x(0.5),x(1.5)}/.s
{{0.5,0.5}}

{{0.5,0.5}}
```

### Discontinuous right hand sides

The integration stops where a term such as `Sign`, `UnitStep`, `Floor`, `Mod`, `If` or `Piecewise` jumps and goes on with the new value. If the solutions on both sides lead back to the surface of the jump, the solution slides along it:

```
>> NDSolveValue({y'(t)==Floor(t),y(0)==0},y(3),{t,0,3})
3.0

3.0

>> NDSolveValue({y'(t)==1/2-Sign(y(t)),y(0)==1},y(3),{t,0,3})
0.0

0.0
```

With a `WorkingPrecision` of more digits than a machine number the points where a term jumps are located with this precision:

```
>> NDSolveValue({y'(t)==y(t)+UnitStep(y(t)-2),y(0)==1},y(1),{t,0,1},WorkingPrecision->30)
3.07742274268856785304043120703

3.07742274268856785304043120703
```

`Method->{"DiscontinuityProcessing"->False}` switches this off.

### EventLocator

`Method->{"EventLocator", ...}` stops or interrupts the integration where an expression crosses zero. Its sub-options are `"Event"` (an expression, or a list of them), `"EventAction"` (default `Throw(Null,"StopIntegration")`), `"Direction"` (`1`, `-1` or `All`), `"EventCondition"`, `"EventLocationMethod"` (`"Brent"` or `"LinearInterpolation"`) and a nested `Method`.

The action has to be given with `:>` rather than `->`, so that it is held until the event is reached and `t` and the dependent functions in it are the numbers of that moment:

```
>> NDSolve({y'(t)==-y(t),y(0)==1},y,{t,0,10},Method->{"EventLocator","Event"->y(t)-0.5,"EventAction":>Throw(stop=t,"StopIntegration")});stop
0.693147

0.693147
```

An action which does not throw lets the integration continue, so events can be counted or collected. `"Direction"->1` restricts this to the crossings where the event expression increases:

```
>> n=0;NDSolve({y''(t)+y(t)==0,y(0)==1,y'(0)==0},y,{t,0,10},Method->{"EventLocator","Event"->y(t),"Direction"->1,"EventAction":>(n=n+1)});n
1

1
```

Events are only looked for where the event expression changes sign between two steps, so more than one crossing within a single step can be missed.

### Related terms
[DSolve](DSolve.md), [InterpolatingFunction](InterpolatingFunction.md), [NRoots](NRoots.md), [Solve](Solve.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of NDSolve](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/NDSolve.java#L73)
