## TabularRow

```
TabularRow(<|key1 -> v1, key2 -> v2, ...|>)
```

> is one row of a `Tabular`, as `table[[i]]` gives it. `Normal` gives the association.

`TabularRow` has no evaluation of its own.

### Examples

```
>> Normal(Tabular({{4, "p"}, {5, "q"}}, {"n", "s"})[[2]])
<|n->5,s->q|>
```

### Related terms 
[Tabular](Tabular.md), [TabularColumn](TabularColumn.md)
