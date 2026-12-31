## StateSpaceModel

```
StateSpaceModel({a, b, c, d})
StateSpaceModel({a, b, c})
StateSpaceModel({a, b})
StateSpaceModel({a, b, c, d, e})
StateSpaceModel(tfm)
```

> represents the linear system `x' = a.x + b.u`, `y = c.x + d.u` with `n` states, `m` inputs and `p` outputs: `a` is `n x n`, `b` `n x m`, `c` `p x n` and `d` `p x m`. Without `d` the direct term is zero; without `c` the states are the outputs. With `e` it is the descriptor system `e.x' = a.x + b.u`. The model stays as written.

> `StateSpaceModel(tfm)` gives a realization of a transfer-function model. Each column is written over the monic least common denominator of its elements as a polynomial part plus a strictly proper part; the strictly proper parts share a controllable companion block. A column with a polynomial part of degree `k >= 1` gets a nilpotent descriptor block of `k + 1` states, otherwise its constants are the direct term. A model without states is `StateSpaceModel({{}, {}, {}, d})`. The delay `tau` of an element becomes the factor `SystemsModelDelay(tau)` in `c`. The option `SamplingPeriod` marks a discrete-time model.

### Examples

```
>> StateSpaceModel(TransferFunctionModel((s+3)/(s^2+5*s+6), s))
StateSpaceModel({{{0,1},{-6,-5}},{{0},{1}},{{3,1}},{{0}}})

>> StateSpaceModel(TransferFunctionModel((2*s^2+1)/(s^2+5*s+6), s))
StateSpaceModel({{{0,1},{-6,-5}},{{0},{1}},{{-11,-10}},{{2}}})

>> StateSpaceModel(TransferFunctionModel(s^2/(s+1), s))
StateSpaceModel({{{-1,0,0},{0,1,0},{0,0,1}},{{1},{0},{1}},{{1,-1,1}},{{0}},{{1,0,0},{0,0,1},{0,0,0}}})

>> StateSpaceModel(TransferFunctionModel(5, s))
StateSpaceModel({{},{},{},{{5}}})
```

### Related terms
`TransferFunctionModel`, [ControllabilityMatrix](ControllabilityMatrix.md), [ObservabilityMatrix](ObservabilityMatrix.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of StateSpaceModel](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ControlSystems.java#L806)
