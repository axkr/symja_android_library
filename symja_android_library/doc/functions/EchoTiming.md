## EchoTiming

```
EchoTiming(expr)
```

> prints the time in seconds which the evaluation of `expr` takes and returns the result.

```
EchoTiming(expr, label)
```

> prints `label` in front of the time.

The option `Method` is a function which gives `{time, result}`, `AbsoluteTiming` by default.

### Examples

```
>> EchoTiming(3+4)
7
```

### Related terms

[Echo](Echo.md), [EchoFunction](EchoFunction.md), [AbsoluteTiming](AbsoluteTiming.md), [Timing](Timing.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of EchoTiming](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/IOFunctions.java#L159)
