package org.matheclipse.core.integrate;

import java.util.ArrayList;
import java.util.List;
import org.hipparchus.complex.Complex;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.INumber;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * An oriented path in the complex plane: one or more components, each a chain of pieces
 * <code>z(t)</code> with <code>a &lt;= t &lt;= b</code>.
 */
public final class ContourPath {

  /** The shape of a piece; it decides how a point on the piece is recognized. */
  private enum Kind {
    SEGMENT, ARC, CURVE
  }

  /** One smooth part of a path. */
  public static final class Piece {
    private final Kind kind;
    /** <code>z(t)</code> */
    public final IExpr z;
    public final ISymbol t;
    /** the lower bound of the parameter */
    public final IExpr a;
    /** the upper bound of the parameter */
    public final IExpr b;
    /** <code>true</code> if the path runs from <code>z(b)</code> to <code>z(a)</code> */
    public final boolean reversed;
    /** the center of an arc, <code>null</code> otherwise */
    private final IExpr center;
    private final IExpr rx;
    private final IExpr ry;
    /** the start point of the oriented piece */
    public final IExpr start;
    /** the end point of the oriented piece */
    public final IExpr end;

    private Piece(Kind kind, IExpr z, ISymbol t, IExpr a, IExpr b, boolean reversed, IExpr center,
        IExpr rx, IExpr ry, IExpr start, IExpr end) {
      this.kind = kind;
      this.z = z;
      this.t = t;
      this.a = a;
      this.b = b;
      this.reversed = reversed;
      this.center = center;
      this.rx = rx;
      this.ry = ry;
      this.start = start;
      this.end = end;
    }

    /** The straight line from <code>from</code> to <code>to</code>. */
    public static Piece segment(IExpr from, IExpr to, EvalEngine engine) {
      ISymbol t = F.Dummy("t");
      IExpr z = engine.evaluate(F.Plus(from, F.Times(t, F.Subtract(to, from))));
      return new Piece(Kind.SEGMENT, z, t, F.C0, F.C1, false, null, null, null, from, to);
    }

    /**
     * The arc <code>center + rx*Cos(t) + I*ry*Sin(t)</code> from the angle <code>from</code> to the
     * angle <code>to</code>; it runs clockwise if <code>to &lt; from</code>.
     *
     * @param reversed <code>true</code> if <code>from &gt; to</code>
     */
    public static Piece arc(IExpr center, IExpr rx, IExpr ry, IExpr from, IExpr to,
        boolean reversed, EvalEngine engine) {
      ISymbol t = F.Dummy("t");
      IExpr z = rx.equals(ry) //
          ? F.Plus(center, F.Times(rx, F.Exp(F.Times(F.CI, t))))
          : F.Plus(center, F.Times(rx, F.Cos(t)), F.Times(F.CI, ry, F.Sin(t)));
      z = engine.evaluate(z);
      IExpr start = engine.evaluate(pointOnArc(center, rx, ry, from));
      IExpr end = engine.evaluate(pointOnArc(center, rx, ry, to));
      return new Piece(Kind.ARC, z, t, reversed ? to : from, reversed ? from : to, reversed,
          center, rx, ry, start, end);
    }

    private static IExpr pointOnArc(IExpr center, IExpr rx, IExpr ry, IExpr angle) {
      return F.Plus(center, F.Times(rx, F.Cos(angle)), F.Times(F.CI, ry, F.Sin(angle)));
    }

    /** A curve <code>z(t)</code> traversed with increasing <code>t</code>. */
    public static Piece curve(IExpr z, ISymbol t, IExpr a, IExpr b, EvalEngine engine) {
      IExpr start = engine.evaluate(F.subst(z, t, a));
      IExpr end = engine.evaluate(F.subst(z, t, b));
      return new Piece(Kind.CURVE, z, t, a, b, false, null, null, null, start, end);
    }

    /** The same points run the other way. */
    private Piece reverse(EvalEngine engine) {
      if (kind == Kind.SEGMENT) {
        // a segment is recognized by its start and end point
        return segment(end, start, engine);
      }
      return new Piece(kind, z, t, a, b, !reversed, center, rx, ry, end, start);
    }

    /**
     * <code>{center, radius}</code> of a piece which is a full turn of a circle, or
     * <code>null</code>.
     */
    IExpr[] fullCircle(EvalEngine engine) {
      if (kind != Kind.ARC || !rx.equals(ry)
          || !engine.evaluate(F.Subtract(F.Subtract(b, a), F.C2Pi)).isZero()) {
        return null;
      }
      return new IExpr[] {center, rx};
    }

    /**
     * <code>k</code> if the piece is an arc of a circle around the origin with
     * <code>(2*k-1)*Pi &lt;= t &lt;= (2*k+1)*Pi</code> from <code>lower</code> to
     * <code>upper</code>, otherwise {@link Config#INVALID_INT}.
     */
    int turnAroundOrigin(IExpr lower, IExpr upper, EvalEngine engine) {
      if (kind != Kind.ARC || !rx.equals(ry) || !center.isZero()) {
        return Config.INVALID_INT;
      }
      Complex low = numeric(lower, engine);
      Complex high = numeric(upper, engine);
      if (low == null || high == null) {
        return Config.INVALID_INT;
      }
      int k = (int) Math.round((low.getReal() + high.getReal()) / (4.0 * Math.PI));
      boolean inside = low.getReal() >= (2 * k - 1) * Math.PI - 1e-12
          && high.getReal() <= (2 * k + 1) * Math.PI + 1e-12;
      return inside ? k : Config.INVALID_INT;
    }

