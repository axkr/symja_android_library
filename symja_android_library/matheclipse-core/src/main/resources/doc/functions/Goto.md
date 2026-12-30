## Goto

```
Goto(tag)
```

> continues the evaluation after `Label(tag)` in an enclosing `CompoundExpression`.

Without a matching label `Goto(tag)` prints `Goto::nolabel` and returns `Hold(Goto(tag))`.

### Examples

```
>> Module({k = 0}, Label(top); k++; If(k < 4, Goto(top)); k)
4
```

### Related terms 
[Label](Label.md), [CompoundExpression](CompoundExpression.md), [Return](Return.md), [Throw](Throw.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Goto](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EvaluationControlFunctions.java#L183)
