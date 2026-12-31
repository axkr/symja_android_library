## NotGreaterEqual

```
NotGreaterEqual(x, y, ...)

x ≱ y
```

> is the infix operator `≱`, also written `\[NotGreaterEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ≱ y ≱ z` is the single call `NotGreaterEqual(x, y, z)`.

### Examples

```
>> FullForm(a ≱ b ≱ c)
NotGreaterEqual(a, b, c)

>> NotGreaterEqual(a, b)
a≱b
```
