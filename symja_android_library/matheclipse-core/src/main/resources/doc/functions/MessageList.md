## MessageList

```
MessageList(n)
```

> gives the messages generated while the input line `n` was evaluated, as a list of `HoldForm(symbol::tag)`.

### Examples

```
>> 1/0; MessageList($Line)
Power: Infinite expression 1/0 encountered.
{Power::infy}
```

### Related terms 
`$MessageList`, [Message](Message.md), [In](In.md), [Out](Out.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of MessageList](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EvaluationControlFunctions.java#L367)
