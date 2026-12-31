## SystemModel

```
SystemModel("name")
```

> is the loaded model with this name. The last part of a name is enough if only one model has it.

```
SystemModel("name")["property"]

or

SystemModel("name", "property")
```

> gives a property of the model.

```
SystemModel("name")[{"property", pattern}]
```

> gives the elements of a list property whose Modelica names match the string `pattern`.

```
SystemModel(model, <|"key" -> value, ...|>)
```

> creates a changed copy of the model. The keys are the ones of [SetSystemModel](SetSystemModel.md).

`"Properties"` gives the list of the properties and `"PropertyAssociation"` all of them:

* `"ModelicaString"`, `"ModelicaDisplay"` - the Modelica source code
* `"ModelName"`, `"Description"`, `"Specialization"`, `"ExtendsModels"`
* `"SystemEquations"`, `"InitialEquations"` - with the time `t`; `model["SystemEquations", s]` uses `s`
* `"SystemVariables"`, `"StateVariables"`, `"AlgebraicVariables"`, `"DiscreteVariables"`, `"InputVariables"`, `"OutputVariables"`, `"InitialValues"`
* `"ParameterNames"`, `"ParameterValues"`, `"SimulationSettings"`
* `"Components"`, `"Connections"`
* `"Balanced"` - whether there are as many equations as unknowns

A property which isn't known is `Missing("NotAvailable")`, for example the equations of a model with components, loops, algorithms or single elements of an array.

[Import](Import.md) and [ImportString](ImportString.md) load a model from Modelica source code in the format `"MO"`, and [Export](Export.md) and [ExportString](ExportString.md) write it. A file with several models gives a list of them; a package gives one model, and the models in it have names such as `"Package.Model"`. A model can use the constants of the packages around it. Functions and records are loaded as models, too; the other models can use them. The file `package.mo` of a package which is stored as a folder loads all files of the folder, and [Export](Export.md) writes them into one file; this way the Modelica Standard Library can be used. Source code with elements such as `external` functions or `stream` connectors is loaded unchanged, but it has only the properties which don't depend on its contents; the other models of a package with such an element can be used.

The function is part of the `matheclipse-model` module.

### Examples

```
>> m = CreateSystemModel("Swing", {x''(t) == -k*x(t), x(0) == 1, x'(0) == 0}, t, <|"ParameterValues" -> {k -> 4}|>)
SystemModel(Swing)

>> m["SystemEquations"]
{x'(t)==x_der(t),x_der'(t)==-k*x(t)}

>> m["Balanced"]
True

>> SystemModel(m, {"ModelName" -> "Fast", "ParameterValues" -> {k -> 100}})
SystemModel(Fast)
```

A model with connectors for a flow, and an `if` equation:

```
>> ImportString("connector Port Real level; flow Real q; end Port; model Tank Port p; Real h(start=1); equation der(h) = p.q; p.level = h; end Tank; model Pipe Port a, b; equation a.q + b.q = 0; if time < 1 then a.q = 0; else a.q = a.level - b.level; end if; end Pipe; model Tanks Tank x(h(start=2)), y; Pipe z; equation connect(x.p, z.a); connect(y.p, z.b); end Tanks;", "MO")
{SystemModel(Port),SystemModel(Tank),SystemModel(Pipe),SystemModel(Tanks)}

>> SystemModelSimulate("Tanks", 3)[{"x.h", "y.h"}, {0.5, 2.0}]
{{2.0,1.56767},{1.0,1.43233}}
```

A model in which another component may be chosen:

```
>> ImportString("package Drain model Linear Real h; Real q = h; end Linear; model Root Real h; Real q = sqrt(h); end Root; model Tank replaceable Linear law; Real h(start = 1, fixed = true); equation law.h = h; der(h) = -law.q; end Tank; model Tank2 extends Tank(redeclare Root law); end Tank2; end Drain;", "MO")
SystemModel(Drain)

>> {SystemModelSimulate("Drain.Tank", 1)["h", 1], SystemModelSimulate("Drain.Tank2", 1)["h", 1]}
{0.367879,0.25}
```

### Related terms 
[CreateSystemModel](CreateSystemModel.md), [SetSystemModel](SetSystemModel.md), [SystemModels](SystemModels.md), [SystemModelSimulate](SystemModelSimulate.md), [Import](Import.md), [Export](Export.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SystemModel](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/SystemModelFunctions.java#L359)
