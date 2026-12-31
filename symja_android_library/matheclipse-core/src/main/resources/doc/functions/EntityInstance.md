## EntityInstance

```
EntityInstance(entity, amount)
```

> represents an amount of `entity`, for example `Quantity(2, "Kilograms")` of it.

```
EntityInstance(entity, {qualifier1 -> value1, ...})
```

> represents `entity` with the given qualifiers.

`EntityInstance` stays as it is; its arguments aren't checked. `EntityProperties` and `EntityClassList` take the type of its entity. `EntityValue` answers for a list of qualifier rules as for the entity itself, and so for an amount, a `Quantity`, where a data function such as `ElementData` answers for the type; for an amount of an entity of a registered `EntityStore` it stays unevaluated. For any other qualifier every property is `Missing("UnknownEntityInstanceQualifier", qualifier)`. `EntityInstance(entity, qualifier)[property]` is `EntityValue(EntityInstance(entity, qualifier), property)`.

### Examples

```
>> EntityInstance(Entity("tool", "nail"), Quantity(3, "Kilograms"))
EntityInstance(Entity(tool,nail),Quantity(3,"Kilograms"))

>> EntityValue(EntityInstance(Entity("Element", "Copper"), Quantity(3, "Grams")), "AtomicNumber")
29
```

### Related terms
`Entity`, [EntityProperties](EntityProperties.md), [EntityStore](EntityStore.md), `EntityValue`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of EntityInstance](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EntityFunctions.java#L116)
