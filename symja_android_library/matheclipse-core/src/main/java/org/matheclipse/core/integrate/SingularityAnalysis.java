package org.matheclipse.core.integrate;

import java.util.LinkedHashMap;
import java.util.Map;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * Decide by the structure of an expression whether it is analytic in a disk up to isolated
 * singularities, and list them.
 */
final class SingularityAnalysis {

  enum Status {
    /** analytic up to the listed isolated singularities: the residue theorem applies */
    ISOLATED,
    /** a branch cut or a function of <code>z</code> which is nowhere analytic, or not certified */
    NOT_ANALYTIC,
    /** a function about which nothing is known, like <code>f(z)</code> */
    UNKNOWN
  }

  /** The most singularities of one periodic family which are enumerated. */
  private static final int MAX_FAMILY = 64;

  private final ResidueIntegration.Context ctx;
  private final ISymbol z;
  /** <code>{re, im, radius}</code> of a disk containing the path, or <code>null</code> */
  private final double[] disk;

  Status status = Status.ISOLATED;
  /** the singular points; the value is <code>true</code> for an essential singularity */
  final Map<IExpr, Boolean> points = new LinkedHashMap<IExpr, Boolean>();

  private SingularityAnalysis(ResidueIntegration.Context ctx, ISymbol z, double[] disk) {
    this.ctx = ctx;
    this.z = z;
    this.disk = disk;
  }

  static SingularityAnalysis analyze(IExpr f, ISymbol z, double[] disk,
      ResidueIntegration.Context ctx) {
    SingularityAnalysis analysis = new SingularityAnalysis(ctx, z, disk);
    analysis.walk(f, false);
    return analysis;
  }

  private void fail(Status reason) {
    if (status != Status.UNKNOWN) {
      status = reason;
    }
  }

  private void add(IExpr point, boolean essential) {
    points.merge(point, essential, (a, b) -> a || b);
  }

  /**
   * @param essential <code>true</code> inside of an entire function, where a pole of the argument
   *        is an essential singularity
   */
  private void walk(IExpr g, boolean essential) {
    ctx.engine.checkTimeLimit();
    if (g.isFree(z) || g.equals(z)) {
      return;
    }
    if (!g.isAST()) {
      fail(Status.UNKNOWN);
      return;
    }
    final IAST ast = (IAST) g;
    if (g.isPlus() || g.isTimes()) {
      for (int i = 1; i < ast.size(); i++) {
        walk(ast.get(i), essential);
      }
      return;
    }
    if (g.isPower()) {
      power(g.base(), g.exponent(), essential);
      return;
    }
    if (!ast.head().isBuiltInSymbol()) {
      fail(Status.UNKNOWN);
      return;
    }
    final ISymbol head = (ISymbol) ast.head();
    final int id = head.ordinal();
    if (ast.isAST1()) {
      final IExpr u = ast.arg1();
      switch (id) {
        case ID.Sin:
        case ID.Cos:
        case ID.Sinh:
        case ID.Cosh:
        case ID.Erf:
        case ID.Erfc:
        case ID.Erfi:
        case ID.AiryAi:
        case ID.AiryAiPrime:
        case ID.AiryBi:
        case ID.AiryBiPrime:
        case ID.SinIntegral:
        case ID.SinhIntegral:
        case ID.Sinc:
        case ID.FresnelC:
        case ID.FresnelS:
          walk(u, true);
          return;
        case ID.Tan:
        case ID.Sec:
          quotient(F.Cos(u), u, essential);
          return;
        case ID.Cot:
        case ID.Csc:
          quotient(F.Sin(u), u, essential);
          return;
        case ID.Tanh:
        case ID.Sech:
          quotient(F.Cosh(u), u, essential);
          return;
        case ID.Coth:
        case ID.Csch:
          quotient(F.Sinh(u), u, essential);
          return;
        case ID.Log:
          branch(u);
          return;
        case ID.Gamma:
          lattice(u, essential);
          return;
        case ID.Zeta:
          zeta(u, essential);
          return;
        case ID.Abs:
        case ID.Conjugate:
        case ID.Re:
        case ID.Im:
        case ID.Arg:
        case ID.Sign:
        case ID.Floor:
        case ID.Ceiling:
        case ID.Round:
        case ID.FractionalPart:
        case ID.IntegerPart:
        case ID.UnitStep:
        case ID.HeavisideTheta:
        case ID.ArcSin:
        case ID.ArcCos:
        case ID.ArcTan:
        case ID.ArcCot:
        case ID.ArcSec:
        case ID.ArcCsc:
        case ID.ArcSinh:
        case ID.ArcCosh:
        case ID.ArcTanh:
        case ID.ArcCoth:
        case ID.ArcSech:
        case ID.ArcCsch:
        case ID.ProductLog:
          fail(Status.NOT_ANALYTIC);
          return;
        default:
          fail(Status.UNKNOWN);
          return;
      }
    }
    if (ast.isAST2()) {
      if ((id == ID.BesselJ || id == ID.BesselI) && ast.arg1().isInteger()) {
        walk(ast.arg2(), true);
        return;
      }
      if (id == ID.PolyGamma && ast.arg1().isInteger() && !ast.arg1().isNegative()) {
        lattice(ast.arg2(), essential);
        return;
      }
    }
    if (id == ID.Piecewise || id == ID.Max || id == ID.Min) {
      fail(Status.NOT_ANALYTIC);
      return;
    }
    fail(Status.UNKNOWN);
  }

