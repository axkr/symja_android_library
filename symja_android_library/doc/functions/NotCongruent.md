## NotCongruent

```
NotCongruent(x, y, ...)

x ≢ y
```

> is the infix operator `≢`, also written `\[NotCongruent]`. It has no built-in meaning, so it stays unevaluated.

`x ≢ y ≢ z` is the single call `NotCongruent(x, y, z)`.

### Examples

```
>> FullForm(a ≢ b ≢ c)
NotCongruent(a, b, c)

>> NotCongruent(a, b)
a≢b
```
