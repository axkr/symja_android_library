## RamanujanTauZ

```
RamanujanTauZ(t)
```

> gives `Exp(I RamanujanTauTheta(t)) RamanujanTauL(6 + I t)`, which is real for real `t`.

It is computed for machine numbers.

### Examples

```
>> Chop(RamanujanTauZ(9.22237939992110252), 10^-8)
0
```

### Related terms 
[RamanujanTauL](RamanujanTauL.md), [RamanujanTauTheta](RamanujanTauTheta.md), `RiemannSiegelZ`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of RamanujanTauZ](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/LFunctions.java#L159)
