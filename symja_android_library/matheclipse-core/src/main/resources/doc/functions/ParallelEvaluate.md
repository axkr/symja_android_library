## ParallelEvaluate

```
ParallelEvaluate(expr)
```

> evaluates `expr` on all parallel kernels and gives the list of the results.

```
ParallelEvaluate(expr, kernels)
```

> evaluates `expr` on the given kernels. A single kernel, which is not in a list, gives its result itself.

```
ParallelEvaluate(expr, kernels, h)
```

> gives `h(result1, result2, ...)`.

The kernels are the ones which `LaunchKernels` has launched. If there is none, `symjascript` starts some; an interpreter which is embedded in another program can't start kernels and gives `{}`. Inside a parallel kernel `ParallelEvaluate` starts no other kernels, but evaluates `expr` itself, unless `LaunchKernels` was called there. An evaluation which is stopped by a time limit is stopped on the kernels, too. The variables of a kernel keep their values between the calls.

### Examples

```
>> LaunchKernels(2)
```

```
>> a = 5; ParallelEvaluate(a + 1)
{6,6}
```

### Related terms

[DistributeDefinitions](DistributeDefinitions.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of ParallelEvaluate](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ParallelKernelFunctions.java#L413)
