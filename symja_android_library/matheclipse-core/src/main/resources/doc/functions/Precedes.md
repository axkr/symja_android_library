## Precedes

```
Precedes(x, y, ...)

x ≺ y
```

> is the infix operator `≺`, also written `\[Precedes]`. It has no built-in meaning, so it stays unevaluated.

`x ≺ y ≺ z` is the single call `Precedes(x, y, z)`.

### Examples

```
>> FullForm(a ≺ b ≺ c)
Precedes(a, b, c)

>> Precedes(a, b)
a≺b
```
