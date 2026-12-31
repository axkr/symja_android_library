## Equilibrium

```
Equilibrium(x, y, ...)

x ⇌ y
```

> is the infix operator `⇌`, also written `\[Equilibrium]`. It has no built-in meaning, so it stays unevaluated.

`x ⇌ y ⇌ z` is the single call `Equilibrium(x, y, z)`.

### Examples

```
>> FullForm(a ⇌ b ⇌ c)
Equilibrium(a, b, c)

>> Equilibrium(a, b)
a⇌b
```
