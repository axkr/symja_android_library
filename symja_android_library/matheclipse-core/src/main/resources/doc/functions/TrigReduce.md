## TrigReduce

```
TrigReduce(expr)
```

> reduces products and powers of trigonometric functions to sums. A product such as `Sin(x)*Cos(y)` becomes a sum of functions of `x+y` and `x-y`.
 
### Examples

```
>> TrigReduce(2*Sin(x)*Cos(y))
Sin(-y+x)+Sin(y+x)
```






### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of TrigReduce](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/TrigReduce.java#L52) 
