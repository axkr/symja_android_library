## Interpreter

```
Interpreter(type)[string]
Interpreter(type)[{string1, string2, ...}]
Interpreter(type1 | type2)[string]
Interpreter({choice1, choice2, ...})[string]
```

> reads `string` as a value of the type `type`: `"Integer"`, `"Number"` (integers and decimal numbers), `"Real"`, `"Boolean"` (`true`, `false`, `yes`, `no`), `"String"`, `"Date"` and `"Expression"`. Alternatives of types try them in turn. A list of strings accepts one of these strings, written with the same case and without surrounding blanks.

An input which is not a value of the type gives `Failure("InterpretationFailure", <|"MessageTemplate" :> Interpreter::name, "MessageParameters" -> <|"Input" -> input|>, "Input" -> input, "Type" -> type|>)`. A string which is not a valid expression, and a string which is none of the choices, give a `Failure("RestrictionFailure", ...)`.

### Examples

```
>> Interpreter("Number")[{"-8", "1.5e2"}]
{-8,150.0}

>> Interpreter("Integer")["3.05"]
Failure(InterpretationFailure,<|MessageTemplate:>Interpreter::numberwhole,MessageParameters-><|Input->3.05|>,Input->3.05,Type->Integer|>)

>> Interpreter("Integer" | "Boolean")[{"yes", "17"}]
{True,17}

>> Interpreter({"red", "green"})["green"]
green
```

### Related terms 
[ToExpression](ToExpression.md), `FromDateString`, `Failure`

### Implementation status

* &#x2705; - full supported

### Github

* [Implementation of Interpreter](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/reflection/system/Interpreter.java#L28)
