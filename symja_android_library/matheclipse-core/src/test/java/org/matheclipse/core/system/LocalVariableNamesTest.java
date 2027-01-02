package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;

/**
 * Results with the names of local variables, like <code>x$1</code>. The counter of these names is
 * shared by the JVM, and {@link EvalEngine#resetModuleCounter4JUnit()} sets it back.
 */
@Isolated("expects names with a counter of the JVM")
public class LocalVariableNamesTest extends ExprEvaluatorTestCase {

  @Test
  public void testFunction() {
    EvalEngine.resetModuleCounter4JUnit();

    // check("(p + #) & /. p -> q", //
    // "q+#1&");
    // check("fufufu=Function({x},Function({y},Function({z},x+y+z)))", //
    // "Function({x},Function({y},Function({z},x+y+z)))");

    // message: Parameter specification f(x) in Function(f(x),g(a)) should be a symbol or a list of
    // symbols.
    check("Function(f(x), g(a))", //
        "Function(f(x),g(a))");

    // Function: Function called with 4 arguments; between 1 and 3 arguments are expected.
    check("Function(a,b,c,d)", //
        "Function(a,b,c,d)");
    check("g = (#1 + #2) &[3,4]", //
        "7");

    check("(4*# + (2*# &)[a] &)[b]", //
        "2*a+4*b");
    check("fufufu=Function({x},Function({y},Function({z},x+y+z)))", //
        "Function({x},Function({y},Function({z},x+y+z)))");
    check("fufufu(a)", //
        "Function({y$1},Function({z$1},a+y$1+z$1))");
    check("fufufu(y)", //
        "Function({y$2},Function({z$2},y+y$2+z$2))");
    check("fufufu(y)[z]", //
        "Function({z$3$4},y+z+z$3$4)");
    check("fufufu(y)[x][z]", //
        "x+y+z");

    check("Function({x, y}, x^2 + y^3)[a, b]", //
        "a^2+b^3");
    check("f(x, ##, y, ##) &(a, b, c, d)", //
        "f(x,a,b,c,d,y,a,b,c,d)");
    check("f(x, ##2, y, ##3) &(a, b, c, d)", //
        "f(x,b,c,d,y,c,d)");
    check("If(# > 5, #, False) &(2)", //
        "False");
    check("{##} &(a, b, c)", //
        "{a,b,c}");
    check("{##2} &(a, b, c)", //
        "{b,c}");
    check("Table(a(i0, j), ##) & @@ {{i0, 3}, {j, 2}}", //
        "{{a(1,1),a(1,2)},{a(2,1),a(2,2)},{a(3,1),a(3,2)}}");
    check("Map(Function(-#),-z+w)", //
        "-w+z");
    check("f(#1) &(x, y, z)", //
        "f(x)");
    check("17 & /@ {1, 2, 3}", //
        "{17,17,17}");
    check("(p + #) & /. p -> q", //
        "q+#1&");
    check("FullForm(x -> y &)", //
        "Function(Rule(x, y))");
    check("FullForm(x -> (y &))", //
        "Rule(x, Function(y))");
    check("FullForm(Mod(#, 5) == 1 &)", //
        "Function(Equal(Mod(Slot(1), 5), 1))");
    check("FullForm(a == b && c == d &)", //
        "Function(And(Equal(a, b), Equal(c, d)))");
    check("FullForm(Mod(#, 3) == 1 && Mod(#, 5) == 1 &)", //
        "Function(And(Equal(Mod(Slot(1), 3), 1), Equal(Mod(Slot(1), 5), 1)))");

    check("({#1,Plus(##2)}&) @@@(Range/@Range(2,3))", //
        "{{1,2},{1,5}}");
    check("(#[[1]]+#[[2]]&) /@{{1,2},{3,4,5},{6,7}}", //
        "{3,7,13}");
    check("((#+##&) @@#&) /@{{1,2},{2,2,2},{3,4}}", //
        "{4,8,10}");

    check("Function({x,y},x y)[2,3]", //
        "6");
    check("Function(x,2 x)[5]", //
        "10");
    check("(Function@@{{x},x==2})[2]", //
        "True");

    // new lambda operator |->
    check("Array(x |-> 1+x^2, 10)", //
        "{2,5,10,17,26,37,50,65,82,101}");
    check("(x |-> {#1, x}) /@ #2 &[n0, {n1, n2, n3, n4, n5}]", //
        "{{n0,n1},{n0,n2},{n0,n3},{n0,n4},{n0,n5}}");

    check("Array(x \\[Function] 1+x^2, 10)", //
        "{2,5,10,17,26,37,50,65,82,101}");
    check("(x \\[Function] {#1, x}) /@ #2 &[n0, {n1, n2, n3, n4, n5}]", //
        "{{n0,n1},{n0,n2},{n0,n3},{n0,n4},{n0,n5}}");

    check("h := Function({x}, Hold(1+x))", //
        "");
    check("h(1 + 1)", //
        "Hold(1+2)");

    check("h := Function({x}, Hold(1+x), HoldAll)", //
        "");
    check("h(1 + 1)", //
        "Hold(1+(1+1))");
    check("Function({u}, gg(u), Listable)[{a, b, c}]", //
        "{gg(a),gg(b),gg(c)}");
    check("Function({u}, gg(u))[{a, b, c}]", //
        "gg({a,b,c})");
  }

