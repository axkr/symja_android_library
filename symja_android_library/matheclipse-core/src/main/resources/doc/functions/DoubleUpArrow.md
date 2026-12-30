## DoubleUpArrow

```
DoubleUpArrow(x, y, ...)

x ⇑ y
```

> is the infix operator `⇑`, also written `\[DoubleUpArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ⇑ y ⇑ z` is the single call `DoubleUpArrow(x, y, z)`.

### Examples

```
>> FullForm(a ⇑ b ⇑ c)
DoubleUpArrow(a, b, c)

>> DoubleUpArrow(a, b)
a⇑b
```
