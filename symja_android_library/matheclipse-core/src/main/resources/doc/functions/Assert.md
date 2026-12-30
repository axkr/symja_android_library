## Assert

```
Assert(test)
```

> prints the message `Assert::asrtf` if assertions are switched on with `On(Assert)` and `test` does not evaluate to `True`.

```
Assert(test, tag)
```

> is an assertion with a tag.

Assertions are off by default; then the assertion stays unevaluated. `Off(Assert)` switches them off again. With assertions on `Assert` returns `Null`.

### Examples

```
>> On(Assert); Assert(7 < 3); Off(Assert)
Assert: Assertion 7<3 failed.

>> Assert(Print(xyz))
Assert(Print(xyz))
```

### Related terms 
[ConfirmAssert](ConfirmAssert.md), [On](On.md), [Off](Off.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Assert](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EvaluationControlFunctions.java#L101)
