## TensorDimensions

```
TensorDimensions(t)
```

> return the dimensions of the tensor `t`.
	 

### Examples

```
>> TensorDimensions({{1,2},{3,4},{a,b},{c,d}})
{4,2}
```






An `Assumptions` option may be given, as for `TensorRank`:

```
>> TensorDimensions({{1,2},{3,4}}, Assumptions->True)
{2,2}
```

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of TensorDimensions](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/TensorFunctions.java#L2108) 