    /**
     * The parameters inside of the range at which the argument of a logarithm or of a root in
     * <code>f</code>, a linear function of <code>z</code>, crosses the negative real axis.
     */
    List<Double> branchCrossings(IExpr f, ISymbol variable, EvalEngine engine) {
      List<Double> result = new ArrayList<Double>();
      for (IExpr u : branchArguments(f, variable)) {
        for (double[] crossing : crossings(u, variable, engine)) {
          result.add(crossing[0]);
        }
      }
      return result;
    }

    /**
     * The bounds <code>a, s1, s2, ..., b</code> with the exact parameters of the
     * {@link #branchCrossings} which can be found.
     */
    List<IExpr> splitAtBranchCuts(IExpr f, ISymbol variable, EvalEngine engine) {
      List<double[]> numbers = new ArrayList<double[]>();
      List<IExpr> exact = new ArrayList<IExpr>();
      for (IExpr u : branchArguments(f, variable)) {
        for (double[] crossing : crossings(u, variable, engine)) {
          IExpr parameter = exactCrossing(u, variable, crossing[0], engine);
          boolean known = parameter == null;
          for (double[] other : numbers) {
            known |= Math.abs(other[0] - crossing[0]) < 1e-9;
          }
          if (!known) {
            numbers.add(new double[] {crossing[0], exact.size()});
            exact.add(parameter);
          }
        }
      }
      numbers.sort((x, y) -> Double.compare(x[0], y[0]));
      List<IExpr> bounds = new ArrayList<IExpr>();
      bounds.add(a);
      for (double[] number : numbers) {
        bounds.add(exact.get((int) number[1]));
      }
      bounds.add(b);
      return bounds;
    }

    private static List<IExpr> branchArguments(IExpr f, ISymbol variable) {
      List<IExpr> result = new ArrayList<IExpr>();
      collectBranchArguments(f, variable, result);
      return result;
    }

    private static void collectBranchArguments(IExpr f, ISymbol variable, List<IExpr> result) {
      if (!f.isAST() || f.isFree(variable)) {
        return;
      }
      IExpr u = F.NIL;
      if (f.isLog()) {
        u = f.first();
      } else if (f.isPower() && !f.exponent().isInteger() && f.exponent().isFree(variable)) {
        u = f.base();
      }
      if (u.isPresent() && !u.isFree(variable) && u.isPolynomial(variable)
          && !result.contains(u)) {
        result.add(u);
      }
      for (IExpr argument : (IAST) f) {
        collectBranchArguments(argument, variable, result);
      }
    }

    /** <code>{parameter}</code> of every sign change of the imaginary part on the cut. */
    private List<double[]> crossings(IExpr u, ISymbol variable, EvalEngine engine) {
      List<double[]> result = new ArrayList<double[]>();
      Sampler sampler = Sampler.of(this, engine);
      if (sampler == null) {
        return result;
      }
      final int n = 2 * START_INTERVALS;
      final double h = (sampler.b - sampler.a) / n;
      // not at the sample points, where a crossing would be on both sides
      double previousT = sampler.a + 1e-7 * h;
      Complex previous = value(u, variable, sampler.at(previousT), engine);
      for (int i = 1; i <= n && previous != null; i++) {
        engine.checkTimeLimit();
        double t = i == n ? sampler.b - 1e-7 * h : sampler.a + (i + 1e-3) * h;
        Complex next = value(u, variable, sampler.at(t), engine);
        if (next == null) {
          break;
        }
        if ((previous.getImaginary() < 0.0) != (next.getImaginary() < 0.0)) {
          double low = previousT;
          double high = t;
          boolean negative = previous.getImaginary() < 0.0;
          for (int iteration = 0; iteration < 60; iteration++) {
            double mid = 0.5 * (low + high);
            Complex value = value(u, variable, sampler.at(mid), engine);
            if (value == null) {
              return result;
            }
            if ((value.getImaginary() < 0.0) == negative) {
              low = mid;
            } else {
              high = mid;
            }
          }
          Complex at = value(u, variable, sampler.at(low), engine);
          if (at != null && at.getReal() < 0.0) {
            result.add(new double[] {low});
          }
        }
        previous = next;
        previousT = t;
      }
      return result;
    }

    private static Complex value(IExpr u, ISymbol variable, Complex z, EvalEngine engine) {
      return z == null ? null : numeric(F.subst(u, variable, F.complexNum(z)), engine);
    }

