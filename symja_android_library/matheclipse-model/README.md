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
- `ModelicaComplex`: the operators for complex numbers, which are pairs of expressions.
- `Procedure`: executes the statements of a function or an algorithm with expressions as values, so a call is
  replaced by the expressions of the results.
- `NumericProcedure`: the same for numbers, by a translation into operations with machine numbers, such as for the
  properties of water. What it can't translate is left to `Procedure`.
- `MatrixFunctions`: `solve`, `inv`, `eigenValues` and other functions of `Modelica.Math.Matrices`, which the library
  calls from LAPACK.
- `ConnectionGraph`: the spanning tree of the connectors with more variables than equations need, such as the
  reference angle of an AC circuit, for `Connections.root` and similar functions.
- `RandomNumbers`: the generators of `Modelica.Math.Random` with the same numbers as in the library.
- `TableSignal`: the interpolated signal of a table component.
- `Simulation`: finds the values of the parameters, uses the equations which define a variable, finds linear
  constraints between states and the initial values, and runs `NDSolve` with a `WhenEvent` for each branch of a `when` equation.
- `ImplicitSystem`: the numeric way for equations without a solution for the derivatives in closed form. It
  differentiates the constraints between states, orders the equations, and solves the coupled ones with Newton's
  method in each step. `NDSolve` calls it as a function of the states.
- `StartValues`: guesses for the values at the start, one after the other from equations with a single unknown.
- `ClockedPartitions`: the variables which only change at the ticks of a clock, with the clocks which follow from
  `subSample`, `superSample`, `shiftSample`, `backSample` and `noClock`. `ClockOperators` are the clocked operators, and
  `ClockFunction` calculates the values of a partition at its ticks.
- `StronglyConnected`: the order of equations and the ones which have to be solved together.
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

Packages, nested classes, imports, arrays, loops, `if` equations, functions, algorithms, records, enumerations,
conditional components, `inner` and `outer`, `replaceable`, `redeclare` and `constrainedby` are read completely. A model can
use the constants of the packages around it, or of another package by its name. The modifiers of a package, such as
`redeclare package Medium = Water(k = 7)`, also change the constants which its functions and models use. Each class
of a package is a model of its own; if one is changed, only its definition is written again in the source code of
the package.

A package may extend a class which it inherits, `redeclare model extends Volume(...)`, and `Export` writes it that way.

Source code with `external` functions or the class `operator` is
loaded and written unchanged, but its contents aren't available as properties, and it can't be simulated. The
models of a package with such an element are still read. A model can't get another name if a class that uses it
has such an element.

`Import` of the file `package.mo` of a package which is stored as a folder loads all files of the folder. The
classes in them belong to the package: `Export` writes them into one file, and they are renamed, copied and deleted with it.
Nothing is loaded if one of the files can't be read, or if the session would have more than 10,000 models. The
Modelica Standard Library is loaded in about a second:

```
Import("/path/to/ModelicaStandardLibrary/Modelica/package.mo")
SystemModelSimulate("Modelica.Mechanics.Rotational.Examples.First", 1)
```

Its classes replace the ones with the same name in Symja. `Complex.mo` and `ModelicaServices/package.mo` are files of
their own.

## What can be simulated

Models of Symja, and `.mo` files which are read completely. The components are loaded models, the tables of
`CreateDataSystemModel`, or components of the library, which `SystemModels("Modelica.*")` lists:

- `Modelica.Blocks`: `Sources`, `Continuous`, `Math`, `Nonlinear`, `Logical`
- `Modelica.Electrical.Analog`: `Basic`, `Sources`, `Sensors`
- `Modelica.Mechanics.Rotational` and `Translational`: `Components`, `Sources`, `Sensors`
- `Modelica.Thermal.HeatTransfer`: `Components`, `Sources`, `Sensors`

They have no heat ports, supports and kinds of initialization (`initType`); the ones of the imported library do.

The version 4.2 has 489 examples in `Blocks`, `Clocked`, `ComplexBlocks`, `Electrical`, `Magnetic`, `Math`,
`Mechanics`, `StateGraph`, `Thermal` and `Utilities`, and 44 in `Fluid` and `Media`. 505 of them were compared with
OpenModelica. 490 of these run to the end within 90 seconds, most of them within a few seconds, among them all of
`Mechanics.MultiBody` but one: with ideal diodes and thyristors, friction which sticks, `delay`, clocks and expandable
connectors, electric machines, tanks, valves, pumps, a drum boiler, a heating system, refrigerants and moist air.

