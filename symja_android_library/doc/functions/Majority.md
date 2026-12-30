## Majority

```
Majority(e1, e2, ...)
```

> gives `True` if more than half of the `ei` are `True`.

If undetermined arguments decide the result, it stays symbolic.

See
* [Wikipedia - Majority function](https://en.wikipedia.org/wiki/Majority_function)

### Examples

```
>> Majority(True, True, False)
True

>> Majority(True, False)
False

>> Majority(p, True, False)
p

>> BooleanConvert(Majority(p, q, r))
(p&&q)||(p&&r)||(q&&r)
```

### Related terms
[And](And.md), [Or](Or.md), [Xor](Xor.md), [BooleanConvert](BooleanConvert.md), [BooleanCountingFunction](BooleanCountingFunction.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Majority](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/BooleanFunctions.java#L5723)