  private void power(IExpr base, IExpr exponent, boolean essential) {
    if (exponent.isInteger()) {
      walk(base, essential);
      if (exponent.isNegative()) {
        zeros(base, essential);
      }
      return;
    }
    if (base.isFree(z)) {
      // c^u == Exp(u*Log(c))
      walk(exponent, true);
      return;
    }
    if (exponent.isFree(z)) {
      branch(base);
      return;
    }
    walk(base, essential);
    walk(exponent, true);
    fail(Status.NOT_ANALYTIC);
  }

  /** A function which is a quotient of entire functions of the entire function <code>u</code>. */
  private void quotient(IExpr denominator, IExpr u, boolean essential) {
    int before = points.size();
    walk(u, true);
    if (points.size() != before) {
      // the zeros of the denominator accumulate at a singularity of the argument
      fail(Status.NOT_ANALYTIC);
      return;
    }
    zeros(denominator, essential);
  }

  /** <code>{a, b}</code> for <code>u == a*z + b</code> with <code>a != 0</code>, or null. */
  private IExpr[] linear(IExpr u) {
    if (!u.isPolynomial(z)) {
      return null;
    }
    IExpr a = ctx.eval(F.D(u, z));
    if (!a.isFree(z) || a.isZero()) {
      return null;
    }
    IExpr b = ctx.eval(F.Expand(F.subst(u, z, F.C0)));
    if (!ctx.eval(F.Expand(F.Subtract(u, F.Plus(F.Times(a, z), b)))).isZero()) {
      return null;
    }
    return new IExpr[] {a, b};
  }

  /**
   * <code>Log(u)</code> or a power of <code>u</code> with a non integer exponent: analytic where
   * <code>u</code> is not a negative number or zero. Certified only if the preimage of that cut
   * misses the disk.
   */
  private void branch(IExpr u) {
    IExpr[] line = linear(u);
    if (line == null || disk == null) {
      fail(Status.NOT_ANALYTIC);
      walk(u, false);
      return;
    }
    Complex a = ContourPath.numeric(line[0], ctx.engine);
    Complex b = ContourPath.numeric(line[1], ctx.engine);
    if (a == null || b == null) {
      fail(Status.NOT_ANALYTIC);
      return;
    }
    // the cut is the ray z = (-s - b)/a, s >= 0
    Complex start = b.negate().divide(a);
    Complex direction = a.reciprocal().negate();
    direction = direction.divide(direction.norm());
    Complex center = new Complex(disk[0], disk[1]);
    Complex w = center.subtract(start);
    double along = w.getReal() * direction.getReal() + w.getImaginary() * direction.getImaginary();
    double distance = w.subtract(direction.multiply(Math.max(0.0, along))).norm();
    if (!(distance > disk[2])) {
      fail(Status.NOT_ANALYTIC);
    }
  }

