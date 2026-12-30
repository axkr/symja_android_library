## NotTildeEqual

```
NotTildeEqual(x, y, ...)

x ≄ y
```

> is the infix operator `≄`, also written `\[NotTildeEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ≄ y ≄ z` is the single call `NotTildeEqual(x, y, z)`.

### Examples

```
>> FullForm(a ≄ b ≄ c)
NotTildeEqual(a, b, c)

>> NotTildeEqual(a, b)
a≄b
```