  @Test
  public void testJavaForm() {
    EvalEngine.resetModuleCounter4JUnit();
    check("JavaForm(Sqrt(x), Complex)", //
        "(x).sqrt()");
    // the option form selects the complex code as well
    check("JavaForm(Sqrt(x), Complex->True)", //
        "(x).sqrt()");
    check("JavaForm(1/(x+y), Complex->True)", //
        "(x.add(y)).reciprocal()");
    check("JavaForm(1/(x+y), Complex)", //
        "(x.add(y)).reciprocal()");
    check("JavaForm(1/Sqrt(x), Complex)", //
        "(x).reciprocal().sqrt()");
    check("JavaForm(x^(-1/2), Complex)", //
        "(x).reciprocal().sqrt()");

    // check("JavaForm((x+1)^2+(x+1)^3+x*y*10*I, Complex)", //
    // "Complex f1(Complex x, Complex y) {\n" //
    // + "Complex v1 = Complex.valueOf(1.0).add(x);\n"
    // + "return
    // (v1).pow(Complex.valueOf(2.0)).add((v1).pow(Complex.valueOf(3.0)).add(Complex.valueOf(0.0,
    // 10.0).multiply(x.multiply(y))));\n"
    // + "}\n" + "");
    // check("JavaForm((x+1)^2+(x+1)^3, Float)", //
    // "double f2(double x) {\n" //
    // + "double v1 = 1+x;\n" + "return Math.pow(v1,2)+Math.pow(v1,3);\n" + "}\n" + "");
    check("JavaForm(f(123456789123456789))", //
        "$(f,ZZ(123456789123456789L))");

    check("JavaForm(E^3-Cos(Pi^2/x), Prefix->True)", //
        "F.Subtract(F.Exp(F.C3),F.Cos(F.Times(F.CPiSqr,F.Power(F.x,F.CN1))))");
    check("JavaForm(E^3-Cos(Pi^2/x), Float->True)", //
        "20.085536923187668-Math.cos(9.869604401089358/x)");
    check("JavaForm(E^3-Cos(Pi^2/x), Float)", //
        "20.085536923187668-Math.cos(9.869604401089358/x)");

    check("JavaForm(Hold(D(sin(x)*cos(x),x)), prefix->True)", //
        "F.D(F.Times(F.Sin(F.x),F.Cos(F.x)),F.x)");
    check("JavaForm(Hold(D(sin(x)*cos(x),x)))", //
        "D(Times(Sin(x),Cos(x)),x)");
    check("JavaForm(D(sin(x)*cos(x),x), prefix->True)", //
        "F.Subtract(F.Sqr(F.Cos(F.x)),F.Sqr(F.Sin(F.x)))");
    check("JavaForm(D(sin(x)*cos(x),x))", //
        "Subtract(Sqr(Cos(x)),Sqr(Sin(x)))");
    check("JavaForm(I/2*E^((-I)*x)-I/2*E^(I*x), Prefix->True)", //
        "F.Plus(F.Times(F.CID2,F.Exp(F.Times(F.CNI,F.x))),F.Times(F.CNID2,F.Exp(F.Times(F.CI,F.x))))");
    check("JavaForm(I/2*E^((-I)*x)-I/2*E^(I*x))", //
        "Plus(Times(CID2,Exp(Times(CNI,x))),Times(CNID2,Exp(Times(CI,x))))");
    check("JavaForm(a+b+x^2+I+7+3/4+x+y, Prefix->True)", //
        "F.Plus(F.CC(31L,4L,1L,1L),F.a,F.b,F.x,F.Sqr(F.x),F.y)");
    check("JavaForm(a+b+x^2+I+7+3/4+x+y)", //
        "Plus(CC(31L,4L,1L,1L),a,b,x,Sqr(x),y)");

    check("JavaForm((x+y)^-1, Prefix->True)", //
        "F.Power(F.Plus(F.x,F.y),F.CN1)");
    check("JavaForm((x+y)^-1, Float)", //
        "1.0/(x+y)");
  }