  /** The poles <code>u == 0, -1, -2, ...</code> of <code>Gamma(u)</code> in the disk. */
  private void lattice(IExpr u, boolean essential) {
    IExpr[] line = linear(u);
    if (line == null || disk == null) {
      fail(Status.UNKNOWN);
      return;
    }
    Complex a = ContourPath.numeric(line[0], ctx.engine);
    Complex b = ContourPath.numeric(line[1], ctx.engine);
    if (a == null || b == null) {
      fail(Status.UNKNOWN);
      return;
    }
    Complex center = new Complex(disk[0], disk[1]);
    // |u(z)| <= |u(center)| + |a|*radius
    double bound = a.multiply(center).add(b).norm() + a.norm() * disk[2];
    if (bound > MAX_FAMILY) {
      fail(Status.UNKNOWN);
      return;
    }
    for (int n = 0; n <= bound; n++) {
      IExpr point = ctx.eval(F.Divide(F.Subtract(F.ZZ(-n), line[1]), line[0]));
      addIfInside(point, essential);
    }
  }

  private void zeta(IExpr u, boolean essential) {
    IExpr[] line = linear(u);
    if (line == null) {
      fail(Status.UNKNOWN);
      return;
    }
    add(ctx.eval(F.Divide(F.Subtract(F.C1, line[1]), line[0])), essential);
  }

  private void addIfInside(IExpr point, boolean essential) {
    Complex p = ContourPath.numeric(point, ctx.engine);
    if (p == null) {
      fail(Status.UNKNOWN);
      return;
    }
    if (p.subtract(new Complex(disk[0], disk[1])).norm() <= disk[2] * (1.0 + 1e-9) + 1e-9) {
      add(point, essential);
    }
  }

  /** Add the zeros of <code>b</code>, which is a denominator. */
  private void zeros(IExpr b, boolean essential) {
    ctx.engine.checkTimeLimit();
    if (status == Status.UNKNOWN) {
      return;
    }
    if (b.isFree(z)) {
      return;
    }
    if (b.isPolynomial(z)) {
      polynomialZeros(b, essential);
      return;
    }
    if (b.isTimes()) {
      IAST product = (IAST) b;
      for (int i = 1; i < product.size(); i++) {
        IExpr factor = product.get(i);
        if (factor.isPower() && factor.exponent().isInteger() && factor.exponent().isNegative()) {
          // a pole of the denominator is no zero of it
          continue;
        }
        zeros(factor, essential);
      }
      return;
    }
    if (b.isPower()) {
      if (b.base().isFree(z)) {
        // an exponential has no zeros
        return;
      }
      if (b.exponent().isInteger()) {
        if (b.exponent().isPositive()) {
          zeros(b.base(), essential);
        }
        return;
      }
      if (b.exponent().isFree(z)) {
        // the zeros of a root are the zeros of the radicand, on its branch cut
        return;
      }
      fail(Status.UNKNOWN);
      return;
    }
    if (b.isAST1()) {
      IExpr u = b.first();
      if (b.isSin() || b.isAST(S.Tan)) {
        periodicZeros(u, F.C0, S.Pi, essential);
        return;
      }
      if (b.isCos()) {
        periodicZeros(u, F.CPiHalf, S.Pi, essential);
        return;
      }
      if (b.isAST(S.Sinh) || b.isAST(S.Tanh)) {
        periodicZeros(u, F.C0, F.Times(F.CI, S.Pi), essential);
        return;
      }
      if (b.isAST(S.Cosh)) {
        periodicZeros(u, F.Times(F.CI, F.CPiHalf), F.Times(F.CI, S.Pi), essential);
        return;
      }
      if (b.isAST(S.Log)) {
        zeros(F.Subtract(u, F.C1), essential);
        return;
      }
    }
    if (b.isPlus() && exponentialZeros((IAST) b, essential)) {
      return;
    }
    // a sum with denominators: the zeros of the numerator
    IExpr together = ctx.eval(F.Together(b));
    IExpr numerator = ctx.eval(F.Numerator(together));
    IExpr denominator = ctx.eval(F.Denominator(together));
    if (!denominator.isOne() && numerator.isPolynomial(z)) {
      zeros(numerator, essential);
      return;
    }
    fail(Status.UNKNOWN);
  }

