## PrecedesEqual

```
PrecedesEqual(x, y, ...)

x ⪯ y
```

> is the infix operator `⪯`, also written `\[PrecedesEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ⪯ y ⪯ z` is the single call `PrecedesEqual(x, y, z)`.

### Examples

```
>> FullForm(a ⪯ b ⪯ c)
PrecedesEqual(a, b, c)

>> PrecedesEqual(a, b)
a⪯b
```
