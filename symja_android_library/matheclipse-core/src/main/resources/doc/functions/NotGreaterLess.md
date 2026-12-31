## NotGreaterLess

```
NotGreaterLess(x, y, ...)

x ≹ y
```

> is the infix operator `≹`, also written `\[NotGreaterLess]`. It has no built-in meaning, so it stays unevaluated.

`x ≹ y ≹ z` is the single call `NotGreaterLess(x, y, z)`.

### Examples

```
>> FullForm(a ≹ b ≹ c)
NotGreaterLess(a, b, c)

>> NotGreaterLess(a, b)
a≹b
```