435 of the 505 examples have the same results. Most of the others differ by the tolerances of the two integrations,
where a solution is chaotic, or where the equations don't determine a value, such as the angle of a complex number
which is zero. In `CCCV_StackRC` OpenModelica 1.24 doesn't follow the table of the cell voltage, and in
`AmplifierWithOpAmpDetailed` its output voltage of the amplifier doesn't follow its own derivative.

These examples stop before the end:

- `PolyphaseRectifier`, `ThyristorBridge2mPulse_DC_Drive`, `ComparisonPullInStroke` and `ComparisonQuasiStatic` need more
  steps than `NDSolve` makes. They are very stiff. A larger tolerance, such as `Method->{"DASSL", "Tolerance"->0.000001}`, takes fewer steps.
- `IMC_InverterDrive` reaches a position of its ideal switches in which the currents of three inductors depend on each
  other. The number of the states can't change during a simulation. For the same reason `Nand` and `CascodeCircuit` of
  `Spice3` can't be simulated: the capacitances of their transistors are calculated during the simulation and are 0.
- `RevoluteConstraint` reaches angles which don't determine the rotation.
- In the quasi-static `SMPM_FieldWeakening` a value gets zero, where its absolute value has no derivative.

`LogicalSample` and `ControlledMixingUnit` of `Clocked` can't be simulated: `edge` in the conditions for the ticks of a
clock which depend on each other, and a discretized inverse model.

Others take longer, such as `CauerLowPassSC`, `LightningSegmentedTransmissionLine` and `HBridge_DC_Drive`, pipes which are divided into many segments, such as `HeatExchangerSimulation` and `BranchingDynamicPipes`, and the
batch plant with water of two phases.

Not possible are:

- the operators of an `operator record` other than `Complex`
- strings as variables, `impureRandom`, `external` functions other than the ones for tables, matrices and random
  numbers, such as reading a file

Things to know:

- If two bodies which are connected stick at the same time, the equations don't determine how they share the
  force. The values are then other ones than in other tools; the motion is the same.
- `delay(x, d)` is the value at the start as long as the time `d` isn't over. `d` may depend on the time and on
  variables; the simulation stops where it becomes negative. A delay of `0` is the value itself.
  `x` may be a truth value.
  `SystemModelLinearize` and `FindSystemModelEquilibrium` give a message for a model with a delay.
- An element of an expandable connector exists if it is connected or used in an equation. An element which
  isn't declared gets the type of the variable or connector to which it is connected. A `flow` variable can't be
  such an element. An array `s[:]` in an expandable connector has the elements which are connected.
- Flows with `semiLinear` which meet in one place don't determine the temperature there while nothing flows. If two meet,
  it is then the one upstream, as for a flow in the positive direction. If three or more meet, it is the mean value of
  what the others would bring. Other tools may keep the last value or the start value.
- The angle of the complex number 0 is 0, and so is `atan2(0, 0)`. For a negative real number it is `pi`; other tools
  may show `-pi` if the imaginary part is a rounding error.
- In a function which is computed with numbers, `<`, `<=`, `==` and the others take two values as equal which
  only differ by a rounding error.
- The size of an array, the range of a loop, the condition of a component and the one of an `if` equation whose
  branches have different numbers of equations are calculated before the simulation. The equations are made for
  the values of the parameters in them, also of the ones in `"ParameterValues"`. They are the same for all
  values of the parameters of `SystemModelParametricSimulate` and `SystemModelSimulateSensitivity`, so these
  can't be such parameters. A branch whose condition only contains parameters may use elements of an array
  which don't exist if the condition is false; the equations are then made for its value, too.
- A function is replaced by the expression of its result. If this expression gets too long, or the number of the
  steps of a `while` loop depends on variables, the function is computed for the numbers at each time. Its
  derivative is then a difference quotient, so it should be exact to more than ten digits, and the sizes of its results
  may not depend on variables. The depth of a recursion may not depend on variables. An argument may be a function,
  also with some of its own arguments, `area(function parabola(a = 3), 2)`.