    /** The exact parameter of the crossing near <code>s</code>, or <code>null</code>. */
    private IExpr exactCrossing(IExpr u, ISymbol variable, double s, EvalEngine engine) {
      List<IExpr> candidates = new ArrayList<IExpr>();
      candidates.add(engine.evaluate(F.Times(F.Rationalize(F.num(s / Math.PI), F.num(1e-9)), S.Pi)));
      candidates.add(engine.evaluate(F.Rationalize(F.num(s), F.num(1e-9))));
      if (kind == Kind.SEGMENT) {
        // Im(u) is linear along a segment
        IExpr from = engine.evaluate(F.Im(F.subst(u, variable, start)));
        IExpr to = engine.evaluate(F.Im(F.subst(u, variable, end)));
        candidates.add(engine.evaluate(F.Divide(from, F.Subtract(from, to))));
      } else if (kind == Kind.ARC) {
        // Im(u(z(t))) == p*Cos(t) + q*Sin(t) + r
        IExpr r = engine.evaluate(F.Im(F.subst(u, variable, center)));
        IExpr slope = engine.evaluate(F.D(u, variable));
        if (slope.isFree(variable)) {
          IExpr p = engine.evaluate(F.Im(F.Times(slope, rx)));
          IExpr q = engine.evaluate(F.Im(F.Times(slope, F.CI, ry)));
          IExpr norm = engine.evaluate(F.Sqrt(F.Plus(F.Sqr(p), F.Sqr(q))));
          if (!norm.isZero()) {
            IExpr phase = engine.evaluate(F.ArcTan(p, q));
            IExpr angle = engine.evaluate(F.ArcCos(F.Divide(F.Negate(r), norm)));
            for (int sign = -1; sign <= 1; sign += 2) {
              IExpr t = engine.evaluate(F.Plus(phase, F.Times(F.ZZ(sign), angle)));
              Complex number = numeric(t, engine);
              if (number != null) {
                long k = Math.round((s - number.getReal()) / (2.0 * Math.PI));
                candidates.add(engine.evaluate(F.Plus(t, F.Times(F.ZZ(2 * k), S.Pi))));
              }
            }
          }
        }
      }
      for (IExpr candidate : candidates) {
        Complex number = numeric(candidate, engine);
        if (number != null && Math.abs(number.getReal() - s) < 1e-7
            && Math.abs(number.getImaginary()) < 1e-12
            && isZero(F.Im(F.subst(u, variable, F.subst(z, t, candidate))), engine)) {
          return candidate;
        }
      }
      return null;
    }

    IExpr radius() {
      return rx;
    }

    /** The integrand of the integral over the parameter: <code>f(z(t))*z'(t)</code>. */
    public IExpr pullback(IExpr f, ISymbol variable, EvalEngine engine) {
      IExpr dz = engine.evaluate(F.D(z, t));
      return F.Times(F.subst(f, variable, z), dz);
    }
  }

  /** A place where the path runs through a given point. */
  public static final class Hit {
    /** the direction (argument) in which the path arrives, seen from the point */
    public final IExpr incoming;
    /** the direction (argument) in which the path leaves the point */
    public final IExpr outgoing;

    private Hit(IExpr incoming, IExpr outgoing) {
      this.incoming = incoming;
      this.outgoing = outgoing;
    }
  }

  /** Where a point lies with respect to the path. */
  public static final class Location {
    /** the passages of the path through the point */
    public final List<Hit> hits = new ArrayList<Hit>();
    /** <code>{index of the piece in {@link ContourPath#pieces()}, numerical parameter}</code> */
    public final List<double[]> passages = new ArrayList<double[]>();
    /** the smallest distance of the path to the point which was sampled, without the hits */
    public double distance = Double.POSITIVE_INFINITY;
    /** <code>true</code> if the point is an end point of an open component */
    public boolean atEnd = false;
    /**
     * The total change of the argument of <code>z - point</code> along the path, an exact multiple
     * of <code>2*Pi</code> plus the exact parts; without the jumps at the hits.
     */
    public IExpr argumentChange = F.C0;

    public boolean onPath() {
      return atEnd || !hits.isEmpty();
    }
  }

  /** The most subdivisions of a piece in the tracking of an argument. */
  private static final int MAX_DEPTH = 60;
  /** The subintervals at which the tracking of an argument starts. */
  private static final int START_INTERVALS = 64;
  /** A point closer than this (relative) is examined exactly. */
  private static final double NEAR = 1e-7;
  /** The digits of the exact examination of a point near the path. */
  private static final long ZERO_DIGITS = 50L;

  private final List<List<Piece>> components = new ArrayList<List<Piece>>();

  public ContourPath() {}

  public ContourPath add(List<Piece> component) {
    components.add(component);
    return this;
  }

  /** The path run the other way. */
  public ContourPath reverse(EvalEngine engine) {
    ContourPath result = new ContourPath();
    for (List<Piece> component : components) {
      List<Piece> pieces = new ArrayList<Piece>(component.size());
      for (int i = component.size() - 1; i >= 0; i--) {
        pieces.add(component.get(i).reverse(engine));
      }
      result.add(pieces);
    }
    return result;
  }

  public List<Piece> pieces() {
    List<Piece> result = new ArrayList<Piece>();
    for (List<Piece> component : components) {
      result.addAll(component);
    }
    return result;
  }

  public List<List<Piece>> components() {
    return components;
  }

  /** Whether every component ends where it starts. */
  public boolean isClosed(EvalEngine engine) {
    for (List<Piece> component : components) {
      IExpr start = component.get(0).start;
      IExpr end = component.get(component.size() - 1).end;
      if (!isZero(F.Subtract(end, start), engine)) {
        return false;
      }
    }
    return true;
  }

  /** Whether the end points of all pieces and all pieces are free of symbols. */
  public boolean isNumeric() {
    for (Piece p : pieces()) {
      if (!p.start.isNumericFunction(true) || !p.end.isNumericFunction(true)
          || !p.a.isNumericFunction(true) || !p.b.isNumericFunction(true)
          || !F.subst(p.z, p.t, F.C1).isNumericFunction(true)) {
        return false;
      }
    }
    return true;
  }