  @Test
  public void testJSForm() {
    EvalEngine.resetModuleCounter4JUnit();
    // check("JSForm(Ramp(x))", //
    // "((x>=0) ? x : ( 0 ))");

    check("JSForm( {Identity( x ),Log( y )} )", //
        "[x,Math.log(y)]");
    check("JSForm(Sign(x)*Abs(x)^(1/3))", //
        "Math.cbrt(Math.abs(x))*Math.sign(x)");
    check("JSForm(Clip(x))", //
        "\n" //
            + " (function() {\n" //
            + "if (x<-1) { return -1;}\n" //
            + "if (x>1) { return 1;}\n" //
            + " return x;})()\n");
    check("JSForm(Clip(x, {-2, 4}))", //
        "\n" + " (function() {\n" + "if (x<-2) { return -2;}\n" + "if (x>4) { return 4;}\n"
            + " return x;})()\n" + "");
    check("JSForm(Clip(x, {-2, 4}, {a, b}))", //
        "\n" + " (function() {\n" + "if (x<-2) { return a;}\n" + "if (x>4) { return b;}\n"
            + " return x;})()\n" + "");

    check("JSForm(E^3-Cos(Pi^2/x))", //
        "20.085536923187668-Math.cos(9.869604401089358/x)");

    check("Piecewise({{x, 0 < x < 1}, {x^3, 1 < x < 2}}) // JSForm", //
        "\n" //
            + " (function() {\n" //
            + "if (0<x && x<1) { return x;}\n" //
            + "if (1<x && x<2) { return Math.pow(x,3);}\n" //
            + " return 0;})()\n" //
            + "");
    check("JSForm(4*EllipticE(x)+KleinInvariantJ(t)^3, \"Mathcell\")", //
        "add(mul(4,ellipticE(x)),pow(kleinJ(t),3))");
    check("JSForm(Cot(x))", //
        "(1/Math.tan(x))");
    check("JSForm(ArcCot(x))", //
        "((Math.PI/2.0)-Math.atan(x))");
    check("JSForm( Piecewise({{x^2, x < 0}, {x, x >= 0&&x<1},{Cos(x-1), x >= 1}}) )", //
        "\n" + " (function() {\n" + "if (x<0) { return Math.pow(x,2);}\n"
            + "if (x>=0&&x<1) { return x;}\n" + "if (x>=1) { return Math.cos(1-x);}\n"
            + " return 0;})()\n" + "");
    check("JSForm(ConditionalExpression(Log(1- q), 0 <=q<=1))", //
        "((0<=q && q<=1) ? (Math.log(1-q)) : ( Number.NaN ))");
    check("JSForm(x < 10 && y > 1)", //
        "x<10&&y>1");
    check("JSForm(a<b)", //
        "a<b");
    check("JSForm(a+b)", //
        "a+b");
    check("JSForm(E^3-Cos(Pi^2/x) )", //
        "20.085536923187668-Math.cos(9.869604401089358/x)");
    // JSXGraph.org syntax
    EvalEngine.resetModuleCounter4JUnit();
    // check(
    // "JSForm(Manipulate(Plot(Sin(x)*Cos(1 + a*x), {x, 0, 2*Pi}, PlotRange->{-1,2}), {a,0,10}))",
    // //
    // "var board = JXG.JSXGraph.initBoard('jxgbox',
    // {axis:true,showCopyright:false,boundingbox:[-0.8641592653589794,2.7,7.147344572538565,-1.7]});\n"
    // + "board.suspendUpdate();\n"
    // + "var a =
    // board.create('slider',[[-0.0630088815692249,2.2600000000000002],[6.346194188748811,2.2600000000000002],[0,0,10]],{name:'a'});\n"
    // + "\n"
    // + "function $f1(x) { try { return [mul(cos(add(1,mul(a.Value(),x))),sin(x))];} catch(e) {
    // return Number.NaN;} }\n"
    // + "board.create('functiongraph',[$f1, 0, (6.283185307179586)],{strokecolor:'#5e81b5'});\n"
    // + "\n" + "\n" + "board.unsuspendUpdate();\n" + "");

    // Manipulate describes an interactive widget and has no JavaScript form of its own: it
    // holds its arguments and a front end renders it. It used to be transpiled to mathcell
    // JavaScript here, which only covered a fixed handful of body shapes.
    check("JSForm(Manipulate(Factor(x^n + 1), {n, 1, 5, 1}))", //
        "JSForm(Manipulate(Factor(x^n+1),{n,1,5,1}))");

    // JSXGraph.org syntax
    // @Ignore Deactivate, because of change to Graphics output
    // check("JSForm(ListPlot(Prime(Range(25))))", //
    // "var board = JXG.JSXGraph.initBoard('jxgbox',
    // {axis:true,boundingbox:[-1.85,102.3,27.85,-3.3]});\n"
    // + "board.suspendUpdate();\n" + "\n"
    // + "board.create('point', [function() {return 1;},function() {return 2;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + //
    // "board.create('point', [function() {return 2;},function() {return 3;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + "board.create('point', [function() {return 3;},function() {return 5;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + "board.create('point', [function() {return 4;},function() {return 7;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + "board.create('point', [function() {return 5;},function() {return 11;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + "board.create('point', [function() {return 6;},function() {return 13;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + "board.create('point', [function() {return 7;},function() {return 17;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + //
    // "board.create('point', [function() {return 8;},function() {return 19;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + "board.create('point', [function() {return 9;},function() {return 23;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + "board.create('point', [function() {return 10;},function() {return 29;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + "board.create('point', [function() {return 11;},function() {return 31;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + "board.create('point', [function() {return 12;},function() {return 37;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + "board.create('point', [function() {return 13;},function() {return 41;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + "board.create('point', [function() {return 14;},function() {return 43;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + "board.create('point', [function() {return 15;},function() {return 47;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + "board.create('point', [function() {return 16;},function() {return 53;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + "board.create('point', [function() {return 17;},function() {return 59;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + "board.create('point', [function() {return 18;},function() {return 61;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + "board.create('point', [function() {return 19;},function() {return 67;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + "board.create('point', [function() {return 20;},function() {return 71;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + "board.create('point', [function() {return 21;},function() {return 73;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + "board.create('point', [function() {return 22;},function() {return 79;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + "board.create('point', [function() {return 23;},function() {return 83;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + "board.create('point', [function() {return 24;},function() {return 89;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + "board.create('point', [function() {return 25;},function() {return 97;}], {color:'#5e81b5'
    // ,name:'', face:'o', size: 2 } );\n"
    // + "\n" + "\n" + "board.unsuspendUpdate();\n" + "");
    check("JSForm((x+y)^-1)", //
        "1.0/(x+y)");
  }