- `inStream` and `actualStream` of a connector with several connections is the mixture of what flows into it.
  While nothing flows it is the mean value of the others. A connector whose flow never comes from it,
  such as the one of a sensor with `m_flow(min = 0)`, is left out. A connector with `stream` variables needs a `flow` variable.
- The properties of real media are calculated by long functions, so models with water or refrigerants take
  much more time than the ones with a liquid of constant density.
- The results which belong to equations without a closed form are solved again for each time that is asked for,
  near a point of the simulation. Between the steps they are as exact as the states are there.
- `assert` is checked if its condition is known before the simulation. Otherwise, and in a branch whose own
  condition isn't known, it is ignored. One in a function which is computed for numbers is checked at each time.
- An Integer or Boolean variable which an algorithm sets only under a condition keeps its last value. The values
  which it gets there have to be constants, or the algorithm only uses and sets Integer and Boolean variables: its
  statements are then executed whenever one of these variables changes. The statements can use the last value.
  The element `b[k]` which gets a value may depend on a variable `k`.
- `edge` and `change` may be conditions of a `when` equation, also in a list, with `or` between them, or with other
  conditions, such as `change(n) and b` or `sample(0, 1) and change(n)`. Such a condition may not be followed by
  `elsewhen`. With `or`, the other conditions have to depend on Integer and Boolean variables only. An equation `b =
  edge(u)` gives other events their time, while `b` itself is always false in the result of a simulation. A discrete
  variable whose equation contains its own last value `pre(x)`, also by way of other variables, keeps its value until
  the equation gives another one. Such a variable is checked just behind the other events at the same time.
- A subscript which changes during the simulation, `v[i]`, is a `Piecewise` expression with a branch for each element.
- The tolerance of the annotation `experiment` is the goal of the integration. The steps of a stiff system only
  reach `10^-8`; a smaller one which is given with `Method` counts for them, too.
- Values at the start which `initial equation` or `fixed = false` parameters need are searched near the start
  values. If the equations have several solutions, this may be another one than in other tools. If there is
  no solution near them, the search is repeated from other values, such as 1, -1 and 0.
  A state without a start value gets the one which gives a variable with
  `stateSelect = StateSelect.prefer` its start value.
  The values of a parameter with `fixed = false` for which there is an initial equation `p = ...` with other
  parameters and the start time are calculated directly.
- The branches of an `if` equation whose condition changes may contain loops and other `if` equations, but no
  `connect`. If the condition only contains parameters or `Connections.isRoot`, they may.
- Bodies and lines which only draw something in `Modelica.Mechanics.MultiBody` are left out.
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
- If several `when` equations act at the same time, each one uses the new values of the variables which the others set,
  and `pre(b)` is the value before all of them. `NDSolve` then gets `"Alternative" -> {group, rank, late, {s -> b(t)}}`,
  where the symbol `s` stands for the old value.
- `CreateSystemModel` writes events which set the same variable as branches of one `when` equation. If they
  have the same condition, are periodic or happen at a given time, there is another branch for the times
  at which they happen together. That two other conditions, such as `x(t)>1` and `y(t)>2`, become true at
  the same time isn't known in advance; then only the first event acts.
- A constraint between states, such as the ones of two connected inertias or of a pendulum in Cartesian
  coordinates, is found if the names of the variables in the equations show it, or if it is linear with numbers as factors. If
  the equations can't be solved for the derivatives in closed form, they are solved numerically in each step. `SystemModelSimulateSensitivity`
  and `SystemModelLinearize` give a message for such a model.
- `stateSelect` is a hint for the choice of the states in the numeric solution.
- Clocks may be periodic, `Clock(1, 10)`, `Clock(0.1)`, have an interval which changes, `Clock(n, 10)`, or
  tick at events, `Clock(x > 1, 0.1)`. A clocked variable keeps its value until the next tick.
  `sample(u, c)` is the value of `u` just before the tick. Differential equations in a clocked partition need a
  `solverMethod` such as `"ExplicitEuler"`, `"ExplicitRungeKutta4"` or `"ImplicitTrapezoid"`.
  `SystemModelSimulateSensitivity` gives a message for a model with clocks.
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