  /**
   * A disk which contains the path.
   *
   * @return <code>{centerRe, centerIm, radius}</code>, or <code>null</code> if the path has no
   *         numerical values
   */
  public double[] boundingDisk(EvalEngine engine) {
    double minRe = Double.POSITIVE_INFINITY;
    double maxRe = Double.NEGATIVE_INFINITY;
    double minIm = Double.POSITIVE_INFINITY;
    double maxIm = Double.NEGATIVE_INFINITY;
    for (Piece p : pieces()) {
      Sampler sampler = Sampler.of(p, engine);
      if (sampler == null) {
        return null;
      }
      for (int i = 0; i <= START_INTERVALS; i++) {
        Complex z = sampler.at(sampler.a + (sampler.b - sampler.a) * i / START_INTERVALS);
        if (z == null) {
          return null;
        }
        minRe = Math.min(minRe, z.getReal());
        maxRe = Math.max(maxRe, z.getReal());
        minIm = Math.min(minIm, z.getImaginary());
        maxIm = Math.max(maxIm, z.getImaginary());
      }
    }
    double re = 0.5 * (minRe + maxRe);
    double im = 0.5 * (minIm + maxIm);
    // the sampled box, a little larger for the bulge of a curve between two samples
    double radius = 1.01 * Math.hypot(maxRe - re, maxIm - im) + 1e-9;
    return new double[] {re, im, radius};
  }

  /**
   * Locate the point with respect to the path: the passages through it and the change of the
   * argument of <code>z - point</code>.
   *
   * @param point an exact point without symbols
   * @return <code>null</code> if this can't be decided
   */
  public Location locate(IExpr point, EvalEngine engine) {
    Complex p = numeric(point, engine);
    if (p == null) {
      return null;
    }
    Location location = new Location();
    double tracked = 0.0;
    IExpr exactPart = F.C0;
    double exactPartValue = 0.0;
    int offset = 0;
    for (List<Piece> component : components) {
      final int n = component.size();
      boolean closed = isZero(F.Subtract(component.get(n - 1).end, component.get(0).start), engine);
      IExpr first = component.get(0).start;
      IExpr last = component.get(n - 1).end;
      List<double[]> excluded = new ArrayList<double[]>();
      for (int i = 0; i < n; i++) {
        engine.checkTimeLimit();
        Piece piece = component.get(i);
        Sampler sampler = Sampler.of(piece, engine);
        if (sampler == null) {
          return null;
        }
        double tolerance = NEAR * (1.0 + p.norm());
        List<Double> candidates = sampler.near(p, tolerance);
        if (candidates == null) {
          return null;
        }
        for (double s : candidates) {
          IExpr parameter = exactParameter(piece, point, s, engine);
          if (parameter == null) {
            // undecided
            return null;
          }
          if (parameter.isNIL()) {
            // close, but not on the piece
            continue;
          }
          double at = parameter.equals(piece.a) ? sampler.a
              : parameter.equals(piece.b) ? sampler.b : s;
          excluded.add(new double[] {i, at});
          location.passages.add(new double[] {offset + i, at});
          boolean atA = at == sampler.a;
          boolean atB = at == sampler.b;
          boolean atStart = piece.reversed ? atB : atA;
          boolean atEnd = piece.reversed ? atA : atB;
          if (atStart && i > 0) {
            // counted as the end of the previous piece
            continue;
          }
          Piece previous = piece;
          IExpr previousParameter = parameter;
          Piece next = piece;
          IExpr nextParameter = parameter;
          if (atStart) {
            if (!closed) {
              location.atEnd = true;
              continue;
            }
            previous = component.get(n - 1);
            previousParameter = previous.reversed ? previous.a : previous.b;
          } else if (atEnd) {
            if (i == n - 1) {
              if (!closed) {
                location.atEnd = true;
              }
              // for a closed component the start of the first piece is the same passage
              continue;
            }
            next = component.get(i + 1);
            nextParameter = next.reversed ? next.b : next.a;
          }
          IExpr arrive = direction(previous, previousParameter, engine);
          IExpr leave = direction(next, nextParameter, engine);
          if (arrive == null || leave == null) {
            return null;
          }
          location.hits.add(new Hit(engine.evaluate(F.Arg(F.Negate(arrive))),
              engine.evaluate(F.Arg(leave))));
        }
      }

      // the change of the argument along the component, without small disks around the hits
      for (int i = 0; i < n; i++) {
        Piece piece = component.get(i);
        Sampler sampler = Sampler.of(piece, engine);
        List<Double> cuts = new ArrayList<Double>();
        for (double[] e : excluded) {
          if ((int) e[0] == i) {
            cuts.add(e[1]);
          }
        }
        double change = sampler.argumentChange(p, cuts, engine);
        if (cuts.isEmpty()) {
          location.distance = Math.min(location.distance, sampler.closest);
        }
        if (Double.isNaN(change)) {
          return null;
        }
        tracked += piece.reversed ? -change : change;
      }
      offset += n;
      if (!closed) {
        if (location.atEnd) {
          return location;
        }
        IExpr part = engine.evaluate(F.Subtract(F.Arg(F.Subtract(last, point)),
            F.Arg(F.Subtract(first, point))));
        Complex value = numeric(part, engine);
        if (value == null) {
          return null;
        }
        exactPart = F.Plus(exactPart, part);
        exactPartValue += value.getReal();
      }
    }

    // the jumps of the argument at the hits are not part of the tracked change
    for (Hit hit : location.hits) {
      IExpr jump = engine.evaluate(principal(F.Subtract(hit.outgoing, hit.incoming), engine));
      Complex value = numeric(jump, engine);
      if (value == null) {
        return null;
      }
      exactPart = F.Subtract(exactPart, jump);
      exactPartValue -= value.getReal();
    }
    double turns = (tracked - exactPartValue) / (2.0 * Math.PI);
    long rounded = Math.round(turns);
    if (Math.abs(turns - rounded) > 1e-3) {
      return null;
    }
    location.argumentChange = engine.evaluate(F.Plus(exactPart, F.Times(F.ZZ(2 * rounded), S.Pi)));
    return location;
  }

