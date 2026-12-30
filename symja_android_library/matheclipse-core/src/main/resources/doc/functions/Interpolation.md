## Interpolation

```
Interpolation(data-list)
```

> return an `InterpolationFunction` for the `data-list`.

```
Interpolation(data-list, point)
```

> return the value for a given `point` interpolating the `data-list`.

Rows `{x, y, f}` give a function of two variables. If the points `{x, y}` form a complete grid it interpolates on the grid; otherwise it is linear on each triangle of the Delaunay triangulation of the points and is continued linearly from the nearest triangle outside of them, also beyond the points' bounding box, with the message `InterpolatingFunction::femdmval`. For such scattered points an `InterpolationOrder` other than `1` or `All` prints `Interpolation::udeg`, and data other than machine numbers print `Interpolation::umprec` and are taken as machine numbers. A point `{x, y}` given twice (`Interpolation::indp`), or points `{x, y}` all on a line (`Interpolation::umesh`), leave the call unevaluated.


### Examples

```
>> ipf=Interpolation(Table({x, Exp(4/(1+x^2))}, {x, 0, 3, 0.5})); ipf(2.5)
1.73624

>> Interpolation(Table({x, Exp(4/(1+x^2))}, {x, 0, 3, 0.5}), 2.5)
1.73624

>> Exp(4/(1 + 2.5^2)) 
1.73624

>> ipf = Interpolation({{0., 0., 1.}, {2., 0., 3.}, {0., 2., 5.}, {2., 3., 0.}, {1., 1., 2.}}, InterpolationOrder -> 1); {ipf(1, 1), ipf(1/2, 1/2)}
{2.0,1.5}
```
 
### Related terms 
[InterpolatingFunction](InterpolatingFunction.md) 

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of Interpolation](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/Interpolation.java#L24)
