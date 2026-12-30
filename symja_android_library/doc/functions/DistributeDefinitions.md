## DistributeDefinitions

```
DistributeDefinitions(s1, s2, ...)
```

> sends the definitions of the symbols `s1, s2, ...` and of all the symbols in their definitions to the parallel kernels, also to those which are launched later.

The result is the list of the symbols whose definitions were sent. The definitions belong to the session: kernels which are used by several sessions get those of the session which uses them.

### Examples

```
>> addend = 7; shift(x_) := x+addend; DistributeDefinitions(shift)
{shift,addend}
```

```
>> ParallelEvaluate(shift(1))
```

### Related terms

[ParallelEvaluate](ParallelEvaluate.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of DistributeDefinitions](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ParallelKernelFunctions.java#L501)
