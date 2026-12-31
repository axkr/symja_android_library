## Proportional

```
Proportional(x, y, ...)

x ∝ y
```

> is the infix operator `∝`, also written `\[Proportional]`. It has no built-in meaning, so it stays unevaluated.

`x ∝ y ∝ z` is the single call `Proportional(x, y, z)`.

### Examples

```
>> FullForm(a ∝ b ∝ c)
Proportional(a, b, c)

>> Proportional(a, b)
a∝b
```
