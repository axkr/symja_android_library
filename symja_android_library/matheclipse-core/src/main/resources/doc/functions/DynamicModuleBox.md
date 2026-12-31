## DynamicModuleBox

```
DynamicModuleBox({x, ...}, boxes)
```

> is the box form of a `DynamicModule` with the local variables `x, ...`.

Symja has no notebook front end, so it keeps the expression unevaluated; a front end or package which writes it refers to this built-in `System` symbol rather than creating one in its own context.
