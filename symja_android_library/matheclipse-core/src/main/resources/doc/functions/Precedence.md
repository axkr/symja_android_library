## Precedence

```
Precedence(symbol)
```

> gives the precedence of the operator which stands for `symbol`. An operator with a larger precedence binds more tightly.

A symbol without an operator gives the precedence of a function call, `670.0`.

See
* [Wikipedia - Order of operations](https://en.wikipedia.org/wiki/Order_of_operations)

### Examples

```
>> Precedence(Plus)
310.0

>> Precedence(Times)
400.0

>> Precedence(Power)
590.0

>> Precedence(Sin)
670.0
```

### Related terms
`Infix`, `PrecedenceForm`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Precedence](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/StringFunctions.java#L4739)
