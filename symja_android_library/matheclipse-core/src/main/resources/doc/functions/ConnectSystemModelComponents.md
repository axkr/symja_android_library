## ConnectSystemModelComponents

```
ConnectSystemModelComponents("name", {"c1" ∈ model1, "c2" ∈ model2, ...}, {"c1.a" -> "c2.b", ...})
```

> creates a model with the components `c1, c2, ...` whose connectors are connected, and gives its [SystemModel](SystemModel.md) object. A `model` is a `SystemModel` object or the name of a model, which may be in a library such as the Modelica Standard Library. Without the `"name"` a name is generated.

```
ConnectSystemModelComponents("name", components, connections, <|"key" -> value, ...|>)
```

> uses the values for the keys `"ParameterValues"`, `"InitialValues"` and `"SimulationSettings"`. A parameter of a component is `"c1.p"`.

A connector is an input or output signal, or a physical one such as the pin of a resistor. If physical connectors are connected, their potentials are equal and their flows add up to zero.

Whether a model has a connector or a parameter isn't checked until the model is simulated.

The function is part of the `matheclipse-model` module.

### Examples

```
>> c = ConnectSystemModelComponents("Amplifier", {"src" ∈ "Modelica.Blocks.Sources.Sine", "g" ∈ "Modelica.Blocks.Math.Gain"}, {"src.y" -> "g.u"}, <|"ParameterValues" -> {"g.k" -> 3}|>)
SystemModel(Amplifier)

>> c["ModelicaString"]
model Amplifier
  Modelica.Blocks.Sources.Sine src;
  Modelica.Blocks.Math.Gain g(k = 3);
equation
  connect(src.y, g.u);
end Amplifier;
```

A capacitor is charged through a resistor:

```
>> ConnectSystemModelComponents("Charge", {"s" ∈ "Modelica.Electrical.Analog.Sources.ConstantVoltage", "r" ∈ "Modelica.Electrical.Analog.Basic.Resistor", "c" ∈ "Modelica.Electrical.Analog.Basic.Capacitor", "g" ∈ "Modelica.Electrical.Analog.Basic.Ground"}, {"s.p" -> "r.p", "r.n" -> "c.p", "c.n" -> "s.n", "s.n" -> "g.p"}, <|"ParameterValues" -> {"s.V" -> 5, "r.R" -> 2, "c.C" -> 1/2}|>)
SystemModel(Charge)

>> SystemModelSimulate("Charge", 3)[{"c.v", "r.i"}, 1.0]
{3.1606,0.919699}
```

### Related terms 
[CreateSystemModel](CreateSystemModel.md), [CreateDataSystemModel](CreateDataSystemModel.md), [SystemModel](SystemModel.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of ConnectSystemModelComponents](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/SystemModelFunctions.java#L305)
