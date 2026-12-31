## SyntaxInformation

```
SyntaxInformation(f)
```

> gives the syntax information assigned with `SyntaxInformation(f) = {...}`, or `{}`.

### Examples

```
>> SyntaxInformation(sinf)
{}

>> SyntaxInformation(sinf) = {"ArgumentsPattern" -> {_, _.}}; SyntaxInformation(sinf)
{ArgumentsPattern->{_,_.}}
```

### Related terms 
[Options](Options.md), [Attributes](Attributes.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of SyntaxInformation](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EvaluationControlFunctions.java#L412)
