## SystemModelReliability

```
SystemModelReliability(model)
```

> gives the distribution of the lifetime of a model, or `Missing("NotAvailable")` if it has none.

```
SystemModelReliability(model, "Components")
```

> gives the names of the components which have a distribution of the lifetime.

```
SystemModelReliability(model, "ComponentRules")
```

> gives rules for these components and their distributions.

[SetSystemModel](SetSystemModel.md) sets the lifetime with the keys

* `"Reliability"` - a distribution, or a condition such as `"a" && ("b" || "c")` which tells the components that have to work. `None` removes it.
* `"ComponentReliability"` - rules with other distributions, not conditions, for some of the components. Without one a component has the distribution of its own model.

These keys are an extension of Symja. A `.mo` file stores the values in the annotation `__Symja(...)`, which other programs ignore.

The function is part of the `matheclipse-model` module.

### Examples

```
>> CreateSystemModel("Pump", {p'(t) == 1}, t); SetSystemModel("Pump", {"Reliability" -> ExponentialDistribution(1/2)});

>> ConnectSystemModelComponents("Station", {"p1" \[Element] "Pump", "p2" \[Element] "Pump"}, {});

>> SetSystemModel("Station", {"Reliability" -> "p1" || "p2"});

>> Mean(SystemModelReliability("Station"))
3
```

### Related terms 
[SetSystemModel](SetSystemModel.md), [ConnectSystemModelComponents](ConnectSystemModelComponents.md), [ReliabilityDistribution](ReliabilityDistribution.md), [FailureDistribution](FailureDistribution.md), [BirnbaumImportance](BirnbaumImportance.md), [StructuralImportance](StructuralImportance.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SystemModelReliability](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-model/src/main/java/org/matheclipse/model/DesignFunctions.java#L172)