  /**
   * The roots of a polynomial; those of a factor with rational coefficients which has no roots in
   * radicals as <code>Root</code> objects.
   */
  private void polynomialZeros(IExpr polynomial, boolean essential) {
    ResidueIntegration.Poles roots = ResidueIntegration.roots(ctx, polynomial, z);
    if (roots != null) {
      for (ResidueIntegration.Pole pole : roots) {
        add(pole.root, essential);
      }
      return;
    }
    IExpr factored = ctx.eval(F.Factor(polynomial));
    IAST product = factored.isTimes() ? (IAST) factored : F.Times(factored);
    for (int i = 1; i < product.size(); i++) {
      IExpr factor = product.get(i);
      if (factor.isPower() && factor.exponent().isInteger()) {
        factor = factor.base();
      }
      if (factor.isFree(z)) {
        continue;
      }
      ResidueIntegration.Poles solved = ResidueIntegration.roots(ctx, factor, z);
      if (solved != null) {
        for (ResidueIntegration.Pole pole : solved) {
          add(pole.root, essential);
        }
        continue;
      }
      int degree = ctx.eval(F.Exponent(factor, z)).toIntDefault();
      IExpr coefficients = ctx.eval(F.CoefficientList(factor, z));
      if (degree < 1 || degree > MAX_FAMILY || !coefficients.isList()
          || !((IAST) coefficients).forAll(x -> x.isRational())
          || !ctx.eval(F.PolynomialGCD(factor, F.D(factor, z))).isFree(z)) {
        fail(Status.UNKNOWN);
        return;
      }
      IExpr function = F.Function(F.subst(factor, z, F.Slot1));
      for (int k = 1; k <= degree; k++) {
        add(ctx.eval(F.binaryAST2(S.Root, function, F.ZZ(k))), essential);
      }
    }
  }

  /** The zeros <code>u == offset + k*period</code> in the disk, for a linear <code>u</code>. */
  private void periodicZeros(IExpr u, IExpr offset, IExpr period, boolean essential) {
    IExpr[] line = linear(u);
    if (line == null || disk == null) {
      fail(Status.UNKNOWN);
      return;
    }
    Complex a = ContourPath.numeric(line[0], ctx.engine);
    Complex b = ContourPath.numeric(line[1], ctx.engine);
    Complex w0 = ContourPath.numeric(offset, ctx.engine);
    Complex w1 = ContourPath.numeric(period, ctx.engine);
    if (a == null || b == null || w0 == null || w1 == null || w1.isZero()) {
      fail(Status.UNKNOWN);
      return;
    }
    // z_k = (offset + k*period - b)/a
    Complex first = w0.subtract(b).divide(a);
    Complex step = w1.divide(a);
    Complex center = new Complex(disk[0], disk[1]);
    double k0 = center.subtract(first).divide(step).getReal();
    double span = disk[2] / step.norm() + 1.0;
    if (!(span <= MAX_FAMILY)) {
      fail(Status.UNKNOWN);
      return;
    }
    for (long k = (long) Math.floor(k0 - span); k <= (long) Math.ceil(k0 + span); k++) {
      IExpr point = ctx.eval(F.Divide(
          F.Subtract(F.Plus(offset, F.Times(F.ZZ(k), period)), line[1]), line[0]));
      addIfInside(point, essential);
    }
  }

  /** The zeros of <code>c0 + c1*E^u</code> with a linear <code>u</code>. */
  private boolean exponentialZeros(IAST sum, boolean essential) {
    IExpr c0 = F.C0;
    IExpr c1 = F.NIL;
    IExpr u = F.NIL;
    for (int i = 1; i < sum.size(); i++) {
      IExpr term = sum.get(i);
      if (term.isFree(z)) {
        c0 = F.Plus(c0, term);
        continue;
      }
      IExpr coefficient = F.C1;
      IExpr factor = term;
      if (term.isTimes2() && term.first().isFree(z)) {
        coefficient = term.first();
        factor = term.second();
      }
      if (u.isPresent() || !factor.isPower() || !factor.base().isE()) {
        return false;
      }
      c1 = coefficient;
      u = factor.exponent();
    }
    c0 = ctx.eval(c0);
    if (u.isNIL() || c0.isZero()) {
      return u.isPresent();
    }
    IExpr value = ctx.eval(F.Log(F.Divide(F.Negate(c0), c1)));
    periodicZeros(u, value, F.Times(F.C2, F.CI, S.Pi), essential);
    return true;
  }
}