  @Test
  public void testModule() {
    // `Evaluate(...)` escapes the HoldAll attribute of `Module`, so the local variable
    // specification is evaluated before it is validated
    check("vars={a,b}; Module(Evaluate(vars), a=1; b=2; a+b)", //
        "3");
    // ...also when `Module` isn't the top level expression
    check("vars={a}; {Module(Evaluate(vars), a=1;a)}", //
        "{1}");
    check("vars={a}; f(Module(Evaluate(vars), a=1;a))", //
        "f(1)");
    // an `Evaluate(...)` nested inside the list is not released
    // message: Module: Local variable specification {Evaluate(a)} contains Evaluate(a) which is
    // not a symbol or an assignment to a symbol.
    check("Module({Evaluate(a)}, a)", //
        "Module({Evaluate(a)},a)");
    // `Hold` and `HoldComplete` still hold
    check("vars={a}; Hold(Module(Evaluate(vars), a))", //
        "Hold(Module(Evaluate(vars),a))");
    check("vars={a}; HoldComplete(Module(Evaluate(vars), a))", //
        "HoldComplete(Module(Evaluate(vars),a))");
    // message: Module: Local variable specification notalist is not a List.
    check("vars=notalist; Module(Evaluate(vars), 1)", //
        "Module(notalist,1)");
    // a `Sequence(...)` argument is spliced
    check("{Module(Sequence({a}), a=1;a)}", //
        "{1}");
    // a wrong number of arguments prints a message instead of throwing IndexOutOfBoundsException
    // message: Module: Module called with 1 argument; 2 arguments are expected.
    check("{Module({a})}", //
        "{Module({a})}");
    // message: Module: Duplicate local variable x found in local variable specification {x=a,x=b}.
    check("Module({x = a, x=b}, x^2)", //
        "Module({x=a,x=b},x^2)");
    EvalEngine.resetModuleCounter4JUnit();
    // check("num=Sin(3*I);Module({v=N(num)},If(PossibleZeroQ(Re(v)),Im(v)>0,Re(v)>0))",
    // "True");
    // check("Module({x=5}, Hold(x))", "Hold(x$1)");

    check("xm=10;Module({xm=xm}, xm=xm+1;xm);xm", //
        "10");
    check("xm=10;Module({t=xm}, xm=xm+1;t)", //
        "10");
    check("xm=10;Module({t=xm}, xm=xm+1;t);xm", //
        "11");
    EvalEngine.resetModuleCounter4JUnit();
    check("{Module({a}, Block({a}, a)),Module({a}, Block({}, a))}", //
        "{a$1,a$2}");
    check("t === Module({t}, t)", //
        "False");
    check("$g(x_) := Module({v=x},int(v,x)/;v=!=x);$g(f(x))", //
        "$g(f(x))");
    check("$g(x_) := Module({v=x},int1(v,x)/;v===x);$g(f(x))", //
        "int1(f(x),f(x))");
    check("$h(x_) := Module({$u}, $u^2 /; (($u = x - 1) > 0));$h(6)", //
        "25");
    checkNumeric(
        "$f(x0_) :=\n" + " Module({x = x0},\n" + "  While(x > 0, x = Log(x));\n" + "  x\n"
            + "  );$f(2.0)", //
        "-0.36651292058166435");

    check(
        "$fib(n_) :=\n" + " Module({$f},\n" + "  $f(1) = $f(2) = 1;\n"
            + "  $f(i0_) := $f(i0) = $f(i0 - 1) + $f(i0 - 2);\n" + "  $f(n)\n" + "  );$fib(5)", //
        "5");

    check(
        "$gcd(m0_, n0_) :=\n" + " Module({m = m0, n = n0},\n"
            + "  While(n != 0, {m, n} = {n, Mod(m, n)});\n" + "  m\n" + "  );$gcd(18, 21)", //
        "3");
    EvalEngine.resetModuleCounter4JUnit();
    check("{Module({x}, x), Module({x}, x)}", //
        "{x$1,x$2}");
    check("Module({e = Expand((1 + x)^5)}, Function(x, e))", //
        "Function(x$,e$3)");
    EvalEngine.resetModuleCounter4JUnit();
    check("Module({a,b}, Block({c}, c+a))", //
        "a$1+c");

    check("f(x0_) :=\n" + " Module({x = x0},\n" + "  While(x > 0, x = Log(x));\n" + "  x\n"
        + "  );f(2.0)", "-0.366513");

    check("fib(n_) :=\n" + " Module({f},\n" + "  f(1) = f(2) = 1;\n"
        + "  f(i_) := f(i) = f(i - 1) + f(i - 2);\n" + "  f(n)\n" + "  );fib(5)", "5");

    check("myGCD(m0_, n0_) :=\n" + " Module({m = m0, n = n0},\n"
        + "  While(n != 0, {m, n} = {n, Mod(m, n)});\n" + "  m\n" + "  );myGCD(18, 21)", "3");

    check("xm=10;Module({xm=xm}, xm=xm+1;Print(xm));xm", //
        "10");
    check("Module({var1=2*2,var2=var1}, {var1,var2})", //
        "{4,var1}");
    check("Module({x=y,y=z,z=3}, Print({Hold(x),Hold(y),Hold(z)});{x,y,z})", //
        "{y,z,3}");
    check("Module({x,f}, f(0)=0;f(x_):=f(x-1)+x;f(3))", //
        "6");

    EvalEngine.resetModuleCounter4JUnit();
    check("Module({x},Function(y,x+y))", //
        "Function(y$,x$1+y$)");
    // check("Module({y},Function(y,x+y))",//
    // "x$22$23+y");

    check("Module({x}, g2(x_)=Integrate(Sqrt(1+z^2),{z,0,x}));Table(g2(i),{i,3})", //
        "{1/Sqrt(2)+ArcSinh(1)/2,Sqrt(5)+ArcSinh(2)/2,3*Sqrt(5/2)+ArcSinh(3)/2}");

    check("v=Null;Module({w=v},Catch(Scan(Function(If(False ,Throw(False))),u); w))", //
        "");

    check("t=42; Length(Expand((1 + t)^3)) ", //
        "0");
    check("t=42;Module({t}, Length(Expand((1 + t)^3)))", //
        "4");
    check("g(u_):= Module({t = u}, t += t/(1 + u)); g(a)", //
        "a+a/(1+a)");
    check("t=17;Module({t = 6, u = t}, u^2)", //
        "289");
    check("t=17;h(x_):=Module({t}, t^2 - 1 /; (t = x - 4) > 1); h(10)", //
        "35");

    check("f(n_) :=  Module({p = Range(n),i,x,t},\n"
        + "            Do(x = RandomInteger({1,i}); t = p[[i]]; p[[i]] = p[[x]]; p[[x]] = t,\n"
        + "               {i,n,2,-1}\n" + "            );\n" + "               p\n"
        + "          )\n", "");
    check("MatchQ(f(4),{_Integer..})", //
        "True");
    check("Length(f(6))", //
        "6");
  }