  /**
   * The jump of the argument from the incoming to the outgoing direction, shifted by a multiple of
   * <code>2*Pi</code> into <code>(-2*Pi, 0]</code>: for a counterclockwise path this is minus the
   * interior angle.
   */
  private static IExpr principal(IExpr difference, EvalEngine engine) {
    Complex value = numeric(difference, engine);
    if (value == null) {
      return difference;
    }
    double d = value.getReal();
    long shift = -(long) Math.ceil((d - 1e-12) / (2.0 * Math.PI));
    return shift == 0 ? difference : F.Plus(difference, F.Times(F.ZZ(2 * shift), S.Pi));
  }

  /** The derivative of the oriented piece at the parameter, <code>null</code> if it vanishes. */
  private static IExpr direction(Piece piece, IExpr parameter, EvalEngine engine) {
    IExpr d = engine.evaluate(F.subst(engine.evaluate(F.D(piece.z, piece.t)), piece.t, parameter));
    if (piece.reversed) {
      d = engine.evaluate(F.Negate(d));
    }
    Complex value = numeric(d, engine);
    if (value == null || value.norm() < 1e-12) {
      return null;
    }
    return d;
  }

  /**
   * The parameter at which the piece passes through the point.
   *
   * @param s the numerical parameter of the closest point
   * @return the exact parameter, {@link F#NIL} if the piece misses the point, <code>null</code> if
   *         this can't be decided
   */
  private static IExpr exactParameter(Piece piece, IExpr point, double s, EvalEngine engine) {
    if (piece.kind == Kind.SEGMENT) {
      IExpr t = engine.evaluate(F.Together(
          F.Divide(F.Subtract(point, piece.start), F.Subtract(piece.end, piece.start))));
      Complex value = precise(t, engine);
      if (value == null) {
        return null;
      }
      if (!isZero(F.Im(t), engine)) {
        return F.NIL;
      }
      if (isZero(t, engine)) {
        return piece.a;
      }
      if (isZero(F.Subtract(t, F.C1), engine)) {
        return piece.b;
      }
      double x = value.getReal();
      return x > 0.0 && x < 1.0 ? t : F.NIL;
    }
    if (piece.kind == Kind.ARC) {
      IExpr w = engine.evaluate(F.Subtract(point, piece.center));
      // ((re/rx)^2 + (im/ry)^2) == 1
      IExpr equation = F.Subtract(F.Plus(F.Sqr(F.Divide(F.Re(w), piece.rx)),
          F.Sqr(F.Divide(F.Im(w), piece.ry))), F.C1);
      if (!isZero(equation, engine)) {
        return F.NIL;
      }
      IExpr angle = engine
          .evaluate(F.ArcTan(F.Divide(F.Re(w), piece.rx), F.Divide(F.Im(w), piece.ry)));
      Complex value = numeric(angle, engine);
      Complex a = numeric(piece.a, engine);
      Complex b = numeric(piece.b, engine);
      if (value == null || a == null || b == null) {
        return null;
      }
      // the representative of the angle at this passage: an arc may cover it more than once
      double x = value.getReal();
      double low = a.getReal();
      double high = b.getReal();
      long k = Math.round((s - x) / (2.0 * Math.PI));
      double y = x + 2.0 * Math.PI * k;
      if (y < low - 1e-12 || y > high + 1e-12) {
        return F.NIL;
      }
      if (Math.abs(y - low) < 1e-12) {
        return piece.a;
      }
      if (Math.abs(y - high) < 1e-12) {
        return piece.b;
      }
      return engine.evaluate(F.Plus(angle, F.Times(F.ZZ(2 * k), S.Pi)));
    }
    // a general curve: only an end point of the parameter range is decided exactly; a reversed
    // curve starts at z(b)
    if (isZero(F.Subtract(piece.reversed ? piece.end : piece.start, point), engine)) {
      return piece.a;
    }
    if (isZero(F.Subtract(piece.reversed ? piece.start : piece.end, point), engine)) {
      return piece.b;
    }
    IExpr parameter = F.num(s);
    IExpr rational = engine.evaluate(F.Rationalize(parameter, F.num(1e-9)));
    if (isZero(F.Subtract(F.subst(piece.z, piece.t, rational), point), engine)) {
      return rational;
    }
    IExpr timesPi =
        engine.evaluate(F.Times(F.Rationalize(F.num(s / Math.PI), F.num(1e-9)), S.Pi));
    if (isZero(F.Subtract(F.subst(piece.z, piece.t, timesPi), point), engine)) {
      return timesPi;
    }
    return null;
  }

  /**
   * Whether the expression vanishes: numerically at {@value #ZERO_DIGITS} digits, a tiny value
   * confirmed symbolically.
   */
  static boolean isZero(IExpr expr, EvalEngine engine) {
    IExpr value = engine.evaluate(expr);
    if (value.isZero()) {
      return true;
    }
    if (value.isNumber()) {
      return false;
    }
    Complex c = precise(value, engine);
    if (c != null && c.norm() > 1e-30) {
      return false;
    }
    return engine.evaluate(F.PossibleZeroQ(value)).isTrue();
  }

  /** The value of an expression without symbols, computed with extra digits. */
  private static Complex precise(IExpr expr, EvalEngine engine) {
    try {
      IExpr value = engine.evalQuiet(F.N(expr, F.ZZ(ZERO_DIGITS)));
      return toComplex(value);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return null;
    }
  }

  /** The machine number value of an expression, or <code>null</code>. */
  static Complex numeric(IExpr expr, EvalEngine engine) {
    try {
      return toComplex(engine.evalQuiet(F.N(expr)));
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return null;
    }
  }

