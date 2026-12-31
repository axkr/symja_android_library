## EntityClassList

```
EntityClassList(type)
```

> gives the entity classes of a type of a registered `EntityStore`.

### Examples

```
>> tools = EntityStore("tool" -> <|"Entities" -> <|"saw" -> <|"teeth" -> 24, "length" -> 50|>, "file" -> <|"teeth" -> 0|>|>, "Properties" -> <|"halfLength" -> <|"DefaultFunction" -> (EntityValue(#, "length")/2 &)|>|>, "EntityClasses" -> <|"smooth" -> <|"Entities" -> {"file"}|>|>|>);

>> EntityRegister(tools)
{tool}

>> EntityClassList("tool")
{EntityClass(tool,smooth)}

>> EntityList(EntityClass("tool", "smooth"))
{Entity(tool,file)}
```

### Related terms 
[EntityStore](EntityStore.md), `EntityList`, [EntityProperties](EntityProperties.md)

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of EntityClassList](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/EntityFunctions.java#L88)
