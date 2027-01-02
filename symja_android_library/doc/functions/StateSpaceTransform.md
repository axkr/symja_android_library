## StateSpaceTransform

```
StateSpaceTransform(sys, p)
```

> gives the state-space model for the states `z` with `x == p.z`.

```
StateSpaceTransform(sys, {p, q})
```

> multiplies the equations `e.x' == a.x + b.u` also by the matrix `q`. `{Automatic, q}` and `{p, Automatic}` give only one of both.

```
StateSpaceTransform(sys, {{x1->p1, ...}, {z1, ...}})
```

> transforms a nonlinear or affine model with functions `p1, ...` of the new states; `{Automatic, {z1->q1, ...}}` gives the new states as functions of the old ones.

Without a descriptor matrix `q` is the inverse of `p`. With one, or with the option `DescriptorStateSpace->True`, a matrix which isn't given is the identity matrix. If both are given and `q.p` isn't the identity matrix, the result has the descriptor matrix `q.p`.

See
* [Wikipedia - State-space representation](https://en.wikipedia.org/wiki/State-space_representation)

### Examples

```
>> StateSpaceTransform(StateSpaceModel({{{1,2},{3,4}},{{0},{1}},{{1,0}},{{0}}}),{{1,1},{0,1}})
StateSpaceModel({{{-2,-4},{3,7}},{{-1},{1}},{{1,1}},{{0}}})

>> StateSpaceTransform(NonlinearStateSpaceModel({{x1^3+x2,u},{x1}},{x1,x2},{u}),{{x1->z1,x2->z2-z1^3},{z1,z2}})
NonlinearStateSpaceModel({{z2,u+3*z1^2*z2},{z1}},{z1,z2},{u})
```

### Related terms
[StateSpaceModel](StateSpaceModel.md), [JordanModelDecomposition](JordanModelDecomposition.md), [ControllableDecomposition](ControllableDecomposition.md), [InternallyBalancedDecomposition](InternallyBalancedDecomposition.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of StateSpaceTransform](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StateSpaceStructure.java#L172)