  private static Complex toComplex(IExpr value) {
    if (value instanceof INumber) {
      Complex c = ((INumber) value).evalfc();
      if (Double.isFinite(c.getReal()) && Double.isFinite(c.getImaginary())) {
        return c;
      }
    }
    return null;
  }

  /** The numerical values of a piece. */
  static final class Sampler {
    private final Piece piece;
    private final EvalEngine engine;
    final double a;
    final double b;
    private final Complex from;
    private final Complex to;
    private final Complex center;
    private final double rx;
    private final double ry;
    /** the smallest distance to the point of the last {@link #argumentChange} */
    double closest = Double.POSITIVE_INFINITY;

    private Sampler(Piece piece, EvalEngine engine, double a, double b, Complex from,
        Complex to, Complex center, double rx, double ry) {
      this.piece = piece;
      this.engine = engine;
      this.a = a;
      this.b = b;
      this.from = from;
      this.to = to;
      this.center = center;
      this.rx = rx;
      this.ry = ry;
    }

    static Sampler of(Piece piece, EvalEngine engine) {
      Complex a = numeric(piece.a, engine);
      Complex b = numeric(piece.b, engine);
      if (a == null || b == null) {
        return null;
      }
      Complex from = null;
      Complex to = null;
      Complex center = null;
      double rx = 0.0;
      double ry = 0.0;
      if (piece.kind == Kind.SEGMENT) {
        from = numeric(piece.start, engine);
        to = numeric(piece.end, engine);
        if (from == null || to == null) {
          return null;
        }
      } else if (piece.kind == Kind.ARC) {
        center = numeric(piece.center, engine);
        Complex x = numeric(piece.rx, engine);
        Complex y = numeric(piece.ry, engine);
        if (center == null || x == null || y == null) {
          return null;
        }
        rx = x.getReal();
        ry = y.getReal();
      }
      return new Sampler(piece, engine, a.getReal(), b.getReal(), from, to, center, rx, ry);
    }

    Complex at(double t) {
      switch (piece.kind) {
        case SEGMENT:
          return from.add(to.subtract(from).multiply(t));
        case ARC:
          return new Complex(center.getReal() + rx * Math.cos(t),
              center.getImaginary() + ry * Math.sin(t));
        default:
          IExpr value = F.subst(piece.z, piece.t, F.num(t));
          return numeric(value, engine);
      }
    }

    /**
     * The parameters at which the piece comes closer to the point than <code>tolerance</code>, one
     * for every passage.
     *
     * @return <code>null</code> if the piece has no numerical value somewhere
     */
    List<Double> near(Complex p, double tolerance) {
      final int n = piece.kind == Kind.CURVE ? 4 * START_INTERVALS : START_INTERVALS;
      final double h = (b - a) / n;
      double[] distance = new double[n + 1];
      for (int i = 0; i <= n; i++) {
        Complex z = at(i == n ? b : a + i * h);
        if (z == null) {
          return null;
        }
        distance[i] = z.subtract(p).norm();
      }
      List<Double> result = new ArrayList<Double>();
      for (int i = 0; i <= n; i++) {
        boolean minimum = (i == 0 || distance[i] <= distance[i - 1])
            && (i == n || distance[i] < distance[i + 1]);
        if (!minimum) {
          continue;
        }
        double low = Math.max(a, a + (i - 1) * h);
        double high = Math.min(b, a + (i + 1) * h);
        for (int iteration = 0; iteration < 100; iteration++) {
          double m1 = low + (high - low) / 3.0;
          double m2 = high - (high - low) / 3.0;
          Complex z1 = at(m1);
          Complex z2 = at(m2);
          if (z1 == null || z2 == null) {
            return null;
          }
          if (z1.subtract(p).norm() < z2.subtract(p).norm()) {
            high = m2;
          } else {
            low = m1;
          }
        }
        double best = 0.5 * (low + high);
        double value = at(best).subtract(p).norm();
        if (distance[i] < value) {
          best = i == n ? b : a + i * h;
          value = distance[i];
        }
        if (value < tolerance) {
          if (best - a < 1e-7 * (b - a)) {
            best = a;
          } else if (b - best < 1e-7 * (b - a)) {
            best = b;
          }
          result.add(best);
        }
      }
      return result;
    }

    /**
     * The change of <code>Arg(z(t) - p)</code> from <code>a</code> to <code>b</code>, without the
     * neighbourhoods of the parameters <code>cuts</code>.
     *
     * @return <code>NaN</code> if it can't be followed
     */
    double argumentChange(Complex p, List<Double> cuts, EvalEngine engine) {
      final double gap = 1e-6 * (b - a);
      List<Double> bounds = new ArrayList<Double>(cuts);
      java.util.Collections.sort(bounds);
      double total = 0.0;
      double low = a;
      for (int i = 0; i <= bounds.size(); i++) {
        double high = i == bounds.size() ? b : bounds.get(i) - gap;
        if (high > low) {
          final double h = (high - low) / START_INTERVALS;
          for (int k = 0; k < START_INTERVALS; k++) {
            engine.checkTimeLimit();
            double t0 = low + k * h;
            double t1 = k == START_INTERVALS - 1 ? high : low + (k + 1) * h;
            Complex z0 = at(t0);
            Complex z1 = at(t1);
            if (z0 == null || z1 == null) {
              return Double.NaN;
            }
            double change = follow(p, t0, z0, t1, z1, 0);
            if (Double.isNaN(change)) {
              return Double.NaN;
            }
            total += change;
          }
        }
        if (i < bounds.size()) {
          low = bounds.get(i) + gap;
        }
      }
      return total;
    }

