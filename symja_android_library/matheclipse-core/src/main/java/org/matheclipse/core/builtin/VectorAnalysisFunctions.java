package org.matheclipse.core.builtin;

import org.matheclipse.core.patternmatching.IPatternMatcher;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.convert.VariablesSet;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.LinearAlgebraUtil;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.util.CoordinateCharts;
import org.matheclipse.core.eval.util.CoordinateCharts.ChartSpec;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISparseArray;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.external.fastutil.ints.IntArrayList;

public class VectorAnalysisFunctions {


  private static enum Metric {
    UNDEFINED, CARTESIAN, POLAR, CYLINDRICAL, SPHERICAL
  }

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.CoordinateTransformData.setEvaluator(new CoordinateTransformData());
      S.Curl.setEvaluator(new Curl());
      S.DiffusionPDETerm.setEvaluator(new DiffusionPDETerm());
      S.Div.setEvaluator(new Div());
      S.EulerAngles.setEvaluator(new EulerAngles());
      S.EulerMatrix.setEvaluator(new EulerMatrix());
      S.Grad.setEvaluator(new Grad());
      S.HessianMatrix.setEvaluator(new HessianMatrix());
      S.Laplacian.setEvaluator(new Laplacian());
      S.RotationMatrix.setEvaluator(new RotationMatrix());
    }
  }

  /**
   *
   *
   * <pre>
   * Curl({f1, f2}, {x1, x2})
   *
   * Curl({f1, f2, f3}, {x1, x2, x3})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the curl.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Curl_%28mathematics%29">Wikipedia - Curl
   * (mathematics)</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Curl({f(u,v,w),f(v,w,u),f(w,u,v),f(x)}, {u,v,w})
   * {-D(f(v,w,u),w)+D(f(w,u,v),v),-D(f(w,u,v),u)+D(f(u,v,w),w),-D(f(u,v,w),v)+D(f(v,w,u),u),f(x)}
   * </pre>
   */
  private static final class Curl extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      Metric metric = Metric.CARTESIAN;
      if (ast.arg2().isList()) {
        final IAST variables = (IAST) ast.arg2();
        if (variables.exists(x -> x.isNumber())) {
          // a number is no coordinate variable: Curl({x,y,z},{1,2,3}) stays unevaluated
          return F.NIL;
        }
        final IExpr normal = ast.arg1().normal(false);
        if (normal.isList()) {
          final IAST list = (IAST) normal;
          IntArrayList dimensions = LinearAlgebraUtil.dimensions(list);
          if (dimensions.size() > 2 || dimensions.size() == 0) {
            return F.NIL;
          }
          if (dimensions.getInt(0) != variables.argSize()) {
            // There is no `1`-dimensional `2` for the `3`-dimensional vector `4`.
            return Errors.printMessage(S.Curl, "ndimv",
                F.List(F.ZZ(variables.argSize()), F.stringx("curl"), F.ZZ(list.argSize()), list),
                engine);
          }
          if (ast.isAST3()) {
            final String metricStr = chartName(ast.arg3(), variables.argSize());
            final int numberOfVars = variables.argSize();
            if (metricStr.equalsIgnoreCase("polar")) {
              metric = Metric.POLAR;
              if (dimensions.size() == 1) {
                if (numberOfVars != 2 || dimensions.getInt(0) != 2) {
                  // `1` does not define a metric in `2` dimensions.
                  return Errors.printMessage(S.Curl, "bdmtrc",
                      F.List(F.stringx("Polar"), F.ZZ(numberOfVars)), engine);
                }
                IExpr f = list.arg1();
                IExpr g = list.arg2();
                IExpr x = variables.arg1();
                IExpr y = variables.arg2();
                // -(-g+D(f,y))/x+D(g,x)
                return F.Plus(F.Times(F.CN1, F.Power(x, F.CN1), F.Plus(F.Negate(g), F.D(f, y))),
                    F.D(g, x));

              }
              return F.NIL;
            }
            return dimensions.size() == 1 ? curlInSpace(metricStr, list, variables, engine) : F.NIL;
          }

          if (metric == Metric.CARTESIAN) {

            if (dimensions.size() == 1) {
              int dim1 = dimensions.getInt(0);
              IAST f = (IAST) ast.arg1().normal(false);
              IAST v = (IAST) ast.arg2().normal(false);
              if (dim1 == 2 && v.argSize() == 2) {
                // D(f2, v1) - D(f1, v2)
                return F.Subtract(F.D(f.arg2(), v.arg1()), F.D(f.arg1(), v.arg2()));
              }
              if (dim1 == 3 && v.argSize() == 3) {
                // {D(f3, v2) - D(f2, v3), D(f1, v3) - D(f3, v1), D(f2, v1) - D(f1, v2)}
                IASTAppendable curlVector = F.ListAlloc(f.size());
                curlVector.append(F.Subtract(F.D(f.arg3(), v.arg2()), F.D(f.arg2(), v.arg3())));
                curlVector.append(F.Subtract(F.D(f.arg1(), v.arg3()), F.D(f.arg3(), v.arg1())));
                curlVector.append(F.Subtract(F.D(f.arg2(), v.arg1()), F.D(f.arg1(), v.arg2())));
                return curlVector;
              }
            } else if (dimensions.size() == 2 && dimensions.getInt(0) == 3
                && dimensions.getInt(1) == 3 && variables.argSize() == 3) {
              // the scalar 1/2*Sum(Signature({d,j,k})*D(f(j,k), v(d)), {d,j,k}) of a 3x3 array
              IASTAppendable sum = F.PlusAlloc(6);
              for (int d = 1; d <= 3; d++) {
                int j = d % 3 + 1;
                int k = j % 3 + 1;
                sum.append(F.Subtract(F.D(list.getPart(j, k), variables.get(d)),
                    F.D(list.getPart(k, j), variables.get(d))));
              }
              return F.Times(F.C1D2, sum);
            }
          }
        }

        if (ast.isAST2() && !normal.isList() && variables.argSize() == 2) {
          // the gradient of a scalar in the plane, turned by a right angle
          return F.list(F.Negate(F.D(normal, variables.arg2())), F.D(normal, variables.arg1()));
        }
        if (ast.isAST3()) {
          final String metricStr = chartName(ast.arg3(), variables.argSize());
          final int numberOfVars = variables.argSize();
          if (metricStr.equalsIgnoreCase("polar")) {
            metric = Metric.POLAR;
            if (numberOfVars != 2) {
              // `1` does not define a metric in `2` dimensions.
              return Errors.printMessage(S.Curl, "bdmtrc",
                  F.List(F.stringx("Polar"), F.ZZ(numberOfVars)), engine);
            }
            IExpr f = ast.arg1();
            IExpr x = variables.arg1();
            IExpr y = variables.arg2();

            // {-D(f,y)/x,D(f,x)}
            return F.list(F.Times(F.CN1, F.Power(x, F.CN1), F.D(f, y)), F.D(f, x));
          }
          if (metricStr.equalsIgnoreCase("cylindrical")) {
            metric = Metric.CYLINDRICAL;
            if (numberOfVars != 3) {
              // `1` does not define a metric in `2` dimensions.
              return Errors.printMessage(S.Curl, "bdmtrc",
                  F.List(F.stringx("Cylindrical"), F.ZZ(numberOfVars)), engine);
            }
            IExpr f = ast.arg1();
            IExpr x = variables.arg1();
            IExpr y = variables.arg2();
            IExpr z = variables.arg3();

            // {{0,D(f,z),-D(f,y)/x},{-D(f,z),0,D(f,x)},{D(f,y)/x,-D(f,x),0}}
            return F.list(F.list(F.C0, F.D(f, z), F.Times(F.CN1, F.Power(x, F.CN1), F.D(f, y))),
                // CPD-OFF per-coordinate-system metric checks
                F.list(F.Negate(F.D(f, z)), F.C0, F.D(f, x)),
                F.list(F.Times(F.Power(x, F.CN1), F.D(f, y)), F.Negate(F.D(f, x)), F.C0));

          }
          // CPD-ON
          if (metricStr.equalsIgnoreCase("spherical")) {
            metric = Metric.SPHERICAL;
            if (numberOfVars != 3) {
              // `1` does not define a metric in `2` dimensions.
              return Errors.printMessage(S.Curl, "bdmtrc",
                  F.List(F.stringx("Spherical"), F.ZZ(numberOfVars)), engine);
            }
            IExpr f = ast.arg1();
            IExpr x = variables.arg1();
            IExpr y = variables.arg2();
            IExpr z = variables.arg3();

            // {{0,(Csc(y)*D(f,z))/x,-D(f,y)/x},{(-Csc(y)*D(f,z))/x,0,D(f,x)},{D(f,y)/x,-D(f,x), 0}}
            return F.list(
                F.list(F.C0, F.Times(F.Power(x, F.CN1), F.Csc(y), F.D(f, z)),
                    F.Times(F.CN1, F.Power(x, F.CN1), F.D(f, y))),
                // CPD-OFF per-coordinate-system metric checks
                F.list(F.Times(F.CN1, F.Power(x, F.CN1), F.Csc(y), F.D(f, z)), F.C0, F.D(f, x)),
                F.list(F.Times(F.Power(x, F.CN1), F.D(f, y)), F.Negate(F.D(f, x)), F.C0));

          }
          // CPD-ON

          return F.NIL;
        }
      }
      return F.NIL;
    }

    /**
     * The curl of a vector field in cylindrical coordinates <code>{r, theta, z}</code> or spherical
     * coordinates <code>{r, theta, phi}</code>, for components in the orthonormal basis.
     */
    private static @AllowNIL IExpr curlInSpace(String metricStr, IAST list, IAST variables,
        EvalEngine engine) {
      final boolean spherical = metricStr.equalsIgnoreCase("spherical");
      if (!spherical && !metricStr.equalsIgnoreCase("cylindrical")) {
        return F.NIL;
      }
      if (variables.argSize() != 3) {
        // `1` does not define a metric in `2` dimensions.
        return Errors.printMessage(S.Curl, "bdmtrc",
            F.List(F.stringx(spherical ? "Spherical" : "Cylindrical"), F.ZZ(variables.argSize())),
            engine);
      }
      IExpr f = list.arg1();
      IExpr g = list.arg2();
      IExpr h = list.arg3();
      IExpr r = variables.arg1();
      IExpr theta = variables.arg2();
      IExpr z = variables.arg3();
      IExpr inverse = F.Power(r, F.CN1);
      // (g-D(f,theta))/r+D(g,r)
      IExpr last = F.Plus(F.Times(inverse, F.Subtract(g, F.D(f, theta))), F.D(g, r));
      if (spherical) {
        return F.list(
            // (Csc(theta)*(Cos(theta)*h+Sin(theta)*D(h,theta)-D(g,phi)))/r
            F.Times(inverse, F.Csc(theta),
                F.Plus(F.Times(F.Cos(theta), h), F.Times(F.Sin(theta), F.D(h, theta)),
                    F.Negate(F.D(g, z)))),
            // (Csc(theta)*D(f,phi)-h)/r-D(h,r)
            F.Subtract(F.Times(inverse, F.Subtract(F.Times(F.Csc(theta), F.D(f, z)), h)),
                F.D(h, r)),
            last);
      }
      return F.list(F.Subtract(F.Times(inverse, F.D(h, theta)), F.D(g, z)),
          F.Subtract(F.D(f, z), F.D(h, r)), last);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }


  /**
   *
   *
   * <pre>
   * Div({f1, f2, f3,...},{x1, x2, x3,...})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * compute the divergence.
   *
   * </blockquote>
   *
   * <p>
   * See:<br>
   *
   * <ul>
   * <li><a href="http://en.wikipedia.org/wiki/Divergence">Wikipedia - Divergence</a>
   * </ul>
   *
   * <h3>Examples</h3>
   *
   * <pre>
   * &gt;&gt; Div({x^2, y^3},{x, y})
   * 2*x+3*y^2
   * </pre>
   */
  private static final class Div extends AbstractFunctionEvaluator {

    // CPD-OFF closed-form formulas per coordinate system
    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // if (ast.arg1().isListOfLists()) {
      // return ast.arg1().mapThread(ast, 1);
      // }
      if (ast.arg2().isList()) {
        IExpr normal = ast.arg1().normal(false);
        if (normal.isList()) {
          IAST list = (IAST) normal;
          IntArrayList dimensions = LinearAlgebraUtil.dimensions(list);
          if (dimensions.size() > 2 || dimensions.size() == 0) {
            return F.NIL;
          }
          IAST variables = (IAST) ast.arg2();
          if (dimensions.getInt(0) != variables.argSize()) {
            // There is no `1`-dimensional `2` for the `3`-dimensional vector `4`.
            return Errors.printMessage(S.Div, "ndimv", F.List(F.ZZ(variables.argSize()),
                F.stringx("divergence"), F.ZZ(list.argSize()), list), engine);
          }
          Metric metric = Metric.CARTESIAN;
          if (ast.isAST3()) {
            final String metricStr = chartName(ast.arg3(), variables.argSize());
            final int numberOfVars = variables.argSize();
            if (metricStr.equalsIgnoreCase("polar")) {
              metric = Metric.POLAR;
              if (dimensions.size() == 1) {
                if (!fitsMetric(S.Div, "Polar", 2, numberOfVars, dimensions, engine)) {
                  return F.NIL;
                }
                IExpr f = list.arg1();
                IExpr g = list.arg2();
                IExpr x = variables.arg1();
                IExpr y = variables.arg2();
                // (f+D(g,y))/x+D(f,x)
                return engine
                    .evaluate(F.Plus(F.Times(F.Power(x, F.CN1), F.Plus(f, F.D(g, y))), F.D(f, x)));
              }
              if (dimensions.size() == 2) {
                if (!fitsMetric(S.Div, "Polar", 2, numberOfVars, dimensions, engine)) {
                  return F.NIL;
                }
                // 2x2 matrix
                IExpr f = list.getPart(1, 1);
                IExpr g = list.getPart(1, 2);
                IExpr h = list.getPart(2, 1);
                IExpr i = list.getPart(2, 2);

                IExpr x = variables.arg1();
                IExpr y = variables.arg2();

                // (f-i+D(g,y))/x+D(f,x)

                IExpr r1 = F.Plus(F.Times(F.Power(x, F.CN1), F.Plus(f, F.Negate(i), F.D(g, y))),
                    F.D(f, x));

                // (g+h+D(i,y))/x+D(h,x)
                IExpr r2 = F.Plus(F.Times(F.Power(x, F.CN1), F.Plus(g, h, F.D(i, y))), F.D(h, x));

                return F.List(r1, r2);
              }


              return F.NIL;
            } else if (metricStr.equalsIgnoreCase("cylindrical")) {

              if (dimensions.size() == 1) {
                metric = Metric.CYLINDRICAL;
                if (!fitsMetric(S.Div, "Cylindrical", 3, numberOfVars, dimensions, engine)) {
                  return F.NIL;
                }
                IExpr f = list.arg1();
                IExpr g = list.arg2();
                IExpr h = list.arg3();
                IExpr x = variables.arg1();
                IExpr y = variables.arg2();
                IExpr z = variables.arg3();

                // D(h,z)+(f+D(g,y))/x+D(f,x)
                return F.Plus(F.D(h, z), F.Times(F.Power(x, F.CN1), F.Plus(f, F.D(g, y))),
                    F.D(f, x));
              }
              if (dimensions.size() == 2) {
                metric = Metric.CYLINDRICAL;
                if (!fitsMetric(S.Div, "Cylindrical", 3, numberOfVars, dimensions, engine)) {
                  return F.NIL;
                }
                // 3x3 matrix
                IExpr f = list.getPart(1, 1);
                IExpr g = list.getPart(1, 2);
                IExpr h = list.getPart(1, 3);
                IExpr i = list.getPart(2, 1);
                IExpr j = list.getPart(2, 2);
                IExpr k = list.getPart(2, 3);
                IExpr l = list.getPart(3, 1);
                IExpr m = list.getPart(3, 2);
                IExpr n = list.getPart(3, 3);

                IExpr x = variables.arg1();
                IExpr y = variables.arg2();
                IExpr z = variables.arg3();

                // D(h,z)+(f-j+D(g,y))/x+D(f,x)
                IExpr r1 = F.Plus(F.D(h, z),
                    F.Times(F.Power(x, F.CN1), F.Plus(f, F.Negate(j), F.D(g, y))), F.D(f, x));


                // D(k,z)+(g+i+D(j,y))/x+D(i,x)
                IExpr r2 = F.Plus(F.D(k, z), F.Times(F.Power(x, F.CN1), F.Plus(g, i, F.D(j, y))),
                    F.D(i, x));

                // D(n,z)+(l+D(m,y))/x+D(l,x)
                IExpr r3 =
                    F.Plus(F.D(n, z), F.Times(F.Power(x, F.CN1), F.Plus(l, F.D(m, y))), F.D(l, x));

                return F.List(r1, r2, r3);
              }

              return F.NIL;
            } else if (metricStr.equalsIgnoreCase("spherical")) {

              if (dimensions.size() == 1) {
                metric = Metric.SPHERICAL;
                if (!fitsMetric(S.Div, "Spherical", 3, numberOfVars, dimensions, engine)) {
                  return F.NIL;
                }
                IExpr f = list.arg1();
                IExpr g = list.arg2();
                IExpr h = list.arg3();
                IExpr x = variables.arg1();
                IExpr y = variables.arg2();
                IExpr z = variables.arg3();

                // (Csc(y)*(Cos(y)*g+f*Sin(y)+D(h,z)))/x+(f+D(g,y))/x+D(f,x)
                return F.Plus(
                    F.Times(F.Power(x, F.CN1), F.Csc(y),
                        F.Plus(F.Times(F.Cos(y), g), F.Times(f, F.Sin(y)), F.D(h, z))),
                    F.Times(F.Power(x, F.CN1), F.Plus(f, F.D(g, y))), F.D(f, x));
              }
              if (dimensions.size() == 2) {
                metric = Metric.SPHERICAL;
                if (!fitsMetric(S.Div, "Spherical", 3, numberOfVars, dimensions, engine)) {
                  return F.NIL;
                }
                // 3x3 matrix
                IExpr f = list.getPart(1, 1);
                IExpr g = list.getPart(1, 2);
                IExpr h = list.getPart(1, 3);
                IExpr i = list.getPart(2, 1);
                IExpr j = list.getPart(2, 2);
                IExpr k = list.getPart(2, 3);
                IExpr l = list.getPart(3, 1);
                IExpr m = list.getPart(3, 2);
                IExpr n = list.getPart(3, 3);

                IExpr x = variables.arg1();
                IExpr y = variables.arg2();
                IExpr z = variables.arg3();

                // (Csc(y)*(Cos(y)*g+f*Sin(y)-n*Sin(y)+D(h,z)))/x+(f-j+D(g,y))/x+D(f,x)
                IExpr r1 = F.Plus(
                    F.Times(F.Power(x, F.CN1), F.Csc(y),
                        F.Plus(F.Times(F.Cos(y), g), F.Times(f, F.Sin(y)),
                            F.Times(F.CN1, n, F.Sin(y)), F.D(h, z))),
                    F.Times(F.Power(x, F.CN1), F.Plus(f, F.Negate(j), F.D(g, y))), F.D(f, x));


                // ((Cos(y)*j-n*Cos(y)+i*Sin(y)+D(k,z)*k)*Csc(y))/x+(g+i+D(j,y))/x+D(i,x)
                IExpr r2 =
                    F.Plus(
                        F.Times(
                            F.Plus(F.Times(F.Cos(y), j), F.Times(F.CN1, n, F.Cos(y)),
                                F.Times(i, F.Sin(y)), F.Times(F.D(k, z), k)),
                            F.Power(x, F.CN1), F.Csc(y)),
                        F.Times(F.Power(x, F.CN1), F.Plus(g, i, F.D(j, y))), F.D(i, x));

                // (Csc(y)*(Cos(y)*k+Cos(y)*m+h*Sin(y)+l*Sin(y)+D(n,z)))/x+(l+D(m,y))/x+D(l,x)
                IExpr r3 = F.Plus(
                    F.Times(F.Power(x, F.CN1), F.Csc(y),
                        F.Plus(F.Times(F.Cos(y), k), F.Times(F.Cos(y), m), F.Times(h, F.Sin(y)),
                            F.Times(l, F.Sin(y)), F.D(n, z))),
                    F.Times(F.Power(x, F.CN1), F.Plus(l, F.D(m, y))), F.D(l, x));

                return F.List(r1, r2, r3);
              }

              return F.NIL;
            }
          }

          if (metric == Metric.CARTESIAN) {
            if (ast.arg1().isListOfLists()) {
              return ast.arg1().mapThread(ast, 1);
            }
            if (dimensions.size() == 1) {
              int size = list.size();
              IASTAppendable divergenceValue = F.PlusAlloc(size);
              return divergenceValue.appendArgs(size, i -> F.D(list.get(i), variables.get(i)));
            }
          }
        } else {
          // The scalar expression `1` does not have a `2`.
          return Errors.printMessage(S.Div, "sclr", F.List(ast.arg1(), F.stringx("divergence")),
              engine);
        }
      }

      return F.NIL;
    }
    // CPD-ON

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }


  /**
   * <pre>
   * <code>Grad(function, list-of-variables)
   * </code>
   * </pre>
   * 
   * <p>
   * gives the gradient of the function.
   * </p>
   * 
   * <pre>
   * <code>Grad({f1, f2,...},  {v1, v2,...)
   * </code>
   * </pre>
   * 
   * <p>
   * returns the Jacobian matrix for the vector of functions.
   * </p>
   * 
   * <p>
   * See:
   * </p>
   * <ul>
   * <li><a href="https://en.wikipedia.org/wiki/Gradient">Wikipedia - Gradient</a></li>
   * </ul>
   * <h3>Examples</h3>
   * 
   * <pre>
   * <code>&gt;&gt; Grad(2*x+3*y^2-Sin(z), {x, y, z})
   * {2,6*y,-Cos(z)}
   * </code>
   * </pre>
   * <p>
   * Create a Jacobian matrix:
   * </p>
   * 
   * <pre>
   * <code>&gt;&gt; Grad({f(x, y),g(x,y)}, {x, y})
   * {{Derivative(1,0)[f][x,y],Derivative(0,1)[f][x,y]},{Derivative(1,0)[g][x,y],Derivative(0,1)[g][x,y]}}
   * </code>
   * </pre>
   */
  private static final class Grad extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg2().isList() && ast.arg2().size() > 1) {
        final IExpr arg1 = ast.arg1();
        final IAST variables = (IAST) ast.arg2();

        // the Cartesian chart is the default
        final boolean chart = ast.isAST3()
            && metric(ast.arg3(), variables.argSize()) != Metric.CARTESIAN;
        if (!chart && arg1.isSparseArray() && ((ISparseArray) arg1).getDimension().length > 1) {
          // the index of the derivative is the last one, as for a vector
          return F.D(arg1, F.list(variables));
        }
        final IExpr function = arg1.isSparseArray() ? arg1.normal(false) : arg1;
        if (function.isList()) {
          IAST list = (IAST) function;
          IntArrayList dimensions = LinearAlgebraUtil.dimensions(list);
          if (dimensions.size() > 2 || dimensions.size() == 0) {
            return F.NIL;
          }
          if (chart) {
            final String metricStr = chartName(ast.arg3(), variables.argSize());
            return grad3(list, metricStr, dimensions, variables, engine);
          }
          if (dimensions.size() == 1 && dimensions.getInt(0) > 0) {
            // create jacobian matrix
            return F.Outer.of(engine, S.D, function, variables);
          }
          return F.NIL;
        } else {
          if (chart) {
            final String metricStr = chartName(ast.arg3(), variables.argSize());
            return grad3Metric(function, metricStr, variables, engine);
          }
        }
        return F.mapList(variables, x -> F.D.of(engine, function, x));
      }

      return F.NIL;
    }

    private @AllowNIL IExpr grad3Metric(final IExpr function, final String metricStr, final IAST variables,
        EvalEngine engine) {
      Metric metric;
      final int numberOfVars = variables.argSize();
      if (metricStr.equalsIgnoreCase("polar")) {
        metric = Metric.POLAR;
        if (!fitsMetric(S.Grad, "Polar", 2, numberOfVars, null, engine)) {
          return F.NIL;
        }
        IExpr f = function;
        IExpr x = variables.arg1();
        IExpr y = variables.arg2();
        // {D(f,x),D(f,y)/x}
        return F.list(F.D(f, x), F.Times(F.Power(x, F.CN1), F.D(f, y)));
      }
      if (metricStr.equalsIgnoreCase("cylindrical")) {
        // CPD-OFF per-coordinate-system metric checks
        if (!fitsMetric(S.Grad, "Cylindrical", 3, numberOfVars, null, engine)) {
          return F.NIL;
        }
        IExpr f = function;
        IExpr x = variables.arg1();
        IExpr y = variables.arg2();
        IExpr z = variables.arg3();

        // {D(f,x),D(f,y)/x,D(f,z)}
        return F.list(F.D(f, x), F.Times(F.Power(x, F.CN1), F.D(f, y)), F.D(f, z));
        // CPD-ON
      }
      if (metricStr.equalsIgnoreCase("spherical")) {
        // CPD-OFF per-coordinate-system metric checks
        if (!fitsMetric(S.Grad, "Spherical", 3, numberOfVars, null, engine)) {
          return F.NIL;
        }
        IExpr f = function;
        IExpr x = variables.arg1();
        IExpr y = variables.arg2();
        IExpr z = variables.arg3();

        // {D(f,x),D(f,y)/x,(Csc(y)*D(f,z))/x}
        return F.list(F.D(f, x), F.Times(F.Power(x, F.CN1), F.D(f, y)),
        // CPD-ON
            F.Times(F.Power(x, F.CN1), F.Csc(y), F.D(f, z)));
      }
      return F.NIL;
    }

    // CPD-OFF closed-form formulas per coordinate system
    private @AllowNIL IExpr grad3(IAST list, final String metricStr, IntArrayList dimensions,
        final IAST variables, EvalEngine engine) {
      Metric metric;
      final int numberOfVars = variables.argSize();
      if (metricStr.equalsIgnoreCase("polar")) {
        metric = Metric.POLAR;
        if (dimensions.size() == 1) {
          if (!fitsMetric(S.Grad, "Polar", 2, numberOfVars, dimensions, engine)) {
            return F.NIL;
          }
          IExpr f = list.arg1();
          IExpr g = list.arg2();
          IExpr x = variables.arg1();
          IExpr y = variables.arg2();

          // {{D(f,x),(-g+D(f,y))/x},{D(g,x),(f+D(g,y))/x}}
          return F.list(
              F.list(F.D(f, x), F.Times(F.Power(x, F.CN1), F.Plus(F.Negate(g), F.D(f, y)))),
              F.list(F.D(g, x), F.Times(F.Power(x, F.CN1), F.Plus(f, F.D(g, y)))));
        }
        if (dimensions.size() == 2) {
          if (!fitsMetric(S.Grad, "Polar", 2, numberOfVars, dimensions, engine)) {
            return F.NIL;
          }
          // 2x2 matrix
          IExpr f = list.getPart(1, 1);
          IExpr g = list.getPart(1, 2);
          IExpr h = list.getPart(2, 1);
          IExpr i = list.getPart(2, 2);

          IExpr x = variables.arg1();
          IExpr y = variables.arg2();

          // {{{D(f,x),(-g-h+D(f,y))/x},{D(g,x),(f-i+D(g,y))/x}},{{D(h,x),(f-i+D(h,y))/x},{D(i,x),(g+h+D(i,y))/x}}}
          return F.list(
              F.list(
                  F.list(F.D(f, x),
                      F.Times(F.Power(x, F.CN1), F.Plus(F.Negate(g), F.Negate(h), F.D(f, y)))),
                  F.list(F.D(g, x), F.Times(F.Power(x, F.CN1), F.Plus(f, F.Negate(i), F.D(g, y))))),
              F.list(
                  F.list(F.D(h, x), F.Times(F.Power(x, F.CN1), F.Plus(f, F.Negate(i), F.D(h, y)))),
                  F.list(F.D(i, x), F.Times(F.Power(x, F.CN1), F.Plus(g, h, F.D(i, y))))));
        }

      } else if (metricStr.equalsIgnoreCase("cylindrical")) {

        if (dimensions.size() == 1) {
          metric = Metric.CYLINDRICAL;
          if (!fitsMetric(S.Grad, "Cylindrical", 3, numberOfVars, dimensions, engine)) {
            return F.NIL;
          }
          IExpr f = list.arg1();
          IExpr g = list.arg2();
          IExpr h = list.arg3();
          IExpr x = variables.arg1();
          IExpr y = variables.arg2();
          IExpr z = variables.arg3();

          // {{D(f,x),(-g+D(f,y))/x,D(f,z)},{D(g,x),(f+D(g,y))/x,D(g,z)},{D(h,x),D(h,y)/x,D(h,z)}}
          return F.list(
              F.list(F.D(f, x), F.Times(F.Power(x, F.CN1), F.Plus(F.Negate(g), F.D(f, y))),
                  F.D(f, z)),
              F.list(F.D(g, x), F.Times(F.Power(x, F.CN1), F.Plus(f, F.D(g, y))), F.D(g, z)),
              F.list(F.D(h, x), F.Times(F.Power(x, F.CN1), F.D(h, y)), F.D(h, z)));

        }
        if (dimensions.size() == 2) {
          metric = Metric.CYLINDRICAL;
          if (!fitsMetric(S.Grad, "Cylindrical", 3, numberOfVars, dimensions, engine)) {
            return F.NIL;
          }
          // 3x3 matrix
          IExpr f = list.getPart(1, 1);
          IExpr g = list.getPart(1, 2);
          IExpr h = list.getPart(1, 3);
          IExpr i = list.getPart(2, 1);
          IExpr j = list.getPart(2, 2);
          IExpr k = list.getPart(2, 3);
          IExpr l = list.getPart(3, 1);
          IExpr m = list.getPart(3, 2);
          IExpr n = list.getPart(3, 3);

          IExpr x = variables.arg1();
          IExpr y = variables.arg2();
          IExpr z = variables.arg3();

          // {{D(f,x),(-g-i+D(f,y))/x,D(f,z)},{D(g,x),(f-j+D(g,y))/x,D(g,z)},{D(h,x),(-k+D(h,y))/x,D(h,z)}}
          IExpr r1 = F.list(F.list(F.D(f, x),
              F.Times(F.Power(x, F.CN1), F.Plus(F.Negate(g), F.Negate(i), F.D(f, y))), F.D(f, z)),
              F.list(F.D(g, x), F.Times(F.Power(x, F.CN1), F.Plus(f, F.Negate(j), F.D(g, y))),
                  F.D(g, z)),
              F.list(F.D(h, x), F.Times(F.Power(x, F.CN1), F.Plus(F.Negate(k), F.D(h, y))),
                  F.D(h, z)));

          // {{D(i,x),(f-j+D(i,y))/x,D(i,z)},{D(j,x),(g+i+D(j,y))/x,D(j,z)},{D(k,x),(h+D(k,y))/x,D(k,z)}}
          IExpr r2 = F.list(
              F.list(F.D(i, x), F.Times(F.Power(x, F.CN1), F.Plus(f, F.Negate(j), F.D(i, y))),
                  F.D(i, z)),
              F.list(F.D(j, x), F.Times(F.Power(x, F.CN1), F.Plus(g, i, F.D(j, y))), F.D(j, z)),
              F.list(F.D(k, x), F.Times(F.Power(x, F.CN1), F.Plus(h, F.D(k, y))), F.D(k, z)));


          // {{D(l,x),(-m+D(l,y))/x,D(l,z)},{D(m,x),(l+D(m,y))/x,D(m,z)},{D(n,x),D(n,y)/x,D(n,z)}}
          IExpr r3 = F.list(
              F.list(F.D(l, x), F.Times(F.Power(x, F.CN1), F.Plus(F.Negate(m), F.D(l, y))),
                  F.D(l, z)),
              F.list(F.D(m, x), F.Times(F.Power(x, F.CN1), F.Plus(l, F.D(m, y))), F.D(m, z)),
              F.list(F.D(n, x), F.Times(F.Power(x, F.CN1), F.D(n, y)), F.D(n, z)));

          return F.List(r1, r2, r3);
        }

        return F.NIL;
      } else if (metricStr.equalsIgnoreCase("Spherical")) {

        if (dimensions.size() == 1) {
          metric = Metric.SPHERICAL;
          if (!fitsMetric(S.Grad, "Spherical", 3, numberOfVars, dimensions, engine)) {
            return F.NIL;
          }
          IExpr f = list.arg1();
          IExpr g = list.arg2();
          IExpr h = list.arg3();
          IExpr x = variables.arg1();
          IExpr y = variables.arg2();
          IExpr z = variables.arg3();

          // {{D(f,x),(-g+D(f,y))/x,(Csc(y)*(-h*Sin(y)+D(f,z)))/x},{D(g,x),(f+D(g,y))/x,(Csc(y)*(-Cos(y)*h+D(g,z)))/x},{D(h,x),D(h,y)/x,(Csc(y)*(Cos(y)*g+f*Sin(y)+D(h,z)))/x}}
          return F.list(
              F.list(F.D(f, x), F.Times(F.Power(x, F.CN1), F.Plus(F.Negate(g), F.D(f, y))),
                  F.Times(F.Power(x, F.CN1), F.Csc(y),
                      F.Plus(F.Times(F.CN1, h, F.Sin(y)), F.D(f, z)))),
              F.list(F.D(g, x), F.Times(F.Power(x, F.CN1), F.Plus(f, F.D(g, y))),
                  F.Times(F.Power(x, F.CN1), F.Csc(y),
                      F.Plus(F.Times(F.CN1, F.Cos(y), h), F.D(g, z)))),
              F.list(F.D(h, x), F.Times(F.Power(x, F.CN1), F.D(h, y)), F.Times(F.Power(x, F.CN1),
                  F.Csc(y), F.Plus(F.Times(F.Cos(y), g), F.Times(f, F.Sin(y)), F.D(h, z)))));

        }
        if (dimensions.size() == 2) {
          metric = Metric.SPHERICAL;
          if (!fitsMetric(S.Grad, "Spherical", 3, numberOfVars, dimensions, engine)) {
            return F.NIL;
          }
          // 3x3 matrix
          IExpr f = list.getPart(1, 1);
          IExpr g = list.getPart(1, 2);
          IExpr h = list.getPart(1, 3);
          IExpr i = list.getPart(2, 1);
          IExpr j = list.getPart(2, 2);
          IExpr k = list.getPart(2, 3);
          IExpr l = list.getPart(3, 1);
          IExpr m = list.getPart(3, 2);
          IExpr n = list.getPart(3, 3);

          IExpr x = variables.arg1();
          IExpr y = variables.arg2();
          IExpr z = variables.arg3();

          // {{D(f,x),(-g-i+D(f,y))/x,(Csc(y)*(-h*Sin(y)-l*Sin(y)+D(f,z)))/x},{D(g,x),(f-j+D(g,y))/x,(Csc(y)*(-Cos(y)*h-m*Sin(y)+D(g,z)))/x},{D(h,x),(-k+D(h,y))/x,(Csc(y)*(Cos(y)*g+f*Sin(y)-n*Sin(y)+D(h,z)))/x}}
          IExpr r1 =
              F.list(
                  F.list(F.D(f, x),
                      F.Times(F.Power(x, F.CN1), F.Plus(F.Negate(g), F.Negate(i), F.D(f, y))),
                      F.Times(F.Power(x, F.CN1), F.Csc(y),
                          F.Plus(F.Times(F.CN1, h, F.Sin(y)), F.Times(F.CN1, l, F.Sin(y)),
                              F.D(f, z)))),
                  F.list(F.D(g, x), F.Times(F.Power(x, F.CN1), F.Plus(f, F.Negate(j), F.D(g, y))),
                      F.Times(F.Power(x, F.CN1), F.Csc(y),
                          F.Plus(F.Times(F.CN1, F.Cos(y), h), F.Times(F.CN1, m, F.Sin(y)),
                              F.D(g, z)))),
                  F.list(F.D(h, x), F.Times(F.Power(x, F.CN1), F.Plus(F.Negate(k), F.D(h, y))),
                      F.Times(F.Power(x, F.CN1), F.Csc(y), F.Plus(F.Times(F.Cos(y), g),
                          F.Times(f, F.Sin(y)), F.Times(F.CN1, n, F.Sin(y)), F.D(h, z)))));

          // {{D(i,x),(f-j+D(i,y))/x,(Csc(y)*(-Cos(y)*l-k*Sin(y)+D(i,z)))/x},{D(j,x),(g+i+D(j,y))/x,(Csc(y)*(-Cos(y)*k-m*Cos(y)+D(j,z)))/x},{D(k,x),(h+D(k,y))/x,(Csc(y)*(Cos(y)*j-n*Cos(y)+i*Sin(y)+D(k,z)))/x}}
          IExpr r2 =
              F.list(
                  F.list(F.D(i, x), F.Times(F.Power(x, F.CN1), F.Plus(f, F.Negate(j), F.D(i, y))),
                      F.Times(F.Power(x, F.CN1), F.Csc(y),
                          F.Plus(F.Times(F.CN1, F.Cos(y), l), F.Times(F.CN1, k, F.Sin(y)),
                              F.D(i, z)))),
                  F.list(F.D(j, x), F.Times(F.Power(x, F.CN1), F.Plus(g, i, F.D(j, y))),
                      F.Times(F.Power(x, F.CN1), F.Csc(y),
                          F.Plus(F.Times(F.CN1, F.Cos(y), k), F.Times(F.CN1, m, F.Cos(y)),
                              F.D(j, z)))),
                  F.list(F.D(k, x), F.Times(F.Power(x, F.CN1), F.Plus(h, F.D(k, y))),
                      F.Times(F.Power(x, F.CN1), F.Csc(y), F.Plus(F.Times(F.Cos(y), j),
                          F.Times(F.CN1, n, F.Cos(y)), F.Times(i, F.Sin(y)), F.D(k, z)))));

          // {{D(l,x),(-m+D(l,y))/x,(Csc(y)*(Cos(y)*i+f*Sin(y)-n*Sin(y)+D(l,z)))/x},{D(m,x),(l+D(m,y))/x,(Csc(y)*(Cos(y)*j-n*Cos(y)+g*Sin(y)+D(m,z)))/x},{D(n,x),D(n,y)/x,(Csc(y)*(Cos(y)*k+Cos(y)*m+h*Sin(y)+l*Sin(y)+D(n,z)))/x}}
          IExpr r3 = F.list(
              F.list(F.D(l, x), F.Times(F.Power(x, F.CN1), F.Plus(F.Negate(m), F.D(l, y))),
                  F.Times(F.Power(x, F.CN1), F.Csc(y),
                      F.Plus(F.Times(F.Cos(y), i), F.Times(f, F.Sin(y)),
                          F.Times(F.CN1, n, F.Sin(y)), F.D(l, z)))),
              F.list(F.D(m, x), F.Times(F.Power(x, F.CN1), F.Plus(l, F.D(m, y))),
                  F.Times(F.Power(x, F.CN1), F.Csc(y),
                      F.Plus(F.Times(F.Cos(y), j), F.Times(F.CN1, n, F.Cos(y)),
                          F.Times(g, F.Sin(y)), F.D(m, z)))),
              F.list(F.D(n, x), F.Times(F.Power(x, F.CN1), F.D(n, y)),
                  F.Times(F.Power(x, F.CN1), F.Csc(y),
                      F.Plus(F.Times(F.Cos(y), k), F.Times(F.Cos(y), m), F.Times(h, F.Sin(y)),
                          F.Times(l, F.Sin(y)), F.D(n, z)))));

          return F.list(r1, r2, r3);
        }

        return F.NIL;
      }
      return F.NIL;
    }
    // CPD-ON

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }
  }

  /**
   * <code>DiffusionPDETerm({u, {x1, x2, ...}}, c)</code> - the inactive diffusion operator
   * <code>-Div(c . Grad(u))</code>; a scalar coefficient <code>c</code> (default <code>1</code>)
   * stands for <code>c</code> times the identity matrix.
   */
  private static final class DiffusionPDETerm extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!ast.arg1().isList2()) {
        return F.NIL;
      }
      IExpr u = ast.arg1().first();
      IExpr variables = ast.arg1().second();
      IAST vars = variables.isList() ? (IAST) variables : F.list(variables);
      if (vars.isEmpty() || !vars.forAll(x -> x.isVariable())) {
        return F.NIL;
      }
      if (vars.forAll(x -> u.isFree(x))) {
        // u doesn't depend on the variables
        return F.C0;
      }
      if (!variables.isList()) {
        return F.NIL;
      }
      IExpr c = ast.argSize() >= 2 ? ast.arg2() : F.C1;
      int n = vars.argSize();
      IExpr matrix;
      int[] dimensions = c.isMatrix();
      if (dimensions != null) {
        if (dimensions[0] != n || dimensions[1] != n) {
          return F.NIL;
        }
        matrix = ((IAST) c).map(row -> ((IAST) row).map(F::Negate));
      } else if (c.isList()) {
        return F.NIL;
      } else {
        IExpr diagonal = F.Negate(c);
        matrix = F.matrix((i, j) -> i == j ? diagonal : F.C0, n, n);
      }
      IAST grad = F.binaryAST2(F.Inactive(S.Grad), u, vars);
      return F.binaryAST2(F.Inactive(S.Div),
          F.binaryAST2(S.Dot, engine.evaluate(matrix), grad), vars);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }
  }

  private static final class HessianMatrix extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.arg2().isList() && ast.arg2().size() > 1) {
        final IExpr arg1 = ast.arg1();
        final IAST variables = (IAST) ast.arg2();
        // D(f(x, y), {{x, y}, 2})
        return F.D(arg1, F.List(variables, F.C2));
      }

      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2;
    }
  }

  private static final class Laplacian extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // the components of a vector field, also if it is stored as an array object
      final IExpr arg1 = ast.arg1().isSparseArray() || ast.arg1().isNumericArray() //
          ? ast.arg1().normal(false)
          : ast.arg1();
      final IExpr arg2 = ast.arg2();

      if (arg2.isList()) {
        final IAST variables = (IAST) arg2;
        if (variables.isEmpty()) {
          return F.NIL;
        }
        Metric metric = Metric.CARTESIAN;
        if (ast.isAST3()) {
          metric = metric(ast.arg3(), variables.argSize());
          if (metric == Metric.UNDEFINED) {
            return F.NIL;
          }
        }

        if (metric == Metric.CARTESIAN && !arg1.isList()) {
          VariablesSet variablesSet = new VariablesSet(arg1);
          IASTAppendable newVariableList = F.ListAlloc(variables.size());
          for (int i = 1; i < variables.size(); i++) {
            if (variablesSet.contains(variables.get(i))) {
              newVariableList.append(variables.get(i));
            }
          }
          if (newVariableList.isEmpty()) {
            // The Laplacian of a constant evaluates to 0
            return F.C0;
          }
        }

        return laplacian(ast, engine, arg1, variables, metric);
      }
      return F.NIL;
    }

    private @AllowNIL IExpr laplacian(final IAST ast, EvalEngine engine, final IExpr arg1,
        final IAST variables, Metric metric) {
      final int numberOfVars = variables.argSize();
      switch (metric) {
        case CARTESIAN:
          if (arg1.isList()) {
            return arg1.mapThread(ast, 1);
          }
          return laplacianCartesian(arg1, variables);
        case POLAR:
          if (arg1.isList()) {
            if (arg1.argSize() != 2) {
              return vectorDimensionMessage(arg1, 2, engine);
            }
            if (!fitsMetric(S.Laplacian, "Polar", 2, numberOfVars, null, engine)) {
              return F.NIL;
            }
            return laplacianPolarVector((IAST) arg1, variables, engine);
          }
          if (!fitsMetric(S.Laplacian, "Polar", 2, numberOfVars, null, engine)) {
            return F.NIL;
          }
          return laplacianPolar(arg1, variables);
        case CYLINDRICAL:
          if (arg1.isList()) {
            if (arg1.argSize() != 3) {
              return vectorDimensionMessage(arg1, 3, engine);
            }
            if (!fitsMetric(S.Laplacian, "Cylindrical", 3, numberOfVars, null, engine)) {
              return F.NIL;
            }
            return laplacianCylindricalVector((IAST) arg1, variables, engine);
          }
          if (!fitsMetric(S.Laplacian, "Cylindrical", 3, numberOfVars, null, engine)) {
            return F.NIL;
          }
          return laplacianCylindrical(arg1, variables);
        case SPHERICAL:
          if (arg1.isList()) {
            if (arg1.argSize() != 3) {
              return vectorDimensionMessage(arg1, 3, engine);
            }
            if (!fitsMetric(S.Laplacian, "Spherical", 3, numberOfVars, null, engine)) {
              return F.NIL;
            }
            return laplacianSphericalVector((IAST) arg1, variables, engine);
          }
          if (!fitsMetric(S.Laplacian, "Spherical", 3, numberOfVars, null, engine)) {
            return F.NIL;
          }
          return laplacianSpherical(arg1, variables);
        default:
          break;
      }
      return F.NIL;
    }

    // CPD-OFF closed-form formulas per coordinate system
    private static IExpr laplacianSphericalVector(IAST vector, final IAST variables,
        EvalEngine engine) {
      IExpr f = vector.arg1();
      IExpr g = vector.arg2();
      IExpr h = vector.arg3();
      IExpr x = variables.arg1();
      IExpr y = variables.arg2();
      IExpr z = variables.arg3();

      // (-(f+D(g,y))/x+(-D(g,y)+D(f,{y,2}))/x+D(f,x))/x+(Csc(y)*(-(Cos(y)*g+f*Sin(y)+D(h,z))/x+(Csc(y)*(-Sin(y)*D(h,z)+D(f,{z,2})))/x+(Cos(y)*(-g+D(f,y)))/x+Sin(y)*D(f,x)))/x+D(f,{x,2})
      IExpr result1 =
          engine.evaluate(F.Plus(
              F.Times(F.Power(x, F.CN1),
                  F.Plus(F.Times(F.CN1, F.Power(x, F.CN1), F.Plus(f, F.D(g, y))),
                      F.Times(F.Power(x, F.CN1),
                          F.Plus(F.Negate(F.D(g, y)), F.D(f, F.list(y, F.C2)))),
                      F.D(f, x))),
              F.Times(F.Power(x, F.CN1), F.Csc(y),
                  F.Plus(
                      F.Times(F.CN1, F.Power(x, F.CN1),
                          F.Plus(F.Times(F.Cos(y), g), F.Times(f, F.Sin(y)), F.D(h, z))),
                      F.Times(F.Power(x, F.CN1), F.Csc(y),
                          F.Plus(F.Times(F.CN1, F.Sin(y), F.D(h, z)), F.D(f, F.list(z, F.C2)))),
                      F.Times(F.Power(x, F.CN1), F.Cos(y), F.Plus(F.Negate(g), F.D(f, y))),
                      F.Times(F.Sin(y), F.D(f, x)))),
              F.D(f, F.list(x, F.C2))));

      // ((-g+D(f,y))/x+(D(f,y)+D(g,{y,2}))/x+D(g,x))/x+(Csc(y)*((-Cot(y)*(Cos(y)*g+f*Sin(y)+D(h,z)))/x+(Csc(y)*(-Cos(y)*D(h,z)+D(g,{z,2})))/x+(Cos(y)*(f+D(g,y)))/x+Sin(y)*D(g,x)))/x+D(g,{x,2})
      IExpr result2 =
          engine
              .evaluate(
                  F.Plus(
                      F.Times(F.Power(x, F.CN1),
                          F.Plus(F.Times(F.Power(x, F.CN1), F.Plus(F.Negate(g), F.D(f, y))),
                              F.Times(F.Power(x, F.CN1),
                                  F.Plus(F.D(f, y), F.D(g, F.list(y, F.C2)))),
                              F.D(g, x))),
                      F.Times(
                          F.Power(x, F.CN1), F.Csc(y), F
                              .Plus(
                                  F.Times(F.CN1, F.Power(x, F.CN1), F.Cot(y),
                                      F.Plus(F.Times(F.Cos(y), g), F.Times(f, F.Sin(y)),
                                          F.D(h, z))),
                                  F.Times(F.Power(x, F.CN1), F.Csc(y),
                                      F.Plus(F.Times(F.CN1, F.Cos(y), F.D(h, z)),
                                          F.D(g, F.list(z, F.C2)))),
                                  F.Times(F.Power(x, F.CN1), F.Cos(y), F.Plus(f, F.D(g, y))),
                                  F.Times(F.Sin(y), F.D(g, x)))),
                      F.D(g, F.list(x, F.C2))));

      // (D(h,{y,2})/x+D(h,x))/x+(Csc(y)*((-h*Sin(y)+D(f,z))/x+(Cot(y)*(-Cos(y)*h+D(g,z)))/x+(Csc(y)*(Sin(y)*D(f,z)+Cos(y)*D(g,z)+D(h,{z,2})))/x+(Cos(y)*D(h,y))/x+Sin(y)*D(h,x)))/x+D(h,{x,2})
      IExpr result3 = engine.evaluate(F.Plus(
          F.Times(F.Power(x, F.CN1),
              F.Plus(F.Times(F.Power(x, F.CN1), F.D(h, F.list(y, F.C2))), F.D(h, x))),
          F.Times(F.Power(x, F.CN1), F.Csc(y), F.Plus(
              F.Times(F.Power(x, F.CN1), F.Plus(F.Times(F.CN1, h, F.Sin(y)), F.D(f, z))),
              F.Times(F.Power(x, F.CN1), F.Cot(y), F.Plus(F.Times(F.CN1, F.Cos(y), h), F.D(g, z))),
              F.Times(F.Power(x, F.CN1), F.Csc(y),
                  F.Plus(F.Times(F.Sin(y), F.D(f, z)), F.Times(F.Cos(y), F.D(g, z)),
                      F.D(h, F.list(z, F.C2)))),
              F.Times(F.Power(x, F.CN1), F.Cos(y), F.D(h, y)), F.Times(F.Sin(y), F.D(h, x)))),
          F.D(h, F.list(x, F.C2))));

      return F.List(result1, result2, result3);
    }

    private static IExpr laplacianCylindricalVector(IAST vector, final IAST variables,
        EvalEngine engine) {
      IExpr f = vector.arg1();
      IExpr g = vector.arg2();
      IExpr h = vector.arg3();
      IExpr x = variables.arg1();
      IExpr y = variables.arg2();
      IExpr z = variables.arg3();

      // D(f,{z,2})+(-(f+D(g,y))/x+(-D(g,y)+D(f,{y,2}))/x+D(f,x))/x+D(f,{x,2})
      IExpr result1 =
          engine.evaluate(F.Plus(F.D(f, F.list(z, F.C2)),
              F.Times(F.Power(x, F.CN1),
                  F.Plus(F.Times(F.CN1, F.Power(x, F.CN1), F.Plus(f, F.D(g, y))),
                      F.Times(F.Power(x, F.CN1),
                          F.Plus(F.Negate(F.D(g, y)), F.D(f, F.list(y, F.C2)))),
                      F.D(f, x))),
              F.D(f, F.list(x, F.C2))));

      // D(g,{z,2})+((-g+D(f,y))/x+(D(f,y)+D(g,{y,2}))/x+D(g,x))/x+D(g,{x,2})
      IExpr result2 = engine.evaluate(F.Plus(F.D(g, F.list(z, F.C2)), F.Times(F.Power(x, F.CN1),
          F.Plus(F.Times(F.Power(x, F.CN1), F.Plus(F.Negate(g), F.D(f, y))),
              F.Times(F.Power(x, F.CN1), F.Plus(F.D(f, y), F.D(g, F.list(y, F.C2)))), F.D(g, x))),
          F.D(g, F.list(x, F.C2))));

      // D(h,{z,2})+(D(h,{y,2})/x+D(h,x))/x+D(h,{x,2})
      IExpr result3 = engine.evaluate(F.Plus(F.D(h, F.list(z, F.C2)),
          F.Times(F.Power(x, F.CN1),
              F.Plus(F.Times(F.Power(x, F.CN1), F.D(h, F.list(y, F.C2))), F.D(h, x))),
          F.D(h, F.list(x, F.C2))));

      return F.List(result1, result2, result3);
    }
    // CPD-ON

    private static IExpr laplacianPolarVector(final IAST vector, final IAST variables,
        EvalEngine engine) {
      IExpr f = vector.arg1();
      IExpr g = vector.arg2();
      IExpr r = variables.arg1();
      IExpr t = variables.arg2();

      // (-(f+D(g,t))/r+(-D(g,t)+D(f,{t,2}))/r+D(f,r))/r+D(f,{r,2})
      IExpr result1 =
          engine.evaluate(F.Plus(
              F.Times(F.Power(r, F.CN1),
                  F.Plus(F.Times(F.CN1, F.Power(r, F.CN1), F.Plus(f, F.D(g, t))),
                      F.Times(F.Power(r, F.CN1),
                          F.Plus(F.Negate(F.D(g, t)), F.D(f, F.list(t, F.C2)))),
                      F.D(f, r))),
              F.D(f, F.list(r, F.C2))));

      // ((-g+D(f,t))/r+(D(f,t)+D(g,{t,2}))/r+D(g,r))/r+D(g,{r,2})
      IExpr result2 =
          engine
              .evaluate(
                  F.Plus(
                      F.Times(F.Power(r, F.CN1),
                          F.Plus(F.Times(F.Power(r, F.CN1), F.Plus(F.Negate(g), F.D(f, t))),
                              F.Times(F.Power(r, F.CN1),
                                  F.Plus(F.D(f, t), F.D(g, F.list(t, F.C2)))),
                              F.D(g, r))),
                      F.D(g, F.list(r, F.C2))));

      return F.List(result1, result2);
    }

    /**
     * Return the Laplacian in polar coordinates.
     * 
     * @param f the function
     * @param variables the list of variables which is assumed to have 2 variables
     * @return
     */
    private static IExpr laplacianPolar(IExpr f, IAST variables) {
      IExpr r = variables.arg1();
      IExpr t = variables.arg2();

      // (D(f,{t,2})/r + D(f,r))/r + D(f,{r,2})
      return F.Plus(F.Divide(F.Plus(F.Divide(F.D(f, F.List(t, F.C2)), r), F.D(f, r)), r),
          F.D(f, F.List(r, F.C2)));
    }

    /**
     * Return the Laplacian in spherical coordinates.
     * 
     * @param f the function
     * @param variables the list of variables which is assumed to have 3 variables
     * @return
     */
    private static IExpr laplacianSpherical(IExpr f, IAST variables) {
      IExpr x = variables.arg1();
      IExpr y = variables.arg2();
      IExpr z = variables.arg3();

      // (D(f,{y,2})/x+D(f,x))/x+(Csc(y)*((Csc(y)*D(f,{z,2}))/x+(Cos(y)*D(f,y))/x+Sin(y)*D(f,x)))/x+D(f,{x,2})
      return F.Plus(
          F.Times(F.Power(x, F.CN1),
              F.Plus(F.Times(F.Power(x, F.CN1), F.D(f, F.list(y, F.C2))), F.D(f, x))),
          F.Times(F.Power(x, F.CN1), F.Csc(y),
              F.Plus(F.Times(F.Power(x, F.CN1), F.Csc(y), F.D(f, F.list(z, F.C2))),
                  F.Times(F.Power(x, F.CN1), F.Cos(y), F.D(f, y)), F.Times(F.Sin(y), F.D(f, x)))),
          F.D(f, F.list(x, F.C2)));
    }

    /**
     * Return the Laplacian in cylindrical coordinates.
     * 
     * @param f the function
     * @param variables the list of variables which is assumed to have 3 variables
     * @return
     */
    private static IExpr laplacianCylindrical(IExpr f, IAST variables) {
      IExpr r = variables.arg1();
      IExpr t = variables.arg2();
      IExpr z = variables.arg3();

      // D(f,{z,2}) + (D(f,{t,2})/r + D(f,r))/r + D(f,{r,2})
      return F.Plus(//
          F.D(f, F.List(z, F.C2)), //
          F.Divide(F.Plus(//
              F.Divide(F.D(f, F.List(t, F.C2)), r), //
              F.D(f, r)), r), //
          F.D(f, F.List(r, F.C2)));
    }

    /**
     * Return the Laplacian in Cartesian coordinates.
     * 
     * @param f the function
     * @param variables the list of variables
     * @return
     */
    private static @AllowNIL IExpr laplacianCartesian(IExpr f, IAST variables) {
      VariablesSet variablesSet = new VariablesSet(f);
      IASTAppendable newVariableList = F.ListAlloc(variables.size());
      for (int i = 1; i < variables.size(); i++) {
        if (variablesSet.contains(variables.get(i))) {
          newVariableList.append(variables.get(i));
        }
      }
      if (newVariableList.size() <= 1) {
        return F.NIL;
      }
      IASTAppendable laplacian = F.PlusAlloc(newVariableList.argSize());
      for (int i = 1; i < newVariableList.size(); i++) {
        laplacian.append(F.D(f, F.List(newVariableList.get(i), F.C2)));
      }
      return laplacian;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    // set status for partial support
    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }


  private static final class RotationMatrix extends LinearAlgebra.AbstractMatrixGenerator {

    @Override
    protected @AllowNIL IExpr generate(final IAST ast, EvalEngine engine) {
      IExpr theta = ast.arg1();
      if (ast.isAST1()) {
        if (theta.isList()) {
          // RotationMatrix({u, v}) - rotate `u` into the direction of `v`
          if (theta.argSize() != 2 || !theta.first().isList() || !theta.second().isList()) {
            // `1` is not a scalar or a list of two vectors.
            return Errors.printMessage(S.RotationMatrix, "inpf", F.List(theta), engine);
          }
          if (theta.first().argSize() != theta.second().argSize()) {
            // `1` and `2` must have the same length.
            return Errors.printMessage(S.RotationMatrix, "idim",
                F.List(theta.first(), theta.second()), engine);
          }
          return rotationMatrixPlane(F.NIL, theta, engine);
        }
        // [$ {{Cos(theta),-Sin(theta)},{Sin(theta),Cos(theta)}} $]
        return F.list(F.list(F.Cos(theta), F.Negate(F.Sin(theta))),
            F.list(F.Sin(theta), F.Cos(theta))); // $$;
      }
      if (ast.isAST2()) {
        IExpr arg2 = ast.arg2();
        if (arg2.isVector() == 3) {
          // RotationMatrix(theta, w) - rotate counterclockwise around the axis `w`
          if (((IAST) arg2.normal(false)).forAll(IExpr::isZero)) {
            // Direction vector `1` has zero magnitude.
            return Errors.printMessage(S.RotationMatrix, "idir", F.List(arg2), engine);
          }
          return rotationMatrix3D(theta, (IAST) arg2.normal(false), engine);
        }
        if (arg2.isList() && ((IAST) arg2).forAll(x -> !x.isList())) {
          // `1` is not a vector of length 3.
          return Errors.printMessage(S.RotationMatrix, "v3d", F.List(arg2), engine);
        }
        if (arg2.isList()) {
          // RotationMatrix(theta, {u, v}) - rotate in the plane spanned by `u` and `v`
          return rotationMatrixPlane(theta, arg2, engine);
        }
      }
      return F.NIL;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      super.setUp(newSymbol);
      newSymbol.putMessage(IPatternMatcher.SET, "inpf", F.stringx(Errors.ROTATIONMATRIX_INPF));
    }
  }

  /**
   * <pre>
   * EulerMatrix({alpha, beta, gamma})
   * EulerMatrix({alpha, beta, gamma}, {a, b, c})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the product of the rotation matrices around the coordinate axes <code>a, b, c</code>
   * (default <code>{3, 2, 3}</code>) by the angles <code>alpha, beta, gamma</code>.
   *
   * </blockquote>
   */
  private static final class EulerMatrix extends LinearAlgebra.AbstractMatrixGenerator {

    /** The rotation by <code>angle</code> around the coordinate axis <code>axis</code>. */
    private static IAST axisRotation(int axis, IExpr angle) {
      final IExpr cos = F.Cos(angle);
      final IExpr sin = F.Sin(angle);
      final int next = (axis + 1) % 3;
      final int last = (axis + 2) % 3;
      return F.matrix((i, j) -> {
        if (i == axis || j == axis) {
          return i == j ? F.C1 : F.C0;
        }
        if (i == j) {
          return cos;
        }
        return i == next && j == last ? F.Negate(sin) : sin;
      }, 3, 3);
    }

    @Override
    protected @AllowNIL IExpr generate(final IAST ast, EvalEngine engine) {
      IExpr angles = ast.arg1();
      int[] axes = ast.isAST2() ? eulerAxes(ast.arg2()) : DEFAULT_EULER_AXES;
      if (axes == null || angles.isVector() != 3) {
        return F.NIL;
      }
      IAST list = (IAST) angles.normal(false);
      return LinearAlgebraUtil.dotTogether(engine, axisRotation(axes[0], list.arg1()),
          axisRotation(axes[1], list.arg2()),
          axisRotation(axes[2], list.arg3()));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   * <pre>
   * EulerAngles(m)
   * EulerAngles(m, {a, b, c})
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the angles <code>{alpha, beta, gamma}</code> with
   * <code>m == EulerMatrix({alpha, beta, gamma}, {a, b, c})</code> for a numeric rotation matrix
   * <code>m</code>. The angle <code>beta</code> is in the interval <code>[0, Pi]</code> for
   * <code>a == c</code> and in <code>[-Pi/2, Pi/2]</code> otherwise; if the rotations around the
   * first and last axis cannot be separated <code>gamma</code> is <code>0</code>.
   *
   * </blockquote>
   */
  private static final class EulerAngles extends AbstractFunctionEvaluator {

    /** An expression below this limit is treated as zero. */
    private static final double ZERO_LIMIT = 1.0e-10;

    /** The sign of the cross product of the unit vectors of the two axes. */
    private static int crossSign(int axis1, int axis2) {
      return (axis2 + 3 - axis1) % 3 == 1 ? 1 : -1;
    }

    private static boolean isVanishing(IExpr expr, EvalEngine engine) {
      return Math.abs(engine.evalDouble(expr)) < ZERO_LIMIT;
    }

    /** The angle in the plane of the point <code>{x, y}</code>. */
    private static IExpr angle(int xSign, IExpr x, int ySign, IExpr y) {
      return F.ArcTan(F.Times(F.ZZ(xSign), x), F.Times(F.ZZ(ySign), y));
    }

    /** The angles for a sequence with the same first and last axis. */
    private static IAST properAngles(IAST m, int a, int b, EvalEngine engine) {
      final int k = 3 - a - b;
      final int signK = crossSign(b, a);
      final int signB = signK * crossSign(a, k);
      IExpr cosBeta = m.getPart(a + 1, a + 1);
      IExpr beta = engine.evaluate(F.ArcCos(F.Clip(cosBeta)));
      if (isVanishing(F.Sin(beta), engine)) {
        int flip = engine.evalDouble(cosBeta) < 0.0 ? -1 : 1;
        return F.List(angle(flip, m.getPart(k + 1, k + 1), flip * signB * signK,
            m.getPart(b + 1, k + 1)), beta, F.C0);
      }
      return F.List(
          angle(signK, m.getPart(k + 1, a + 1), signB, m.getPart(b + 1, a + 1)), beta,
          angle(-signK, m.getPart(a + 1, k + 1), signB, m.getPart(a + 1, b + 1)));
    }

    /** The angles for a sequence of three different axes. */
    private static IAST taitBryanAngles(IAST m, int a, int b, int c, EvalEngine engine) {
      final int sign = crossSign(b, c);
      IExpr beta =
          engine.evaluate(F.ArcSin(F.Clip(F.Times(F.ZZ(sign), m.getPart(a + 1, c + 1)))));
      if (isVanishing(F.Cos(beta), engine)) {
        return F.List(angle(1, m.getPart(b + 1, b + 1), sign, m.getPart(c + 1, b + 1)), beta,
            F.C0);
      }
      return F.List(angle(1, m.getPart(c + 1, c + 1), -sign, m.getPart(b + 1, c + 1)), beta,
          angle(1, m.getPart(a + 1, a + 1), -sign, m.getPart(a + 1, b + 1)));
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int[] dimensions = ast.arg1().isMatrix();
      int[] axes = ast.isAST2() ? eulerAxes(ast.arg2()) : DEFAULT_EULER_AXES;
      if (dimensions == null || dimensions[0] != 3 || dimensions[1] != 3 || axes == null
          || axes[0] == axes[1] || axes[1] == axes[2]) {
        return F.NIL;
      }
      IAST matrix = (IAST) ast.arg1().normal(false);
      if (!matrix.forAll(row -> ((IAST) row).forAll(x -> x.isNumericFunction()))) {
        return F.NIL;
      }
      IAST angles = axes[0] == axes[2] ? properAngles(matrix, axes[0], axes[1], engine)
          : taitBryanAngles(matrix, axes[0], axes[1], axes[2], engine);
      // angles of an inexact matrix which vanish are an exact 0
      return engine.evaluate(F.Chop(angles));
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /** The axes of the default rotation sequence <code>{3, 2, 3}</code>. */
  private static final int[] DEFAULT_EULER_AXES = {2, 1, 2};

  /**
   * The 0-based coordinate axes of a rotation sequence <code>{a, b, c}</code>.
   *
   * @return <code>null</code> if the list doesn't contain three of the values 1, 2 and 3
   */
  private static int[] eulerAxes(IExpr sequence) {
    if (!sequence.isList() || sequence.argSize() != 3) {
      return null;
    }
    int[] axes = new int[3];
    for (int i = 0; i < 3; i++) {
      axes[i] = ((IAST) sequence).get(i + 1).toIntDefault() - 1;
      if (axes[i] < 0 || axes[i] > 2) {
        return null;
      }
    }
    return axes;
  }

  /**
   * <pre>
   * CoordinateTransformData()
   * CoordinateTransformData("Polar" -&gt; "Cartesian", property)
   * CoordinateTransformData({{"Toroidal", {a}} -&gt; "Cartesian", "Euclidean", 3}, property, point)
   * </pre>
   *
   * <blockquote>
   *
   * <p>
   * gives the list of all transformations <code>{chart1 -&gt; chart2, metric, dimension}</code>
   * between the named coordinate charts, or the <code>property</code> <code>"Mapping"</code>,
   * <code>"MappingJacobian"</code> or <code>"MappingJacobianDeterminant"</code> of the
   * transformation of a chart to Cartesian coordinates or of the Cartesian coordinates to the
   * <code>"Polar", "Spherical", "Cylindrical"</code> coordinates, as a pure function of the
   * coordinate list or for the given <code>point</code>. See {@link CoordinateCharts}.
   *
   * </blockquote>
   */
  private static final class CoordinateTransformData extends AbstractFunctionEvaluator {

    /** The Euclidean norm of the first <code>n</code> elements of <code>point</code>. */
    private static IExpr norm(IAST point, int n) {
      return F.Sqrt(F.mapRange(S.Plus, 1, n + 1, i -> F.Sqr(point.get(i))));
    }

    /**
     * The transformation of the (not evaluated) coordinates of <code>p</code>. In a product the
     * trigonometric functions are in front of the coordinate.
     *
     * @return {@link F#NIL} if the transformation isn't known
     */
    private static IAST mapping(ChartSpec from, ChartSpec to, IAST p) {
      final String target = to.chart.name();
      if (target.equals(from.chart.name()) && to.parameters.equals(from.parameters)) {
        return p;
      }
      if (target.equals("Cylindrical") && from.chart.name().equals("Spherical")) {
        return F.List(F.Times(p.arg1(), F.Sin(p.arg2())), p.arg3(),
            F.Times(p.arg1(), F.Cos(p.arg2())));
      }
      if (target.equals("Spherical") && from.chart.name().equals("Cylindrical")) {
        return F.List(F.Sqrt(F.Plus(F.Sqr(p.arg1()), F.Sqr(p.arg3()))),
            F.ArcTan(p.arg3(), p.arg1()), p.arg2());
      }
      if (target.equals(CoordinateCharts.CARTESIAN)) {
        return from.toCartesian(p);
      }
      if (!from.chart.name().equals(CoordinateCharts.CARTESIAN)) {
        return F.NIL;
      }
      switch (target) {
        case "Polar":
          return F.List(norm(p, 2), F.ArcTan(p.arg1(), p.arg2()));
        case "Spherical":
          return F.List(norm(p, 3), F.ArcTan(p.arg3(), norm(p, 2)), F.ArcTan(p.arg1(), p.arg2()));
        case "Cylindrical":
          return F.List(norm(p, 2), F.ArcTan(p.arg1(), p.arg2()), p.arg3());
        default:
          return F.NIL;
      }
    }

    /** A chart of a transformation: its name with the parameters or the dimension. */
    private static final class ChartArgument {
      String name;
      IAST parameters;
      int dimension = -1;

      /**
       * Parse <code>"Name"</code>, or <code>{"Name", {p1, ...}}</code> if <code>withParameters</code>
       * is set, or <code>{"Name", dimension}</code> otherwise.
       *
       * @return <code>null</code> if the chart can't be parsed
       */
      static ChartArgument parse(IExpr chart, boolean withParameters) {
        ChartArgument result = new ChartArgument();
        if (chart.isString()) {
          result.name = chart.toString();
          return result;
        }
        if (chart.isList2() && chart.first().isString()) {
          result.name = chart.first().toString();
          if (withParameters && chart.second().isList()) {
            result.parameters = (IAST) chart.second();
            return result;
          }
          if (!withParameters) {
            result.dimension = chart.second().toIntDefault();
            if (result.dimension > 0) {
              return result;
            }
          }
        }
        return null;
      }
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        return CoordinateCharts.transformations();
      }
      if (ast.isAST1() && ast.arg1().isString("Properties")) {
        return PROPERTIES;
      }
      if (ast.argSize() < 2 || !ast.arg2().isString()) {
        return F.NIL;
      }
      IExpr systems = ast.arg1();
      IExpr metric = F.stringx(CoordinateCharts.EUCLIDEAN);
      int n = -1;
      final boolean fullForm =
          systems.isList() && systems.argSize() == 3 && systems.first().isRuleAST();
      if (fullForm) {
        // {chart1 -> chart2, metric, dimension}
        metric = systems.second();
        n = systems.last().toIntDefault();
        if (n <= 0) {
          return F.NIL;
        }
        systems = systems.first();
      }
      if (!systems.isRuleAST()) {
        return F.NIL;
      }
      ChartArgument source = ChartArgument.parse(systems.first(), fullForm);
      ChartArgument destination = ChartArgument.parse(systems.second(), fullForm);
      if (source == null || destination == null) {
        if (!fullForm) {
          for (IExpr chart : (IAST) systems) {
            if (chart.isList2() && chart.first().isString()
                && chart.second().toIntDefault() <= 0) {
              // Dimension specification `1` should be a positive integer.
              return Errors.printMessage(S.CoordinateTransformData, "dimb",
                  F.list(chart.second()), engine);
            }
          }
        }
        return F.NIL;
      }
      if (!fullForm) {
        n = dimension(n, source, metric);
        n = dimension(n, destination, metric);
        if (n < 0 && ast.isAST3() && ast.arg3().isVector() > 0) {
          n = ast.arg3().isVector();
        }
        if (n < 0 && CoordinateCharts.exists(source.name, metric)
            && CoordinateCharts.exists(destination.name, metric)) {
          // A map between `1` and `2` requires a dimension specification or an evaluation point.
          return Errors.printMessage(S.CoordinateTransformData, "dimm",
              F.list(F.stringx(source.name), F.stringx(destination.name)), engine);
        }
        if (n <= 0) {
          return F.NIL;
        }
      }
      final ChartSpec from = CoordinateCharts.chartSpec(source.name, source.parameters, metric, n);
      final ChartSpec to =
          CoordinateCharts.chartSpec(destination.name, destination.parameters, metric, n);
      if (from == null || to == null || (ast.isAST3() && ast.arg3().isVector() != n)) {
        return F.NIL;
      }
      final String property = ast.arg2().toString();
      if (ast.isAST2()) {
        if (property.equals("Properties")) {
          return PROPERTIES;
        }
        if (property.equals("StandardName")) {
          return F.list(F.Rule(systems.first(), systems.second()), metric, F.ZZ(n));
        }
      }
      final IAST target = ast.isAST3() ? (IAST) ast.arg3().normal(false)
          : F.mapRange(1, n + 1, i -> F.Part(F.Slot1, F.ZZ(i)));
      IExpr value;
      if (property.equals("Mapping")) {
        value = mapping(from, to, target);
      } else if (property.equals("MappingJacobian")
          || property.equals("MappingJacobianDeterminant")) {
        value = derivative(from, to, target, property.endsWith("Determinant"), engine);
      } else if (property.equals("InverseMappingJacobian")) {
        value = derivative(from, to, target, false, engine);
        if (value.isPresent()) {
          value = engine.evaluate(F.Simplify(F.Inverse(value)));
        }
      } else if (property.equals("OrthonormalBasisRotation")) {
        value = basisRotation(from, to, target, engine);
      } else if (PROPERTIES.contains(ast.arg2())) {
        return F.NIL;
      } else {
        // `1` is not a known property for `2`. Use `2`["Properties"] for a list of properties.
        return Errors.printMessage(S.CoordinateTransformData, "notprop",
            F.list(ast.arg2(), S.CoordinateTransformData), engine);
      }
      if (value.isNIL()) {
        return F.NIL;
      }
      return ast.isAST3() ? value : F.Function(value);
    }

    /**
     * The common dimension of the charts: the given one, or the only dimension in which a chart of
     * this name exists.
     *
     * @param n the dimension found so far or <code>-1</code>
     * @return <code>-1</code> if the dimension isn't determined; <code>0</code> if the dimensions
     *         differ
     */
    private static int dimension(int n, ChartArgument chart, IExpr metric) {
      int dimension = chart.dimension > 0 ? chart.dimension
          : CoordinateCharts.uniqueDimension(chart.name, metric);
      if (dimension <= 0 || n == 0) {
        return n;
      }
      return n < 0 || n == dimension ? dimension : 0;
    }

    private static final IAST PROPERTIES = F.List(F.stringx("InverseMappingJacobian"),
        F.stringx("Mapping"), F.stringx("MappingJacobian"),
        F.stringx("MappingJacobianDeterminant"), F.stringx("OrthonormalBasisRotation"),
        F.stringx("StandardName"));

    /**
     * The matrix whose element <code>(i, j)</code> is the inner product of the
     * <code>i</code>-th orthonormal basis vector of <code>from</code> and the <code>j</code>-th one
     * of <code>to</code> at the point with the coordinates <code>target</code> in
     * <code>from</code>.
     */
    private static @AllowNIL IExpr basisRotation(ChartSpec from, ChartSpec to, IAST target,
        EvalEngine engine) {
      final IAST point = mapping(from, to, target);
      if (point.isNIL()) {
        return F.NIL;
      }
      final IAST fromFrame = from.orthonormalFrame(target, engine);
      final IAST toFrame = to.orthonormalFrame(point, engine);
      if (fromFrame.isNIL() || toFrame.isNIL()) {
        return F.NIL;
      }
      final IExpr rotation = engine.evaluate(CoordinateCharts
          .arcTanQuotients(LinearAlgebraUtil.dotTogether(engine, F.Transpose(fromFrame), toFrame)));
      return engine.evaluate(F.Simplify(rotation));
    }

    /** The Jacobian of the mapping or its determinant at the coordinates <code>target</code>. */
    private static @AllowNIL IExpr derivative(ChartSpec from, ChartSpec to, IAST target,
        boolean determinant, EvalEngine engine) {
      IAST variables = F.mapRange(1, target.size(), i -> F.Dummy());
      IAST mapping = mapping(from, to, variables);
      if (mapping.isNIL()) {
        return F.NIL;
      }
      IExpr jacobian = F.D(mapping, F.list(variables));
      IExpr value = engine.evaluate(determinant ? F.Simplify(F.Det(jacobian)) : jacobian);
      return F.subst(value, x -> {
        int position = variables.indexOf(x);
        return position > 0 ? target.get(position) : F.NIL;
      });
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_3;
    }
  }

  /**
   * The common dimension of the two vectors of a <code>{u, v}</code> pair or <code>-1</code> if
   * <code>pair</code> isn't a list of two vectors with the same number of elements.
   *
   * @param pair the expression which should be tested
   */
  public static int vectorPairDimension(IExpr pair) {
    if (pair.isList2()) {
      int dim = pair.first().isVector();
      if (dim > 0 && pair.second().isVector() == dim) {
        return dim;
      }
    }
    return -1;
  }

  /**
   * The rotation matrix of a rotation by the angle <code>theta</code> in the plane spanned by the
   * two vectors of the <code>{u, v}</code> pair. A positive angle rotates from the direction of
   * <code>u</code> towards the direction of <code>v</code>; vectors orthogonal to that plane are
   * left fixed.
   *
   * <p>
   * In the orthonormal basis <code>{a, b}</code> of the plane the rotation acts as the matrix
   * <code>{{Cos(theta), -Sin(theta)}, {Sin(theta), Conjugate(Cos(theta))}}</code>, which is unitary
   * with determinant 1 because <code>Abs(Cos(theta))^2+Sin(theta)^2 == 1</code> holds for the
   * complex cosine <code>Conjugate(a).v/Norm(v)</code> and the real sine
   * <code>Norm(v-(Conjugate(a).v)*a)/Norm(v)</code>. For a given angle the cosine is used in both
   * diagonal entries, because a rotation angle is real.
   *
   * @param theta the rotation angle or {@link F#NIL} to rotate <code>u</code> into the direction of
   *        <code>v</code>
   * @param pair the <code>{u, v}</code> pair which spans the rotation plane
   * @param engine the evaluation engine
   * @return {@link F#NIL} if <code>pair</code> isn't a pair of vectors with the same number of
   *         elements, if one of them has zero magnitude, or if they don't span a plane
   */
  public static IAST rotationMatrixPlane(IExpr theta, IExpr pair, EvalEngine engine) {
    int dim = vectorPairDimension(pair);
    if (dim <= 0) {
      return F.NIL;
    }
    IAST u = (IAST) ((IAST) pair).arg1().normal(false);
    IAST v = (IAST) ((IAST) pair).arg2().normal(false);
    IExpr normU = engine.evaluate(F.Norm(u));
    if (normU.isZero()) {
      return F.NIL;
    }
    // the orthonormal basis {a, b} of the rotation plane; `b` is the direction of the component of
    // `v` which is orthogonal to `a`
    IAST a = (IAST) engine.evaluate(F.mapRange(0, dim, k -> F.Divide(u.get(k + 1), normU)));
    IExpr projection = engine.evaluate(
        F.mapRange(S.Plus, 0, dim, k -> F.Times(F.Conjugate(a.get(k + 1)), v.get(k + 1))));
    IAST w = (IAST) engine.evaluate(
        F.mapRange(0, dim, k -> F.Subtract(v.get(k + 1), F.Times(projection, a.get(k + 1)))));
    IExpr normW = engine.evaluate(F.Norm(w));

    IExpr cos;
    IExpr conjugatedCos;
    IExpr sin;
    if (theta.isPresent()) {
      cos = engine.evaluate(F.Cos(theta));
      // a rotation angle is real
      conjugatedCos = cos;
      sin = engine.evaluate(F.Sin(theta));
    } else {
      // rotate `u` into the direction of `v`: the cosine and the sine of the rotation angle are the
      // coordinates of the normalized `v` in the basis {a, b}. The sine is real and non negative,
      // the cosine is conjugated element wise instead of wrapping it into `Conjugate`
      IExpr normV = engine.evaluate(F.Norm(v));
      if (normV.isZero()) {
        return F.NIL;
      }
      cos = engine.evaluate(F.Divide(projection, normV));
      conjugatedCos = engine.evaluate(F.Divide(
          F.mapRange(S.Plus, 0, dim, k -> F.Times(a.get(k + 1), F.Conjugate(v.get(k + 1)))),
          normV));
      sin = engine.evaluate(F.Divide(normW, normV));
    }
    if (normW.isZero()) {
      // `v` is parallel to `u`, so the rotation plane isn't determined. The rotation by the angle 0
      // is the identity and in 2D the rotation by the angle Pi is the point reflection - both don't
      // depend on the plane
      if (cos.isOne()) {
        return F.mapRange(0, dim, i -> F.mapRange(0, dim, j -> i == j ? F.C1 : F.C0));
      }
      if (dim == 2 && cos.isMinusOne()) {
        return F.mapRange(0, 2, i -> F.mapRange(0, 2, j -> i == j ? F.CN1 : F.C0));
      }
      return F.NIL;
    }
    IAST b = (IAST) engine.evaluate(F.mapRange(0, dim, k -> F.Divide(w.get(k + 1), normW)));

    // KroneckerDelta(i,j) + Sin(theta)*(b_i*Conjugate(a_j)-a_i*Conjugate(b_j))
    // + (Cos(theta)-1)*a_i*Conjugate(a_j) + (Conjugate(Cos(theta))-1)*b_i*Conjugate(b_j)
    IExpr cosMinusOne = F.Subtract(cos, F.C1);
    IExpr conjugatedCosMinusOne = F.Subtract(conjugatedCos, F.C1);
    // a real cosine can be factored out of the two projectors, so that the terms of the plane
    // cancel each other in the entries outside of the plane
    boolean realCos = conjugatedCos.equals(cos);
    return F.mapRange(0, dim, i -> F.mapRange(0, dim, j -> {
      IExpr conjugatedA = F.Conjugate(a.get(j + 1));
      IExpr conjugatedB = F.Conjugate(b.get(j + 1));
      IExpr projectors = realCos //
          ? F.Times(cosMinusOne,
              F.Plus(F.Times(a.get(i + 1), conjugatedA), F.Times(b.get(i + 1), conjugatedB)))
          : F.Plus(F.Times(cosMinusOne, a.get(i + 1), conjugatedA),
              F.Times(conjugatedCosMinusOne, b.get(i + 1), conjugatedB));
      IExpr rotation = F.Plus(F.Times(sin, F.Subtract(F.Times(b.get(i + 1), conjugatedA), //
          F.Times(a.get(i + 1), conjugatedB))), projectors);
      return i == j ? F.Plus(F.C1, rotation) : rotation;
    }));
  }

  /**
   * The <code>3 x 3</code> matrix of a counterclockwise rotation by the angle <code>theta</code>
   * around the axis <code>axis</code>, see
   * <a href="https://en.wikipedia.org/wiki/Rodrigues%27_rotation_formula">Wikipedia - Rodrigues'
   * rotation formula</a>:
   * <code>KroneckerDelta(i,j)*Cos(theta) + (1-Cos(theta))*u_i*Conjugate(u_j) - Sin(theta)*Sum(LeviCivita(i,j,k)*u_k)</code>
   * for the normalized axis <code>u = axis/Norm(axis)</code>, so that the <code>axis</code> doesn't
   * have to be normalized.
   *
   * <p>
   * The entries are built as a single fraction over the squared norm, so that for example a
   * diagonal entry of <code>RotationMatrix(theta, {1,1,1})</code> is printed as
   * <code>1/3*(1+2*Cos(theta))</code> instead of <code>Cos(theta)+1/3*(1-Cos(theta))</code>.
   *
   * @param theta the rotation angle
   * @param axis the rotation axis; a vector with 3 elements
   * @param engine the evaluation engine
   * @return {@link F#NIL} if <code>axis</code> has zero magnitude
   */
  public static IAST rotationMatrix3D(IExpr theta, IAST axis, EvalEngine engine) {
    IExpr squaredNorm =
        engine.evaluate(F.mapRange(S.Plus, 0, 3, k -> F.Sqr(F.Abs(axis.get(k + 1)))));
    if (squaredNorm.isZero()) {
      return F.NIL;
    }
    IExpr norm = engine.evaluate(F.Sqrt(squaredNorm));
    IExpr cos = F.Cos(theta);
    IExpr sin = F.Sin(theta);
    IExpr oneMinusCos = F.Subtract(F.C1, cos);
    return F.mapRange(0, 3, i -> F.mapRange(0, 3, j -> {
      if (i == j) {
        // (Abs(axis_i)^2 + (squaredNorm-Abs(axis_i)^2)*Cos(theta)) / squaredNorm; the difference
        // cancels for an axis parallel to the `i`-th coordinate axis
        IExpr squaredComponent = F.Sqr(F.Abs(axis.get(i + 1)));
        return F.Divide(
            F.Plus(squaredComponent, F.Times(F.Subtract(squaredNorm, squaredComponent), cos)),
            squaredNorm);
      }
      IExpr entry = F.Times(oneMinusCos, axis.get(i + 1), F.Conjugate(axis.get(j + 1)));
      // the rotation in the plane of the axes `i` and `j` is determined by the remaining component
      // `axis_k`; its sign is the Levi-Civita symbol LeviCivita(i,j,k) and it is conjugated below
      // the diagonal
      int k = 3 - i - j;
      IExpr component = i < j ? axis.get(k + 1) : F.Conjugate(axis.get(k + 1));
      IExpr cross = F.Times(sin, norm, component);
      return F.Divide(j == (i + 1) % 3 ? F.Subtract(entry, cross) : F.Plus(entry, cross),
          squaredNorm);
    }));
  }

  /**
   * Test whether a coordinate system fits the arguments: <code>numberOfVars</code> variables and,
   * for a vector or tensor field, every dimension of the field equal to <code>expected</code>.
   * Otherwise print the message "`1` does not define a metric in `2` dimensions." for
   * <code>head</code>.
   *
   * @param head the function the message is printed for
   * @param coordinates the name of the coordinate system, <code>Polar</code>,
   *        <code>Cylindrical</code> or <code>Spherical</code>
   * @param expected the number of variables of the coordinate system
   * @param dimensions the dimensions of the field, or <code>null</code> to test the variables only
   * @return <code>true</code> if the coordinate system fits
   */
  /**
   * Print the message that the vector has not the dimension of the coordinate system.
   *
   * @param vector the vector argument of <code>Laplacian</code>
   * @param expected the dimension of the coordinate system
   * @param engine the evaluation engine
   * @return {@link F#NIL}
   */
  private static IExpr vectorDimensionMessage(IExpr vector, int expected, EvalEngine engine) {
    // There is no `1`-dimensional `2` for the `3`-dimensional vector `4`.
    return Errors.printMessage(S.Laplacian, "ndimv",
        F.List(F.ZZ(expected), S.Laplacian, F.ZZ(vector.argSize()), vector), engine);
  }

  /** The chart <code>"Polar"</code>, also written with its dimension <code>{"Polar", 2}</code>. */
  private static String chartName(IExpr chart, int numberOfVars) {
    return chart.isList2() && chart.first().isString()
        && chart.second().toIntDefault() == numberOfVars ? chart.first().toString()
            : chart.toString();
  }

  private static Metric metric(IExpr chart, int numberOfVars) {
    switch (chartName(chart, numberOfVars).toLowerCase(java.util.Locale.US)) {
      case "polar":
        return Metric.POLAR;
      case "cylindrical":
        return Metric.CYLINDRICAL;
      case "spherical":
        return Metric.SPHERICAL;
      case "cartesian":
        return Metric.CARTESIAN;
      default:
        return Metric.UNDEFINED;
    }
  }

  private static boolean fitsMetric(ISymbol head, String coordinates, int expected,
      int numberOfVars, IntArrayList dimensions, EvalEngine engine) {
    boolean fits = numberOfVars == expected;
    if (dimensions != null) {
      for (int i = 0; fits && i < dimensions.size(); i++) {
        fits = dimensions.getInt(i) == expected;
      }
    }
    if (!fits) {
      // `1` does not define a metric in `2` dimensions.
      Errors.printMessage(head, "bdmtrc", F.List(F.stringx(coordinates), F.ZZ(numberOfVars)),
          engine);
    }
    return fits;
  }

  public static void initialize() {
    Initializer.init();
  }

  private VectorAnalysisFunctions() {}
}
