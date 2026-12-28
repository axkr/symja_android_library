# matheclipse-model

Creates, inspects, simulates, reads and writes [Modelica](https://modelica.org/) models. The module depends only
on `matheclipse-core` and has no third-party dependency. `ModelInit.init()` registers the functions;
`IOInit.init()` in `matheclipse-io` calls it.

## What exists

| Function | Purpose |
| --- | --- |
| `CreateSystemModel` | model from differential and algebraic equations with `WhenEvent`, or from a continuous-time `StateSpaceModel`, `TransferFunctionModel`, `NonlinearStateSpaceModel` or `AffineStateSpaceModel` |
| `CreateDataSystemModel` | signal model from samples, a time series or a function |
| `ConnectSystemModelComponents` | model from connected components |
| `SystemModel` | the model object, its properties, a changed copy |
| `SystemModels` | the loaded models |
| `SetSystemModel` | change parameters, start values, name and settings in place |
| `SystemModelSimulate` | simulate a model with `NDSolve` |
| `SystemModelSimulationData` | the result object: functions of the variables, values, events |
| `SystemModelPlot` | plot simulated variables |
| `SystemModelParametricSimulate` | simulation as a function of parameters and initial values |
| `SystemModelSimulateSensitivity` | simulation with the derivatives with respect to parameters |
| `FindSystemModelEquilibrium` | values at which the states don't change |
| `SystemModelLinearize` | `StateSpaceModel` at an operating point |
| `SystemModelMeasurements` | rise time, overshoot and other properties of a step response |
| `SystemModelValidate`, `SystemModelValidationData` | check a requirement for uncertain values, and the result object |
| `SystemModelAlways`, `SystemModelEventually`, `SystemModelSustain`, `SystemModelDelay`, `SystemModelUntil` | statements about the time in a requirement |
| `SystemModelCalibrate` | fit parameters to data, with constraints and statistics |
| `SystemModelUncertaintyPlot` | the spread of the outputs for uncertain values and random inputs |
| `SystemModelSurrogateTrain`, `SystemModelSurrogate` | fast approximation of a model for ranges of its parameters |
| `ConnectSystemModelController` | close the loop with a controller |
| `SystemModelReliability` | distribution of the lifetime of a model or its components |
| `SystemModelExamples` | small example models |
| `SystemModelProgressReporting` | accepted as an option, without an effect |
| `Import`, `Export`, `ImportString`, `ExportString` | the format `"MO"` |

Functions of `matheclipse-core` which work together with the ones above:

| Function | Purpose |
| --- | --- |
| `NonlinearStateSpaceModel`, `AffineStateSpaceModel` | systems with nonlinear equations; `StateSpaceModel(...)` is the linear approximation, `OutputResponse` the response |
| `PIDTune`, `PIDData` | a P, PI, PD or PID controller by a tuning rule, for `ConnectSystemModelController` |
| `SystemsModelControllerData` | the parts of a controller |
| `BirnbaumImportance`, `StructuralImportance` | the influence of each component on a lifetime such as the one of `SystemModelReliability` |

The classes in `org.matheclipse.model`:

- `SystemModel`: a model as Modelica text, in parts. The text is the only representation;
  `SystemModelProperties` reads expressions from it again.
- `SystemModelBuilder`, `SystemModelFactory`: models from Symja expressions. Input without a Modelica
  form throws an `ArgumentTypeException` with the reason.
- `SystemModelEditor`: a changed model.
- `SystemModelRegistry`: the models of a session. `SystemModel("name")` refers to one of them. It also finds the
  type or the constant which a name in a model means.
- `ModelMove`: another full name for a model or a copy of it, with the classes inside of it. Names in the source
  code which would mean something else afterwards are changed.
- `ModelicaExpressionWriter`, `ModelicaParser`: expressions to Modelica text and back, and the reader of
  `.mo` files.
- `LibraryModels`: the most used components of the Modelica Standard Library, written for this module with the
  names of the library and reduced to their equations. A loaded model with the same name is preferred.
- `FlatModel`: a model with its base models, components, connections and tables as one list of
  equations between Symja expressions. Connected potentials are one variable; for each set of connected flows
  there is an equation that their sum is zero. Each element of an array is a variable of its own, and loops are
  written out.
- `ModelicaArrays`: the operators and functions for arrays, which are lists of expressions.
- `Procedure`: executes the statements of a function or an algorithm with expressions as values, so a call is
  replaced by the expressions of the results.
- `TableSignal`: the interpolated signal of a table component.
- `Simulation`: finds the values of the parameters, uses the equations which define a variable, finds linear
  constraints between states and the initial values, and runs `NDSolve` with a `WhenEvent` for each branch of a `when` equation.
- `SimulationDataExpr`: the result object.
- `Partial`: partial derivatives of an expression with branches such as `If`, `Abs` and `Max`.
- `LocalModel`: a model near an operating point: Newton's method for an equilibrium, and the matrices of the
  linear model.
- `SensitivitySimulation`: integrates the variational equations together with the model. At an event the
  derivatives jump by the change of the variables and of the time of the event. The rates of the states
  are expressed by the variables first; what can't be solved for is a further variable.
- `Measurements`: properties of a step response.
- `TruthSignal`: the times at which a statement becomes true and false, or is so at an instant only.
- `Sampling`: the simulations with samples of uncertain values and random inputs.
- `Validation`, `ValidationDataExpr`: the check of a requirement in these simulations, and the result object.
- `UncertaintyPlot`: quantiles and other functions of the values of these simulations at each time.
- `Calibration`: the Levenberg-Marquardt method with bounds; an augmented Lagrange function for other
  constraints; the statistics of a nonlinear fit.
- `Surrogate`, `SurrogateDataExpr`: at each time a polynomial of the parameters, whose degree is chosen by
  simulations which the fit doesn't use, and the result object. The times are chosen so that the outputs
  can be interpolated.
- `Controller`: the closed loop as a model with the components `plant`, `controller` and `feedforward`.
- `Reliability`: the lifetime in the annotation `__Symja(...)`. The text may come from a file, so it is
  evaluated only if it contains nothing but distributions, numbers and conditions.
- `ExampleModels`: the source code of the examples.
- `SystemModelFunctions`, `SimulationFunctions`, `AnalysisFunctions`, `DesignFunctions`: the evaluators.

Not translated by `CreateSystemModel` yet: `"ExtendsModels"`, `Indexed` arrays, connector variables such as
`p.v`, functions, records, discrete-time systems, and `WhenEvent(x(t)==c, ...)`, whose direction of
crossing isn't known (write `x(t)<=c`).

Packages, nested classes, imports of names, arrays, loops, `if` equations, functions, algorithms, records,
conditional components, `inner` and `outer` are read completely. Imported names are replaced by the full ones. A model can
use the constants of the packages around it, or of another package by its name. Each class
of a package is a model of its own; if one is changed, only its definition is written again in the source code of
the package.

Source code with imports with `.*`, `replaceable`, `redeclare`, `external` functions or `stream` connectors is
loaded and written unchanged, but its contents aren't available as properties, and it can't be simulated. The
models of a package with such an element are still read. A model can't get another name if a class that uses it
has such an element.

## What can be simulated

Models of Symja, and `.mo` files which are read completely. The components are loaded models, the tables of
`CreateDataSystemModel`, or components of the library, which `SystemModels("Modelica.*")` lists:

- `Modelica.Blocks`: `Sources`, `Continuous`, `Math`, `Nonlinear`, `Logical`
- `Modelica.Electrical.Analog`: `Basic`, `Sources`, `Sensors`
- `Modelica.Mechanics.Rotational` and `Translational`: `Components`, `Sources`, `Sensors`
- `Modelica.Thermal.HeatTransfer`: `Components`, `Sources`, `Sensors`

They have no heat ports, supports and kinds of initialization (`initType`). A message names what is missing:

- other components of the Modelica Standard Library
- enumerations, `delay`, strings as variables

Things to know:

- The size of an array, the range of a loop, the condition of a component and the one of an `if` equation whose
  branches have different numbers of equations are calculated before the simulation. The equations are made for
  the values of the parameters in them, also of the ones in `"ParameterValues"`. They are the same for all
  values of the parameters of `SystemModelParametricSimulate` and `SystemModelSimulateSensitivity`, so these
  can't be such parameters. A branch whose condition only contains parameters may use elements of an array
  which don't exist if the condition is false; the equations are then made for its value, too.
- A function is replaced by the expression of its result. The number of the steps of a `while` loop and the
  depth of a recursion may not depend on variables, and neither may a `return` or `break`.
  A function which searches the largest of many variables with an `if` in a loop gets too long an expression;
  `max(v)` has no such limit.
- `assert` is checked if its condition is known before the simulation. Otherwise, and in a branch whose own
  condition isn't known, it is ignored.
- An Integer or Boolean variable which an algorithm sets only under a condition keeps its last value. The values
  which it gets there have to be constants. The statements can use the last value.
- `edge` and `change` may be conditions of a `when` equation, also in a list or with `or` between them, but not
  with other conditions. `pre`, `edge` and `change` aren't possible in the equations outside of events.
  A jump of an Integer which isn't set by an event isn't seen by `change` if it is a multiple of 65536.
- The branches of an `if` equation whose condition changes may contain loops and other `if` equations, but no
  `connect`.
- The values of a whole array of parameters are given as a list, `"p" -> {3, 4}`. A list of such lists gives a
  list of simulations.
- `size(a, 2)` of an argument `a` of a function without rows isn't known.
- `"SystemEquations"` and `"Balanced"` aren't available for a model with loops or algorithms, the equations
  also if they contain single elements of an array, and `"Connections"`
  isn't if there are some in loops or branches.
- An array has at most 100,000 elements.

- `"Events"` counts the `when` equations. The jumps of `if` expressions and tables are found by
  `NDSolve` itself and aren't listed.
- Of the branches of one `when` equation whose conditions become true at the same time only the first one
  runs. `NDSolve` gets such branches with a third argument, `WhenEvent(cond, action, "Alternative" ->
  {group, rank})`. The property `"SystemEquations"` has one independent `WhenEvent` for each branch.
- `CreateSystemModel` writes events which set the same variable as branches of one `when` equation. If they
  have the same condition, are periodic or happen at a given time, there is another branch for the times
  at which they happen together. That two other conditions, such as `x(t)>1` and `y(t)>2`, become true at
  the same time isn't known in advance; then only the first event acts.
- A constraint between states, such as the ones of two connected inertias, is found if it is linear with numbers
  as factors, also if it is hidden in several equations. There is no index reduction for nonlinear constraints,
  such as the ones of a pendulum in Cartesian coordinates.
- A circuit without a `Ground` has infinitely many solutions; the message names variables which aren't determined.
- A table with an input makes `NDSolve` search the time at which each of its points is passed. A thousand
  points take some seconds. A table of the time has no such limit.

- If two events happen at the same time only for the given values of the parameters, the variables have no
  derivative with respect to them. `SystemModelSimulateSensitivity` then gives the one for the order in which
  the events are found.
- A state which slides along the switch of an `If` can be simulated, but `SystemModelSimulateSensitivity` gives
  a message for it, and for `Floor` and similar functions of a state or parameter.
- Units aren't supported.
- `SystemModelCalibrate` finds a local minimum near the start values. `"ExtendModel"`, other norms than the
  Euclidean one and the `"LASSO"` regularization aren't supported.
- A surrogate is made of polynomials and not of a neural network, so it has no property `"Net"`. It doesn't
  extrapolate, and it needs outputs which depend smoothly on the parameters.
- The keys `"Reliability"` and `"ComponentReliability"` of `SetSystemModel` are an extension of Symja.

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

## Not implemented

`SystemModeler` starts an external program and has no evaluator.

Two symbols of related functions have no evaluator: `DiscreteInputOutputModel`, which only a model predictive
controller needs, and `NetChain`, because Symja has no neural networks. `SystemsModelLabels` is the name of an
option.

Names without a built-in symbol. As options they are recognized by their name:

```
CalibratedSystemModel, DiscreteLQRegulatorGains, EstimatorRegulator, FitRegularization, LQGRegulator, LQRegulatorGains, ModelPredictiveController, NormFunction, StateFeedbackGains, ValidationSet, VarianceEstimatorFunction
```
