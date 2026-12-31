## DoubleLeftArrow

```
DoubleLeftArrow(x, y, ...)

x ⇐ y
```

> is the infix operator `⇐`, also written `\[DoubleLeftArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ⇐ y ⇐ z` is the single call `DoubleLeftArrow(x, y, z)`.

### Examples

```
>> FullForm(a ⇐ b ⇐ c)
DoubleLeftArrow(a, b, c)

>> DoubleLeftArrow(a, b)
a⇐b
```
