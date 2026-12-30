## NotSucceedsSlantEqual

```
NotSucceedsSlantEqual(x, y, ...)

x ⋡ y
```

> is the infix operator `⋡`, also written `\[NotSucceedsSlantEqual]`. It has no built-in meaning, so it stays unevaluated.

`x ⋡ y ⋡ z` is the single call `NotSucceedsSlantEqual(x, y, z)`.

### Examples

```
>> FullForm(a ⋡ b ⋡ c)
NotSucceedsSlantEqual(a, b, c)

>> NotSucceedsSlantEqual(a, b)
a⋡b
```
