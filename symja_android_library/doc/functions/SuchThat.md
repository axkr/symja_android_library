## SuchThat

```
SuchThat(x, y, ...)

x ∍ y
```

> is the infix operator `∍`, also written `\[SuchThat]`. It has no built-in meaning, so it stays unevaluated.

`x ∍ y ∍ z` groups to the right: `SuchThat(x, SuchThat(y, z))`.

### Examples

```
>> FullForm(a ∍ b ∍ c)
SuchThat(a, SuchThat(b, c))

>> SuchThat(a, b)
a∍b
```
