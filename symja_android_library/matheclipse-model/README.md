# matheclipse-model

Creates, inspects, simulates, reads and writes [Modelica](https://modelica.org/) models. The module depends only
on `matheclipse-core` and has no third-party dependency. `ModelInit.init()` registers the functions;
`IOInit.init()` in `matheclipse-io` calls it.

## What exists

| Function | Purpose |
| --- | --- |
| `CreateSystemModel` | model from differential and algebraic equations with `WhenEvent`, or from a continuous-time `StateSpaceModel` or `TransferFunctionModel` |
| `CreateDataSystemModel` | signal model from samples, a time series or a function |
| `ConnectSystemModelComponents` | model from connected components |
| `SystemModel` | the model object, its properties, a changed copy |
| `SystemModels` | the loaded models |
| `SetSystemModel` | change parameters, start values, name and settings in place |
| `SystemModelSimulate` | simulate a model with `NDSolve` |
| `SystemModelSimulationData` | the result object: functions of the variables, values, events |
| `SystemModelPlot` | plot simulated variables |
| `SystemModelParametricSimulate` | simulation as a function of parameters and initial values |
| `Import`, `Export`, `ImportString`, `ExportString` | the format `"MO"` |

The classes in `org.matheclipse.model`:

- `SystemModel`: a model as Modelica text, in parts. The text is the only representation;
  `SystemModelProperties` reads expressions from it again.
- `SystemModelBuilder`, `SystemModelFactory`: models from Symja expressions. Input without a Modelica
  form throws an `ArgumentTypeException` with the reason.
- `SystemModelEditor`: a changed model.
- `SystemModelRegistry`: the models of a session. `SystemModel("name")` refers to one of them.
- `ModelicaExpressionWriter`, `ModelicaParser`: expressions to Modelica text and back, and the reader of
  `.mo` files.
- `FlatModel`: a model with its base models, components, connections and tables as one list of
  equations between Symja expressions.
- `TableSignal`: the interpolated signal of a table component.
- `Simulation`: finds the values of the parameters, uses the equations which define a variable, finds
  the initial values, and runs `NDSolve` with a `WhenEvent` for each branch of a `when` equation.
- `SimulationDataExpr`: the result object.
- `SystemModelFunctions`, `SimulationFunctions`: the evaluators.

Not translated yet: `"ExtendsModels"`, `Indexed` arrays, connector variables such as `p.v`,
functions, records, discrete-time systems, and `WhenEvent(x(t)==c, ...)`, whose direction of
crossing isn't known (write `x(t)<=c`).

Source code with nested classes, algorithms, imports, `if` and `for` equations, `partial`, `protected`,
`inner` or `extends` with modifications is loaded and written unchanged, but its contents aren't
available as properties, and it can't be simulated.

## What can be simulated

Models of Symja, and `.mo` files which are read completely. The components have to be loaded models with
signals as connectors, or the tables of `CreateDataSystemModel`. A message names what is missing:

- other blocks of the Modelica Standard Library such as `Modelica.Blocks.Math.Gain`
- physical connectors with `flow` variables
- arrays of components, arrays with more than one dimension, arrays as parameters

Things to know:

- `"Events"` counts the `when` equations. The jumps of `if` expressions and tables are found by
  `NDSolve` itself and aren't listed.
- Of the branches of one `when` equation whose conditions become true at the same time only the first one
  runs. `NDSolve` gets such branches with a third argument, `WhenEvent(cond, action, "Alternative" ->
  {group, rank})`. The property `"SystemEquations"` has one independent `WhenEvent` for each branch.
- `CreateSystemModel` writes events which set the same variable as branches of one `when` equation. If they
  have the same condition, are periodic or happen at a given time, there is another branch for the times
  at which they happen together. That two other conditions, such as `x(t)>1` and `y(t)>2`, become true at
  the same time isn't known in advance; then only the first event acts.
- A state which a constraint between states determines works only if an equation gives its value; there is
  no index reduction for hidden constraints, such as the ones of a pendulum in Cartesian coordinates.
- A table with an input makes `NDSolve` search the time at which each of its points is passed. A thousand
  points take some seconds. A table of the time has no such limit.

## Checking the generated source code

The tests of this module are small and need no Modelica compiler. The end-to-end tests are in the
repository SymjaTests: `OpenModelicaTest` compiles and simulates models
with OpenModelica in Docker and compares all variables with `SystemModelSimulate`.

By hand, for `Decay.mo` in the current directory:

```bash
docker run --rm -v "$PWD:/mo:ro" openmodelica/openmodelica:v1.24.0-minimal sh -c 'cd /tmp && echo "loadFile(\"/mo/Decay.mo\"); print(checkModel(Decay)); print(getErrorString()); simulate(Decay);" > c.mos && omc c.mos'
```

A model which refers to `Modelica.` - constants such as pi, types, connectors, data models - needs the Modelica
Standard Library: load its `Complex.mo`, `ModelicaServices/package.mo` and `Modelica/package.mo` first.

## Needed functions

These symbols exist, but have no evaluator yet.

| Group | Function | Purpose |
| --- | --- | --- |
| 1 Simulate | `SystemModelSimulateSensitivity` | simulation with sensitivities to parameters |
| | `SystemModelProgressReporting` | option for progress messages |
| 2 Analyse, design | `SystemModelLinearize` | `StateSpaceModel` at an operating point |
| | `FindSystemModelEquilibrium` | search an equilibrium |
| | `SystemModelCalibrate` | fit parameters to data |
| | `SystemModelMeasurements` | properties of a response |
| | `SystemModelUncertaintyPlot` | effect of uncertain inputs |
| | `SystemModelReliability` | lifetime distribution of a model |
| | `ConnectSystemModelController` | close the loop with a controller |
| 3 Validate | `SystemModelValidate` | check a requirement |
| | `SystemModelValidationData` | the result object of a validation |
| | `SystemModelAlways`, `SystemModelEventually`, `SystemModelUntil`, `SystemModelSustain`, `SystemModelDelay` | temporal operators of a requirement |
| 4 Low priority | `SystemModelSurrogateTrain`, `SystemModelSurrogate` | reduced models |
| | `SystemModelExamples` | browser of example models |
| | `SystemModeler` | starts an external program |

As one list:

```
ConnectSystemModelController, FindSystemModelEquilibrium, SystemModelAlways, SystemModelCalibrate, SystemModelDelay, SystemModeler, SystemModelEventually, SystemModelExamples, SystemModelLinearize, SystemModelMeasurements, SystemModelProgressReporting, SystemModelReliability, SystemModelSimulateSensitivity, SystemModelSurrogate, SystemModelSurrogateTrain, SystemModelSustain, SystemModelUncertaintyPlot, SystemModelUntil, SystemModelValidate, SystemModelValidationData
```

Symbols without an evaluator outside of this family which its functions accept, return or use:

```
AffineStateSpaceModel, BirnbaumImportance, DiscreteInputOutputModel, NetChain, NonlinearStateSpaceModel, PIDData, PIDTune, $ProgressReporting, StructuralImportance, SystemsModelControllerData, SystemsModelLabels
```
