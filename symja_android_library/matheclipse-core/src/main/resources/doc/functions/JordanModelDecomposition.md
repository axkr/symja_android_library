## JordanModelDecomposition

```
JordanModelDecomposition(sys)
```

> gives the list `{p, jsys}` with the state-space model `jsys` for the states `z` with `x == p.z`, whose matrix `Inverse(p).a.p` is the Jordan normal form of `a`.

See
* [Wikipedia - Jordan normal form](https://en.wikipedia.org/wiki/Jordan_normal_form)

### Examples

```
>> JordanModelDecomposition(StateSpaceModel({{{0,1},{-2,-3}},{{0},{1}},{{1,0}},{{0}}}))
{{{-1,-1},{2,1}},StateSpaceModel({{{-2,0},{0,-1}},{{1},{-1}},{{-1,-1}},{{0}}})}
```

### Related terms
[JordanDecomposition](JordanDecomposition.md), [StateSpaceTransform](StateSpaceTransform.md), [ControllableDecomposition](ControllableDecomposition.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of JordanModelDecomposition](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StateSpaceStructure.java#L739)