  @Test
  public void testTable() {
    EvalEngine.resetModuleCounter4JUnit();

    // a step of 0 would iterate forever
    check("Table(i, {i,1,5,0})", //
        "Table(i,{i,1,5,0})");
    check("Table(i, {i,1.,5.,0.})", //
        "Table(i,{i,1.0,5.0,0.0})");
    // a range whose length cannot be decided is left alone; answering {} would silently claim the
    // table is empty
    check("Table(i, {i,1,n})", //
        "Table(i,{i,1,n})");
    check("Table(i, {i,a,b})", //
        "Table(i,{i,a,b})");
    // ... but a range whose length is decidable is built, even with symbolic bounds
    check("Table(i, {i,n,n+3})", //
        "{n,1+n,2+n,3+n}");
    // a one element iterator is a count, not a variable
    check("Table(x, {a+b})", //
        "Table(x,{a+b})");
    // the count form is not capped where the equivalent {i,n} form is not
    check("Length(Table(0, {2000}))", //
        "2000");
    check("Length(Table(0, {i,2000}))", //
        "2000");

    // a {{e1,e2,...}} iterator runs over the elements of the list without assigning them to a
    // variable; only the number of elements matters
    check("Table(x, {{a,b,c}})", //
        "{x,x,x}");
    check("Table(x, {{1,2,3}})", //
        "{x,x,x}");
    check("Table(f(i), {i,{a,b}}, {{1,2}})", //
        "{{f(a),f(a)},{f(b),f(b)}}");
    check("Table(x, {{}})", //
        "{}");

    check("Table(n, {n, 2147483647, 2147483647 , 1})", //
        "{2147483647}");
    check("Table(n, {n, 2147483643, 2147483647 , 2})", //
        "{2147483643,2147483645,2147483647}");
    check("Table(n, {n, -2147483640, -2147483648 , -1})", //
        "{-2147483640,-2147483641,-2147483642,-2147483643,-2147483644,-2147483645,-\n"
            + "2147483646,-2147483647,-2147483648}");

    check("Table(n, {n, -2147483640, -2147483655 , -1})", //
        "{-2147483640,-2147483641,-2147483642,-2147483643,-2147483644,-2147483645,-\n"
            + "2147483646,-2147483647,-2147483648,-2147483649,-2147483650,-2147483651,-\n"
            + "2147483652,-2147483653,-2147483654,-2147483655}");
    check("Table(n, {n, -2147483640, -2147483655 , -3})", //
        "{-2147483640,-2147483643,-2147483646,-2147483649,-2147483652,-2147483655}");

    check("Table(n, {n, 2147483640, 2147483650})", //
        "{2147483640,2147483641,2147483642,2147483643,2147483644,2147483645,2147483646,\n"
            + "2147483647,2147483648,2147483649,2147483650}");
    check("Table(n, {n, 2147483640, 2147483650,3})", //
        "{2147483640,2147483643,2147483646,2147483649}");

    check(
        "Module({i}, Table({{1,2},{1,2},{1,2},{1,2}}[[ i,{{1,2},{1,2},{1,2},{1,2}}[[i]] ]], {i,2}))", //
        "{{1,2},{1,2}}");
    check("Table(101,{-2})", //
        "{}");
    check("Table(z, {z,-2.0,2.0,0.1})", //
        "{-2.0,-1.9,-1.8,-1.7,-1.6,-1.5,-1.4,-1.3,-1.2,-1.1,-1.0,-0.9,-0.8,-0.7,-0.6,-0.5,-0.4,-0.3,-0.2,-0.1,0.0,0.1,0.2,0.3,0.4,0.5,0.6,0.7,0.8,0.9,1.0,1.1,1.2,1.3,1.4,1.5,1.6,1.7,1.8,1.9,2.0}");

    // message nliter
    check("s={x,1,10};Table(f(x),s)", //
        "Table(f(x),s)");

    check("Table(Sum(k^n, {k, 0, m}), {n, 1, 5, 1})", //
        "{1/2*m*(1+m),1/6*m*(1+m)*(1+2*m),1/4*m^2*(1+m)^2,1/30*m*(1+m)*(1+2*m)*(-1+3*m+3*m^\n"
            + "2),1/12*m^2*(1+m)^2*(-1+2*m+2*m^2)}");
    check("Table(f(x), {x, a, a+1})", //
        "{f(a),f(1+a)}");
    check("s=0;Table(s=i+s, {i, 0, 7})", //
        "{0,1,3,6,10,15,21,28}");
    check("Table(a + dx, {dx, 0, 3, Pi/8})", //
        "{a,a+Pi/8,a+Pi/4,a+3/8*Pi,a+Pi/2,a+5/8*Pi,a+3/4*Pi,a+7/8*Pi}");
    check("Table(0.0^x, {x, -1.0, 1.0, 0.25})", //
        "{ComplexInfinity,ComplexInfinity,ComplexInfinity,ComplexInfinity,Indeterminate,0.0,0.0,0.0,0.0}");
    check("Table(0^x, {x,-1, 1,1/4})", //
        "{ComplexInfinity,ComplexInfinity,ComplexInfinity,ComplexInfinity,Indeterminate,0,\n" + //
            "0,0,0}");
    check("Table(x, {4})", //
        "{x,x,x,x}");
    check("n=0", "0");
    check("Table(n= n + 1, {5})", //
        "{1,2,3,4,5}");
    check("Table(i, {i, 4})", //
        "{1,2,3,4}");
    check("Table(i, {i, 2, 5})", //
        "{2,3,4,5}");
    check("Table(i, {i, 2, 6, 2})", //
        "{2,4,6}");
    check("Table(i, {i, Pi, 2*Pi, Pi / 2})", //
        "{Pi,3/2*Pi,2*Pi}");
    check("Table(x^2, {x, {a, b, c}})", //
        "{a^2,b^2,c^2}");
    check("Table({i, j}, {i, {a, b}}, {j, 1, 2})", //
        "{{{a,1},{a,2}},{{b,1},{b,2}}}");
    check("Table(x, {x,0,1/3})", //
        "{0}");
    check("Table(x, {x, -0.2, 3.9})", //
        "{-0.2,0.8,1.8,2.8,3.8}");

    // check("Timing(Length(Table(i, {i, 1, 10000})))", "{0.159,10000}");
    check("Table(x,10)", //
        "{x,x,x,x,x,x,x,x,x,x}");
    check("Table(x,-1)", //
        "{}");
    check("Table(0,{4-1})", //
        "{0,0,0}");
    check("$a=10;Table($a^2, {$a, 10})", //
        "{1,4,9,16,25,36,49,64,81,100}");
    check("Table(f(a), {a, 0, 20, 2})", //
        "{f(0),f(2),f(4),f(6),f(8),f(10),f(12),f(14),f(16),f(18),f(20)}");
    check("Table(x, {10})", //
        "{x,x,x,x,x,x,x,x,x,x}");
    check("Table(10*a + j, {a, 4}, {j, 3})", //
        "{{11,12,13},{21,22,23},{31,32,33},{41,42,43}}");
    check("Table(f(a), {a, 10, -5, -2})", //
        "{f(10),f(8),f(6),f(4),f(2),f(0),f(-2),f(-4)}");
    check("Table(Sqrt(x), {x, {1, 4, 9, 16}})", //
        "{1,2,3,4}");
    check("Table(100*a + 10*j + k, {a, 3}, {j, 2}, {k, 4})", //
        "{{{111,112,113,114},{121,122,123,124}},{{211,212,213,214},{221,222,223,224}},{{\n"
            + "311,312,313,314},{321,322,323,324}}}");
    check("Table(j^(1/a), {a, {1, 2, 4}}, {j, {1, 4, 9}})", //
        "{{1,4,9},{1,2,3},{1,Sqrt(2),Sqrt(3)}}");
    check("Table(2^x + x, {x, a, a + 5*b, b})", //
        "{2^a+a,2^(a+b)+a+b,2^(a+2*b)+a+2*b,2^(a+3*b)+a+3*b,2^(a+4*b)+a+4*b,2^(a+5*b)+a+5*b}");
    check("Table(a, {a, Pi, 2*Pi, Pi / 2})", //
        "{Pi,3/2*Pi,2*Pi}");

    check(
        "b := 3 ; a := 1+b ; Length(Table(a*x^2,{x,-1.0,1.0605456,0.060606062},{y,-a+b^2,a+b^2,0.160606062}))", //
        "34");

    check("x=2;Table(x^2,{x,0,10,1})", //
        "{0,1,4,9,16,25,36,49,64,81,100}");
  }

