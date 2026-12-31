## DoubleUpDownArrow

```
DoubleUpDownArrow(x, y, ...)

x ⇕ y
```

> is the infix operator `⇕`, also written `\[DoubleUpDownArrow]`. It has no built-in meaning, so it stays unevaluated.

`x ⇕ y ⇕ z` is the single call `DoubleUpDownArrow(x, y, z)`.

### Examples

```
>> FullForm(a ⇕ b ⇕ c)
DoubleUpDownArrow(a, b, c)

>> DoubleUpDownArrow(a, b)
a⇕b
```
