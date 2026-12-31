## CompressedData

```
CompressedData("string")
```

> gives the expression the compressed string stands for, like `Uncompress("string")`.

### Examples

```
>> CompressedData(Compress({1, x, "s"}))
{1,x,s}
```

### Related terms 
[Compress](Compress.md), [Uncompress](Uncompress.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of CompressedData](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EvaluationControlFunctions.java#L674)