    private double follow(Complex p, double t0, Complex z0, double t1, Complex z1, int depth) {
      Complex u = z0.subtract(p);
      Complex v = z1.subtract(p);
      double mid = 0.5 * (t0 + t1);
      Complex zm = at(mid);
      if (zm == null) {
        return Double.NaN;
      }
      double distance = Math.min(Math.min(u.norm(), v.norm()), zm.subtract(p).norm());
      if (distance == 0.0) {
        return Double.NaN;
      }
      closest = Math.min(closest, distance);
      if (z1.subtract(z0).norm() < 0.25 * distance && zm.subtract(z0).norm() < 0.25 * distance) {
        return v.divide(u).getArgument();
      }
      if (depth >= MAX_DEPTH) {
        return Double.NaN;
      }
      double left = follow(p, t0, z0, mid, zm, depth + 1);
      if (Double.isNaN(left)) {
        return left;
      }
      return left + follow(p, mid, zm, t1, z1, depth + 1);
    }
  }

  // --------------------------------------------------------------------------------------------
  // polygons whose edges cross
  // --------------------------------------------------------------------------------------------

  /** The relative tolerance below which points of a polygon are examined exactly. */
  private static final double COINCIDE = 1e-9;

  /** The points of a polygon: its vertices and the crossings of its edges. */
  private static final class Nodes {
    final List<IExpr> points = new ArrayList<IExpr>();
    final List<Complex> values = new ArrayList<Complex>();

    /** The index of the point, <code>-1</code> if it can't be told apart from another one. */
    int add(IExpr point, double tolerance, EvalEngine engine) {
      Complex value = numeric(point, engine);
      if (value == null) {
        return -1;
      }
      for (int i = 0; i < values.size(); i++) {
        if (values.get(i).subtract(value).norm() < tolerance) {
          return isZero(F.Subtract(points.get(i), point), engine) ? i : -1;
        }
      }
      points.add(point);
      values.add(value);
      return points.size() - 1;
    }
  }

  /**
   * The boundary of the region of a polygon whose edges cross or touch: the parts of the edges
   * between the crossings, with the region on their left, chained to one counterclockwise cycle
   * around every part of the region.
   *
   * @param vertices the exact vertices <code>x+I*y</code>
   * @return <code>null</code> if a part of the region is wound around more than once, edges overlap
   *         or the positions can't be decided
   */
  public static ContourPath crossingPolygon(List<IExpr> vertices, EvalEngine engine) {
    final int n = vertices.size();
    if (n < 3) {
      return null;
    }
    final Complex[] v = new Complex[n];
    double scale = 1.0;
    for (int i = 0; i < n; i++) {
      v[i] = numeric(vertices.get(i), engine);
      if (v[i] == null) {
        return null;
      }
      scale = Math.max(scale, v[i].subtract(v[0]).norm());
    }
    final double tolerance = COINCIDE * scale;
    final Nodes nodes = new Nodes();
    final int[] vertexNode = new int[n];
    for (int i = 0; i < n; i++) {
      vertexNode[i] = nodes.add(vertices.get(i), tolerance, engine);
      if (vertexNode[i] < 0) {
        return null;
      }
    }

    // {parameter, node} of the points on every edge
    final List<List<double[]>> cuts = new ArrayList<List<double[]>>(n);
    for (int i = 0; i < n; i++) {
      List<double[]> list = new ArrayList<double[]>();
      list.add(new double[] {0.0, vertexNode[i]});
      list.add(new double[] {1.0, vertexNode[(i + 1) % n]});
      cuts.add(list);
    }
    for (int i = 0; i < n; i++) {
      final Complex d1 = v[(i + 1) % n].subtract(v[i]);
      for (int j = i + 1; j < n; j++) {
        engine.checkTimeLimit();
        final Complex d2 = v[(j + 1) % n].subtract(v[j]);
        final Complex w = v[j].subtract(v[i]);
        final double denominator = cross(d1, d2);
        if (Math.abs(denominator) <= 1e-12 * d1.norm() * d2.norm()) {
          if (overlap(v[i], d1, v[j], v[(j + 1) % n], scale)) {
            return null;
          }
          continue;
        }
        final double s = cross(w, d2) / denominator;
        final double u = cross(w, d1) / denominator;
        if (s < -COINCIDE || s > 1.0 + COINCIDE || u < -COINCIDE || u > 1.0 + COINCIDE) {
          continue;
        }
        final boolean vertexOfFirst = s < COINCIDE || s > 1.0 - COINCIDE;
        final boolean vertexOfSecond = u < COINCIDE || u > 1.0 - COINCIDE;
        int node;
        if (vertexOfFirst) {
          node = vertexNode[s < COINCIDE ? i : (i + 1) % n];
          if (!onLine(nodes.points.get(node), vertices.get(j), vertices.get((j + 1) % n),
              engine)) {
            return null;
          }
        } else if (vertexOfSecond) {
          node = vertexNode[u < COINCIDE ? j : (j + 1) % n];
          if (!onLine(nodes.points.get(node), vertices.get(i), vertices.get((i + 1) % n),
              engine)) {
            return null;
          }
        } else {
          IExpr p = vertices.get(i);
          IExpr e1 = F.Subtract(vertices.get((i + 1) % n), p);
          IExpr e2 = F.Subtract(vertices.get((j + 1) % n), vertices.get(j));
          IExpr parameter = F.Divide(cross(F.Subtract(vertices.get(j), p), e2), cross(e1, e2));
          node = nodes.add(engine.evaluate(F.Together(F.Plus(p, F.Times(parameter, e1)))),
              tolerance, engine);
          if (node < 0) {
            return null;
          }
        }
        cuts.get(i).add(new double[] {s, node});
        cuts.get(j).add(new double[] {u, node});
      }
    }

    final List<int[]> parts = new ArrayList<int[]>();
    for (List<double[]> list : cuts) {
      list.sort((x, y) -> Double.compare(x[0], y[0]));
      for (int k = 1; k < list.size(); k++) {
        int from = (int) list.get(k - 1)[1];
        int to = (int) list.get(k)[1];
        if (from != to) {
          parts.add(new int[] {from, to});
        }
      }
    }
    return chain(orient(parts, nodes, engine), nodes, engine);
  }

