## SystemsModelStateFeedbackConnect

```
SystemsModelStateFeedbackConnect(sys, con)
```

> gives the closed loop of the state-space model `sys` with the inputs `u - con(x)`, where `x` are the states of `sys`. `con` is a matrix of gains, a list of expressions in the states, or a model with the states as inputs.

```
SystemsModelStateFeedbackConnect(sys, con, "Positive")
```

> adds the outputs of `con` to the inputs.

See
* [Wikipedia - Full state feedback](https://en.wikipedia.org/wiki/Full_state_feedback)

### Examples

```
>> SystemsModelStateFeedbackConnect(StateSpaceModel({{{a}},{{b}},{{c}},{{d}}}),{{k}})
StateSpaceModel({{{a-b*k}},{{b}},{{c-d*k}},{{d}}})

>> SystemsModelStateFeedbackConnect(NonlinearStateSpaceModel({{f(x,u)},{h(x,u)}},{x},{u}),{k(x)})
NonlinearStateSpaceModel({{f(x,u-k(x))},{h(x,u-k(x))}},{x},{u})
```

### Related terms
[StateFeedbackGains](StateFeedbackGains.md), [SystemsModelFeedbackConnect](SystemsModelFeedbackConnect.md)

### Implementation status

* &#x2611; - partially implemented

### Github

* [Implementation of SystemsModelStateFeedbackConnect](https://github.com/axkr/symja_android_library/blob/master/symja_android_library/matheclipse-core/src/main/java/org/matheclipse/core/builtin/ControlDesign.java#L1281)