  @Test
  public void testUniformTable() {
    EvalEngine.resetModuleCounter4JUnit();
    check("t = Table(1./(1+i^2),{i,10});", //
        "");
    check("MatchQ(t, {__Real})", //
        "True");
    check("F(x__Real):=1;", //
        "");
    check("F@@t", //
        "1");
  }

  @Test
  public void testUnique() {
    EvalEngine.resetModuleCounter4JUnit();
    check("Unique()", //
        "$1");
    check("Unique(x)", //
        "x$2");
    check("Unique(\"x\")", //
        "x3");
    // the symbols of a list share a number, a name which occurs again takes the next one
    check("Unique({x,x,y})", //
        "{x$4,x$5,y$4}");
    check("Unique({})", //
        "{}");
    check("Unique({\"x\",y})", //
        "{x8,y$7}");
  }

  @Test
  public void testWith() {
    // `Evaluate(...)` escapes the HoldAll attribute of `With`. A `With` that succeeds this way
    // isn't expressible - evaluating the specification would perform the `Set` before `With` sees
    // it - but the specification does reach the validation now.
    // message: With: Variable q in local variable specification {q} requires assigning a value
    check("vars={q}; With(Evaluate(vars), q^3)", //
        "With({q},q^3)");
    // message: With: With called with 0 arguments; 2 or more arguments are expected.
    check("{With()}", //
        "{With()}");
    // message: With: Duplicate local variable x found in local variable specification {x=a,x=b}.
    check("With({x = a, x=b}, x^2)", //
        "With({x=a,x=b},x^2)");
    check("Block({i = 0}, With({}, Module({j = i}, i=i+1; j)))", //
        "0");
    EvalEngine.resetModuleCounter4JUnit();

    // message: Set: Cannot unset object 2.0.
    check("With({x = 2.0}, x=3.0;Sqrt(x) + 1 )", //
        "2.41421");
    check("With({x = 2.0}, Sqrt(x) + 1)", //
        "2.41421");

    EvalEngine.resetModuleCounter4JUnit();
    check("With({x = 2 + y}, Hold(With({y = 4}, x + y)))", //
        "Hold(With({y$1=4},(2+y)+y$1))");
    EvalEngine.resetModuleCounter4JUnit();
    check("xm=10;With({xm=xm}, Print(xm));xm", //
        "10");
    check("u=test;With({w=Map(Function({#,x,v,flag}),u)},  w)", //
        "test");
    check("With({x=2, y=16},x^y)", //
        "65536");
    check("With({x = 7, y = a + 1}, x/y)", //
        "7/(1+a)");
    check("With({x = a}, (1 + x^2) &)", //
        "1+a^2&");
    check("Table(With({i = j}, Hold(i)), {j, 5})", //
        "{Hold(1),Hold(2),Hold(3),Hold(4),Hold(5)}");
    // check("With({e = Expand((1 + x)^5)}, Function(x, e))", //
    // "Function(x$11,1+5*x+10*x^2+10*x^3+5*x^4+x^5)");
    check("With({e = Expand((1 + x)^5)}, Function @@ {x, e})", //
        "Function(x,1+5*x+10*x^2+10*x^3+5*x^4+x^5)");

    check("x=5;With({x = x}, Hold(x))", //
        "Hold(5)");

    check("newton(f_, x0_) := With({fp = f'}, FixedPoint(# - f(#)/fp(#) &, x0))", //
        "");
    check("newton(Cos,1.33)", //
        "1.5708");

    check("newton(Cos(#)-#&,1.33)", //
        "0.739085");

    check("With({f = Function(n, If(n == 0, 1, n*f(n - 1)))}, f(10))", //
        "10*f(9)");
    // check("Timing(Do(With({x = 5}, x;), {10^5}))", "");
    // check("Timing(Do(Module({x = 5}, x;), {10^5}))", "");
    check("With({x=y,y=z,z=3}, Print({Hold(x),Hold(y),Hold(z)});{x,y,z})", //
        "{y,z,3}");

    // check("With({x=z},Module({x},x+y))", //
    // "x$24+y");

    check("f(x_) := With({q = False},  test /; q==0) /;  x==1", //
        "");
    check("f(1)", //
        "f(1)");

    check("With({x = a}, x = 5); a", //
        "5");
    check("With({t = 8}, With({t = 9}, t^2))", //
        "81");
    check("Clear(a);With({t = a}, With({u = b}, t + u))", //
        "a+b");

    check("With({tt = a}, (1 + tt^2) &)", //
        "1+a^2&");

    check("With({x:=2,y:=3},{x,3*y})", //
        "{2,9}");
    check("With({a=2},{b=a},{c=b},a+b+c)", //
        "6");
    check("With({y = Sin(1.0)}, Sum(y^i, {i, 0, 10}))", //
        "5.36323");

    check("With({t=Sin(10/2*Pi+#)}, t &)", //
        "-Sin(#1)&");
  }
}
