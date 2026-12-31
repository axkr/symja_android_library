## EntityProperties

```
EntityProperties(type)
```

> gives the properties of an entity type as `EntityProperty` objects. `type` may also be an `Entity` or an `EntityClass` of the type. The properties are sorted by name; those of a registered `EntityStore` type include the properties only some entity has a value for.

### Examples

```
>> tools = EntityStore("tool" -> <|"Entities" -> <|"saw" -> <|"teeth" -> 24, "length" -> 50|>, "file" -> <|"teeth" -> 0|>|>, "Properties" -> <|"halfLength" -> <|"DefaultFunction" -> (EntityValue(#, "length")/2 &)|>|>, "EntityClasses" -> <|"smooth" -> <|"Entities" -> {"file"}|>|>|>);

>> EntityRegister(tools)
{tool}

>> EntityProperties("tool")
{EntityProperty(tool,halfLength),EntityProperty(tool,length),EntityProperty(tool,teeth)}

>> Take(EntityProperties("Element"), 2)
{EntityProperty(Element,AtomicMass),EntityProperty(Element,AtomicNumber)}
```

### Related terms 
[EntityStore](EntityStore.md), `EntityValue`, [EntityClassList](EntityClassList.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of EntityProperties](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EntityFunctions.java#L137)