  /**
   * Turn every part so that the region is on its left.
   *
   * @return <code>null</code> if the winding number next to a part is not <code>0</code> on one side
   *         and <code>1</code> or <code>-1</code> on the other one
   */
  private static List<int[]> orient(List<int[]> parts, Nodes nodes, EvalEngine engine) {
    List<int[]> result = new ArrayList<int[]>(parts.size());
    for (int k = 0; k < parts.size(); k++) {
      engine.checkTimeLimit();
      int[] part = parts.get(k);
      Complex middle =
          nodes.values.get(part[0]).add(nodes.values.get(part[1])).multiply(0.5);
      double others = 0.0;
      for (int m = 0; m < parts.size(); m++) {
        if (m != k) {
          Complex from = nodes.values.get(parts.get(m)[0]).subtract(middle);
          Complex to = nodes.values.get(parts.get(m)[1]).subtract(middle);
          others += to.divide(from).getArgument();
        }
      }
      // just left of a part its own argument changes by Pi, just right of it by -Pi
      double turns = (others + Math.PI) / (2.0 * Math.PI);
      long left = Math.round(turns);
      if (Math.abs(turns - left) > 1e-3 || left < 0 || left > 1) {
        return null;
      }
      result.add(left == 1 ? part : new int[] {part[1], part[0]});
    }
    return result;
  }

  /**
   * Chain the oriented parts to cycles: at every node the next part is the first one clockwise from
   * the way back, which keeps to the same part of the region.
   */
  private static ContourPath chain(List<int[]> parts, Nodes nodes, EvalEngine engine) {
    if (parts == null || parts.isEmpty()) {
      return null;
    }
    final boolean[] used = new boolean[parts.size()];
    final ContourPath path = new ContourPath();
    for (int first = 0; first < parts.size(); first++) {
      if (used[first]) {
        continue;
      }
      List<Piece> cycle = new ArrayList<Piece>();
      int current = first;
      do {
        engine.checkTimeLimit();
        used[current] = true;
        final int from = parts.get(current)[0];
        final int at = parts.get(current)[1];
        cycle.add(Piece.segment(nodes.points.get(from), nodes.points.get(at), engine));
        final double back = nodes.values.get(from).subtract(nodes.values.get(at)).getArgument();
        int next = -1;
        double smallest = Double.POSITIVE_INFINITY;
        for (int m = 0; m < parts.size(); m++) {
          if (parts.get(m)[0] == at && (!used[m] || m == first)) {
            double angle =
                back - nodes.values.get(parts.get(m)[1]).subtract(nodes.values.get(at))
                    .getArgument();
            while (angle <= 0.0) {
              angle += 2.0 * Math.PI;
            }
            if (angle < smallest) {
              smallest = angle;
              next = m;
            }
          }
        }
        if (next < 0) {
          return null;
        }
        current = next;
      } while (current != first);
      path.add(cycle);
    }
    return path;
  }

  private static double cross(Complex a, Complex b) {
    return a.getReal() * b.getImaginary() - a.getImaginary() * b.getReal();
  }

  private static IExpr cross(IExpr a, IExpr b) {
    return F.Subtract(F.Times(F.Re(a), F.Im(b)), F.Times(F.Im(a), F.Re(b)));
  }

  private static boolean onLine(IExpr point, IExpr from, IExpr to, EvalEngine engine) {
    return isZero(cross(F.Subtract(point, from), F.Subtract(to, from)), engine);
  }

  /** Whether the parallel segments <code>p + t*d</code> and <code>c e</code> share a part. */
  private static boolean overlap(Complex p, Complex d, Complex c, Complex e, double scale) {
    Complex w = c.subtract(p);
    if (Math.abs(cross(w, d)) > 1e-12 * d.norm() * scale) {
      return false;
    }
    double square = d.getReal() * d.getReal() + d.getImaginary() * d.getImaginary();
    Complex x = e.subtract(p);
    double t0 = (w.getReal() * d.getReal() + w.getImaginary() * d.getImaginary()) / square;
    double t1 = (x.getReal() * d.getReal() + x.getImaginary() * d.getImaginary()) / square;
    return Math.min(Math.max(t0, t1), 1.0) - Math.max(Math.min(t0, t1), 0.0) > COINCIDE;
  }

  /** Whether the expression contains an inexact number. */
  public static boolean hasInexactNumber(IExpr expr) {
    return !expr.isFree(x -> x.isInexactNumber(), true);
  }

  /** The point <code>x+I*y</code> of the coordinates <code>{x, y}</code>, or {@link F#NIL}. */
  public static IExpr toPoint(IExpr coordinates, EvalEngine engine) {
    if (!coordinates.isList2()) {
      return F.NIL;
    }
    IAST list = (IAST) coordinates;
    if (list.arg1().isList() || list.arg2().isList()) {
      return F.NIL;
    }
    return engine.evaluate(F.Plus(list.arg1(), F.Times(F.CI, list.arg2())));
  }
}
