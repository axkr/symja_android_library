package org.matheclipse.core.builtin;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.DateGranularity;
import org.matheclipse.core.expression.data.DateObjectExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * <code>FinancialBond({"FaceValue" -&gt; f, "Coupon" -&gt; c, "Maturity" -&gt; m, "CouponInterval"
 * -&gt; q, "RedemptionValue" -&gt; v}, {"InterestRate" -&gt; r, "Settlement" -&gt; s,
 * "DayCountBasis" -&gt; b}, prop)</code> - the value of a bond at the time <code>s</code>, or
 * another property of it.
 *
 * <p>
 * The bond pays the coupon <code>c*f*q</code> every <code>q</code> years, the last one at
 * <code>m</code> together with the redemption value, by default the face value. <code>r</code> is the
 * nominal yield per year, compounded once per coupon interval: a payment <code>t</code> years after
 * <code>s</code> has the present value <code>(1+r*q)^(-t/q)</code>. The <code>"FullValue"</code> is
 * the sum of the present values, the <code>"Value"</code> is without the accrued interest, the part
 * of the next coupon for the time since the previous one. A pure function <code>c</code> gives the
 * amount of the coupon at a time, a pure function <code>r</code> the force of interest. A list
 * <code>r</code> has the rates of the successive years, or the rules <code>t -&gt; r</code> with the
 * effective yield up to the time <code>t</code>, for a settlement at the time <code>0</code>.
 *
 * <p>
 * The maturity and the settlement are both numbers of years or both dates. Coupons are paid at the
 * multiples of <code>q</code>, or at the dates which are a multiple of <code>q</code> before the
 * maturity. For functions the time 0 of a bond with dates is the last date up to the settlement
 * which is a whole number of years before the maturity.
 */
final class FinancialBond extends AbstractFunctionEvaluator {

  /** The largest number of coupons which are added one by one. */
  private static final int MAX_COUPONS = 10_000;

  /** A smaller difference of two times is a rounding error. */
  private static final double TIME_TOLERANCE = 1.0e-9;

  /** The properties of every bond. */
  private static final List<String> PROPERTIES = List.of("Value", "FullValue", "AccruedInterest",
      "Duration", "ModifiedDuration", "Convexity", "RemainingCoupons", "AccruedFactor");

  /** The properties of a bond with dates. */
  private static final List<String> DATE_PROPERTIES =
      List.of("CouponPeriodDays", "CouponToSettlementDays", "SettlementToCouponDays",
          "NextCouponDate", "PreviousCouponDate");

  /** The coupons after the settlement. */
  private static final class Schedule {
    /**
     * the number of the coupons: an integer, <code>Infinity</code>, a symbolic number, or a real
     * number if the maturity is no coupon time
     */
    IExpr count;
    /** the time from the settlement to the next coupon in coupon intervals */
    IExpr toNext;
    /** the time from the previous coupon to the settlement in coupon intervals */
    IExpr accrued;
    /** the time of the next coupon for functions of the time */
    IExpr nextTime;
    /** the days of a bond with dates, otherwise <code>null</code> */
    LocalDate previous;
    LocalDate next;
    LocalDate settlement;
    /** the months between two coupons */
    int months;
    DayCount basis;
  }

  /** The conventions which count the days between two dates. */
  private enum DayCount {
    ACTUAL("ActualICMA"), //
    ACTUAL_ISDA("ActualISDA"), //
    ACTUAL_365("Actual/365"), //
    ACTUAL_360("Actual/360"), //
    ACTUAL_365L("Actual/365L"), //
    ACTUAL_AFB("ActualAFB"), //
    THIRTY_360("30/360"), //
    THIRTY_E_360("30E/360"), //
    THIRTY_E_360_GERMAN("30E/360German"), //
    THIRTY_E_PLUS_360("30E+/360");

    private final String name;

    DayCount(String name) {
      this.name = name;
    }

    /** The convention of a name, the actual days for <code>Automatic</code>, or <code>null</code>. */
    static DayCount of(IExpr basis) {
      if (basis == S.Automatic) {
        return ACTUAL;
      }
      return basis.isString()
          ? Arrays.stream(values()).filter(x -> basis.isString(x.name)).findFirst().orElse(null)
          : null;
    }

    /** The number of days from <code>from</code> to <code>to</code>. */
    long days(LocalDate from, LocalDate to) {
      int day1 = from.getDayOfMonth();
      int day2 = to.getDayOfMonth();
      boolean february1 = isEndOfFebruary(from);
      boolean february2 = isEndOfFebruary(to);
      long months = ChronoUnit.MONTHS.between(from.withDayOfMonth(1), to.withDayOfMonth(1));
      switch (this) {
        case THIRTY_360:
          if (february1) {
            day2 = february2 ? 30 : day2;
            day1 = 30;
          }
          day1 = Math.min(day1, 30);
          if (day1 == 30) {
            day2 = Math.min(day2, 30);
          }
          break;
        case THIRTY_E_360:
          day1 = Math.min(day1, 30);
          day2 = Math.min(day2, 30);
          break;
        case THIRTY_E_360_GERMAN:
          day1 = february1 ? 30 : Math.min(day1, 30);
          day2 = february2 ? 30 : Math.min(day2, 30);
          break;
        case THIRTY_E_PLUS_360:
          // the 31st counts as the first day of the next month
          break;
        default:
          return ChronoUnit.DAYS.between(from, to);
      }
      return 30 * months + day2 - day1;
    }

    /** The days of the coupon period, which has <code>months</code> months. */
    IExpr period(LocalDate previous, LocalDate settlement, LocalDate next, int months) {
      return this == ACTUAL ? F.ZZ(days(previous, next))
          : F.QQ((long) yearLength(previous, settlement, next, months) * months, 12);
    }

    /** The days of a year for a settlement in a coupon period. */
    private int yearLength(LocalDate previous, LocalDate settlement, LocalDate next, int months) {
      switch (this) {
        case ACTUAL_365:
          return 365;
        case ACTUAL_365L:
          return (months == 12 ? hasLeapDay(previous, next) : next.isLeapYear()) ? 366 : 365;
        case ACTUAL_ISDA:
          return next.isLeapYear() ? 366 : 365;
        case ACTUAL_AFB:
          return hasLeapDay(previous.minusDays(1), settlement.minusDays(1)) ? 366 : 365;
        default:
          return 360;
      }
    }

    private static boolean isEndOfFebruary(LocalDate date) {
      return date.getMonthValue() == 2 && date.getDayOfMonth() == date.lengthOfMonth();
    }

    /**
     * The time from the start <code>from</code> of a coupon period of <code>months</code> months
     * to <code>to</code> in years, where the period ends at <code>next</code>.
     */
    IExpr years(LocalDate from, LocalDate to, LocalDate next, int months) {
      long days = days(from, to);
      switch (this) {
        case ACTUAL:
          return F.QQ(days * months, 12 * ChronoUnit.DAYS.between(from, next));
        case ACTUAL_ISDA: {
          // the days in leap years and the days in other years
          long leap = 0;
          for (int year = from.getYear(); year <= to.getYear(); year++) {
            LocalDate first = LocalDate.of(year, 1, 1);
            if (first.isLeapYear()) {
              LocalDate begin = from.isAfter(first) ? from : first;
              LocalDate end = to.isBefore(first.plusYears(1)) ? to : first.plusYears(1);
              leap += ChronoUnit.DAYS.between(begin, end);
            }
          }
          return F.Plus(F.QQ(leap, 366), F.QQ(days - leap, 365));
        }
        case ACTUAL_AFB: {
          // whole years before the end, and the days of the rest
          int years = 0;
          while (!to.minusYears(years + 1L).isBefore(from)) {
            years++;
          }
          LocalDate rest = to.minusYears(years);
          return F.Plus(F.ZZ(years), F.QQ(ChronoUnit.DAYS.between(from, rest),
              yearLength(from, rest, next, months)));
        }
        default:
          return F.QQ(days, yearLength(from, to, next, months));
      }
    }

    /** Whether a 29 February is after <code>from</code> and not after <code>to</code>. */
    private static boolean hasLeapDay(LocalDate from, LocalDate to) {
      for (int year = from.getYear(); year <= to.getYear(); year++) {
        if (LocalDate.of(year, 1, 1).isLeapYear()) {
          LocalDate leapDay = LocalDate.of(year, 2, 29);
          if (leapDay.isAfter(from) && !leapDay.isAfter(to)) {
            return true;
          }
        }
      }
      return false;
    }
  }

  /** The bond at its settlement. */
  private static final class Bond {
    final Schedule schedule;
    final IExpr faceValue;
    final IExpr coupon;
    final IExpr interval;
    final IExpr redemption;
    final IExpr rate;
    /** the present values of 1 at the coupons for a list of rates, otherwise <code>null</code> */
    final List<IExpr> discounts;
    final EvalEngine engine;
    /** the sums of the present values times the powers 0, 1 and 2 of the time from settlement */
    private final IExpr[] moments = new IExpr[3];

    Bond(Schedule schedule, IExpr faceValue, IExpr coupon, IExpr interval, IExpr redemption,
        IExpr rate, List<IExpr> discounts, EvalEngine engine) {
      this.schedule = schedule;
      this.faceValue = faceValue;
      this.coupon = coupon;
      this.interval = interval;
      this.redemption = redemption;
      this.rate = rate;
      this.discounts = discounts;
      this.engine = engine;
    }

    /** Whether the rate isn't the same at every time. */
    private boolean hasVariableRate() {
      return discounts != null || rate.isPureFunction();
    }

    /** <code>1+r*q</code> */
    private IExpr growth() {
      return engine.evaluate(F.Plus(F.C1, F.Times(rate, interval)));
    }

    /** The coupon at the time <code>time</code>. */
    private IExpr payment(IExpr time) {
      return coupon.isPureFunction() ? F.unaryAST1(coupon, time)
          : F.Times(faceValue, coupon, interval);
    }

    /** The time of the coupon <code>j</code>, which is 1 for the next one. */
    private IExpr couponTime(IExpr j) {
      return F.Plus(schedule.nextTime, F.Times(interval, F.Subtract(j, F.C1)));
    }

    /** The coupon intervals from the settlement to the coupon <code>j</code>. */
    private IExpr intervals(IExpr j) {
      return F.Plus(schedule.toNext, j, F.CN1);
    }

    /** The present value of 1 at the coupon <code>j</code>. */
    private IExpr discount(IExpr j) {
      if (discounts != null) {
        return discounts.get(j.toIntDefault() - 1);
      }
      if (rate.isPureFunction()) {
        ISymbol x = F.Dummy();
        IExpr start =
            F.Subtract(schedule.nextTime, F.Times(interval, schedule.toNext));
        return F.Exp(F.Negate(F.Integrate(F.unaryAST1(rate, x),
            F.list(x, start, couponTime(j)))));
      }
      return F.Power(growth(), F.Negate(intervals(j)));
    }

    /**
     * The sum of the present values of all payments times <code>t^power</code> with the time
     * <code>t</code> from the settlement in years; {@link F#NIL} if it isn't known.
     */
    @AllowNIL
    IExpr moment(int power) {
      if (moments[power] == null) {
        moments[power] = computeMoment(power);
      }
      return moments[power];
    }

    @AllowNIL
    private IExpr computeMoment(int power) {
      int count = schedule.count.toIntDefault();
      IExpr coupons;
      if (count == 0) {
        // only the redemption at the settlement
        coupons = rate.isInexactNumber() ? F.CD0 : F.C0;
      } else if (count > 0 && count <= MAX_COUPONS
          && (coupon.isPureFunction() || hasVariableRate() || rate.isInexactNumber())) {
        IASTAppendable sum = F.PlusAlloc(count);
        for (int j = 1; j <= count; j++) {
          engine.checkTimeLimit();
          IExpr index = F.ZZ(j);
          IExpr term = F.Times(discount(index), time(index, power));
          sum.append(engine.evaluate(
              coupon.isPureFunction() ? F.Times(payment(couponTime(index)), term) : term));
        }
        coupons = coupon.isPureFunction() ? sum : F.Times(payment(F.C0), sum);
      } else if (hasVariableRate() || coupon.isPureFunction() && isReal(schedule.count)) {
        return F.NIL;
      } else if (coupon.isPureFunction()) {
        ISymbol j = F.Dummy();
        coupons = engine.evaluate(F.Sum(F.Times(payment(couponTime(j)), discount(j),
            time(j, power)), F.list(j, F.C1, schedule.count)));
        if (!coupons.isFree(S.Sum)) {
          return F.NIL;
        }
      } else {
        coupons = F.Times(payment(F.C0), F.Power(interval, power), annuity(power));
      }
      if (schedule.count.isInfinity()) {
        return engine.evaluate(coupons);
      }
      return engine.evaluate(F.Plus(coupons,
          F.Times(redemption, discount(schedule.count), time(schedule.count, power))));
    }

    /** <code>t^power</code> for the time <code>t</code> of the coupon <code>j</code>. */
    private IExpr time(IExpr j, int power) {
      return power == 0 ? F.C1 : F.Power(F.Times(interval, intervals(j)), power);
    }

    /**
     * The sum of <code>(w+j-1)^power*u^(1-w-j)</code> for <code>1 &lt;= j &lt;= n</code> with the
     * growth <code>u</code> and the time <code>w</code> to the next coupon, in closed form.
     */
    private IExpr annuity(int power) {
      IExpr n = schedule.count;
      IExpr u = growth();
      IExpr shift = F.Subtract(schedule.toNext, F.C1);
      if (rate.isZero()) {
        IExpr n1 = F.Plus(n, F.C1);
        IExpr linear = F.Times(F.C1D2, n, n1);
        IExpr square = F.Times(F.QQ(1, 6), n, n1, F.Plus(F.Times(F.C2, n), F.C1));
        return power == 0 ? n
            : power == 1 ? F.Plus(linear, F.Times(n, shift))
                : F.Plus(square, F.Times(F.C2, shift, linear), F.Times(n, F.Sqr(shift)));
      }
      IExpr i = F.Times(rate, interval);
      IExpr last = n.isInfinity() ? F.C0 : F.Power(u, F.Negate(n));
      // the sums of j^k*u^(-j)
      IExpr sum0 = F.Divide(F.Subtract(F.C1, last), i);
      IExpr sum = sum0;
      if (power > 0) {
        IExpr lastTerm = n.isInfinity() ? F.C0 : F.Times(n, last);
        IExpr sum1 = F.Divide(F.Subtract(F.Times(u, sum0), lastTerm), i);
        sum = F.Plus(F.Times(shift, sum0), sum1);
        if (power > 1) {
          lastTerm = n.isInfinity() ? F.C0 : F.Times(F.Sqr(F.Plus(n, F.C1)), last);
          IExpr sum2 = F.Divide(
              F.Plus(F.Times(F.C2, sum1), sum0, F.C1, F.Negate(lastTerm)), i);
          sum = F.Plus(F.Times(F.Sqr(shift), sum0), F.Times(F.C2, shift, sum1), sum2);
        }
      }
      return F.Times(F.Power(u, F.Negate(shift)), sum);
    }

    private IExpr accruedInterest() {
      return F.Times(payment(schedule.nextTime), schedule.accrued);
    }

    /** The value of a property, {@link F#NIL} if it isn't known. */
    @AllowNIL
    IExpr property(String name) {
      switch (name) {
        case "Value": {
          IExpr fullValue = moment(0);
          return fullValue.isNIL() ? F.NIL : F.Subtract(fullValue, accruedInterest());
        }
        case "FullValue":
          return moment(0);
        case "AccruedInterest":
          return accruedInterest();
        case "AccruedFactor":
          return schedule.accrued;
        case "Duration":
          return quotient(moment(1), F.C1);
        case "ModifiedDuration":
          return hasVariableRate() ? notApplicable() : quotient(moment(1), growth());
        case "Convexity": {
          if (hasVariableRate()) {
            return notApplicable();
          }
          IExpr moment1 = moment(1);
          IExpr moment2 = moment(2);
          if (moment1.isNIL() || moment2.isNIL()) {
            return F.NIL;
          }
          return quotient(F.Plus(moment2, F.Times(interval, moment1)), F.Sqr(growth()));
        }
        case "RemainingCoupons":
          return isReal(schedule.count) ? F.Ceiling(schedule.count) : schedule.count;
        default:
          return schedule.next == null ? notApplicable() : dateProperty(name);
      }
    }

    private static IExpr notApplicable() {
      return F.Missing("NotApplicable");
    }

    @AllowNIL
    private IExpr dateProperty(String name) {
      switch (name) {
        case "CouponPeriodDays":
          return schedule.basis.period(schedule.previous, schedule.settlement, schedule.next,
              schedule.months);
        case "CouponToSettlementDays":
          return F.ZZ(schedule.basis.days(schedule.previous, schedule.settlement));
        case "SettlementToCouponDays":
          return F.ZZ(schedule.basis.days(schedule.settlement, schedule.next));
        case "NextCouponDate":
          return day(schedule.next);
        case "PreviousCouponDate":
          return day(schedule.previous);
        default:
          return F.NIL;
      }
    }

    @AllowNIL
    private IExpr quotient(IExpr moment, IExpr factor) {
      IExpr fullValue = moment(0);
      return moment.isNIL() || fullValue.isNIL() ? F.NIL
          : F.Divide(moment, F.Times(fullValue, factor));
    }

    private static IExpr day(LocalDate date) {
      return DateObjectExpr.newInstance(date.atStartOfDay(), DateGranularity.DAY);
    }
  }

  @Override
  public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
    IExpr contract = ast.arg1();
    IExpr ambient = ast.arg2();
    IExpr faceValue = FinancialFunctions.lookup(contract, "FaceValue");
    IExpr coupon = FinancialFunctions.lookup(contract, "Coupon");
    IExpr maturity = FinancialFunctions.lookup(contract, "Maturity");
    if (faceValue == null || coupon == null || maturity == null) {
      return F.NIL;
    }
    IExpr interval = lookup(contract, "CouponInterval", F.C1);
    IExpr redemption = lookup(contract, "RedemptionValue", faceValue);
    IExpr rate = FinancialFunctions.lookup(ambient, "InterestRate");
    IExpr settlement = FinancialFunctions.lookup(ambient, "Settlement");
    DayCount basis = DayCount.of(lookup(ambient, "DayCountBasis", S.Automatic));
    if (rate == null || settlement == null || basis == null || coupon.isList()
        || !rate.isList() && rate.isNumericFunction(true)
            && !engine.evalTrue(F.Greater(F.Times(rate, interval), F.CN1))
            && interval.isNumericFunction(true)) {
      return F.NIL;
    }
    Schedule schedule = isDate(maturity) && isDate(settlement)
        ? dateSchedule(maturity, settlement, interval, basis)
        : timeSchedule(maturity, settlement, interval, engine);
    if (schedule == null || schedule.count.isInfinity() && rate.isNumericFunction(true)
        && !engine.evalTrue(F.Greater(rate, F.C0))) {
      return F.NIL;
    }
    List<IExpr> discounts = null;
    if (rate.isList()) {
      discounts = settlement.isZero() && schedule.next == null
          ? discounts((IAST) rate, interval, schedule.count.toIntDefault(), engine)
          : null;
      if (discounts == null) {
        return F.NIL;
      }
    }

    IExpr property = ast.argSize() == 3 ? ast.arg3() : F.stringx("Value");
    IAST names = property.isList() ? (IAST) property : F.list(property);
    IASTAppendable unknown = F.ListAlloc();
    for (IExpr name : names) {
      if (!name.isString("Rules") && !(name.isString() && (PROPERTIES.contains(name.toString())
          || DATE_PROPERTIES.contains(name.toString())))) {
        unknown.append(name);
      }
    }
    if (unknown.argSize() > 0) {
      // Check return parameters: `1`.
      return Errors.printMessage(S.FinancialBond, "checkretparam", F.list(unknown), engine);
    }
    Bond bond = new Bond(schedule, faceValue, coupon, interval, redemption, rate, discounts, engine);
    IASTAppendable values = F.ListAlloc(names.argSize());
    for (IExpr name : names) {
      IExpr value = name.isString("Rules") ? rules(bond) : bond.property(name.toString());
      if (value.isNIL()) {
        return F.NIL;
      }
      values.append(value);
    }
    return property.isList() ? values : values.arg1();
  }

  /** All properties of the bond as rules. */
  private static @AllowNIL IExpr rules(Bond bond) {
    IASTAppendable result = F.ListAlloc(PROPERTIES.size() + DATE_PROPERTIES.size());
    for (List<String> names : List.of(PROPERTIES,
        bond.schedule.next == null ? List.<String>of() : DATE_PROPERTIES)) {
      for (String name : names) {
        IExpr value = bond.property(name);
        if (value.isNIL()) {
          return F.NIL;
        }
        result.append(F.Rule(F.stringx(name), value));
      }
    }
    return result;
  }

  /**
   * The present values of 1 at the coupons up to the coupon <code>count</code> for a settlement at
   * the time 0. <code>rates</code> has the rates of the years 1, 2, ..., or rules <code>t -&gt; r
   * </code> with the effective yield <code>r</code> up to the time <code>t</code>, which give the
   * rates <code>f</code> between these times. A coupon interval <code>q</code> discounts with
   * <code>1/(1+f*q)</code>.
   *
   * @return <code>null</code> if the rates don't reach to the maturity, or if one of them changes
   *         inside of a coupon interval
   */
  private static List<IExpr> discounts(IAST rates, IExpr interval, int count, EvalEngine engine) {
    if (count < 1 || count > MAX_COUPONS || !isReal(interval)) {
      return null;
    }
    double q = interval.evalf();
    double previousTime = 0.0;
    IExpr previousGrowth = F.C1;
    IExpr value = F.C1;
    List<IExpr> result = new ArrayList<>(count);
    for (int i = 1; i < rates.size() && result.size() < count; i++) {
      IExpr rate = rates.get(i);
      double time = i;
      if (rate.isRule()) {
        IExpr key = rate.first();
        time = key.evalfNaN();
        if (!(time > previousTime)) {
          return null;
        }
        IExpr growth = F.Power(F.Plus(F.C1, rate.second()), key);
        IExpr length = i == 1 ? key : F.Subtract(key, rates.get(i - 1).first());
        rate = engine.evaluate(
            F.Subtract(F.Power(F.Divide(growth, previousGrowth), F.Power(length, F.CN1)), F.C1));
        previousGrowth = growth;
      } else if (rate.isList() || i > 1 && rates.get(i - 1).isRule()) {
        return null;
      }
      while (result.size() < count && (result.size() + 1) * q <= time + TIME_TOLERANCE) {
        engine.checkTimeLimit();
        if (result.size() * q < previousTime - TIME_TOLERANCE) {
          return null;
        }
        value = engine.evaluate(F.Divide(value, F.Plus(F.C1, F.Times(rate, interval))));
        result.add(value);
      }
      previousTime = time;
    }
    return result.size() == count ? result : null;
  }

  private static IExpr lookup(IExpr rules, String key, IExpr defaultValue) {
    IExpr value = FinancialFunctions.lookup(rules, key);
    return value == null ? defaultValue : value;
  }

  private static boolean isDate(IExpr expr) {
    return expr.isList() || expr.isString() || expr instanceof DateObjectExpr;
  }

  /**
   * The coupons of a bond with numbers as maturity and settlement.
   *
   * @return <code>null</code> if the settlement is after the maturity or the number of coupons is
   *         not known
   */
  private static Schedule timeSchedule(IExpr maturity, IExpr settlement, IExpr interval,
      EvalEngine engine) {
    if (isDate(maturity) || isDate(settlement)) {
      return null;
    }
    Schedule schedule = new Schedule();
    IExpr start = engine.evaluate(F.Divide(settlement, interval));
    IExpr end = maturity.isInfinity() ? maturity : engine.evaluate(F.Divide(maturity, interval));
    boolean finite = !maturity.isInfinity();
    if (!settlement.isZero() || finite && isReal(end)) {
      if (!isReal(start) || !isReal(interval) || interval.evalf() <= 0.0 || start.evalf() < 0.0
          || start.evalf() > Integer.MAX_VALUE
          || finite && (!isReal(end) || end.evalf() > Integer.MAX_VALUE)) {
        return null;
      }
      // the whole coupon intervals before the settlement
      IExpr elapsed = wholeOrSame(start);
      long previous = (long) Math.floor(elapsed.evalf());
      schedule.accrued = engine.evaluate(F.Subtract(elapsed, F.ZZ(previous)));
      if (finite) {
        schedule.count = wholeOrSame(engine.evaluate(F.Subtract(end, F.ZZ(previous))));
        double rest = schedule.count.evalf() - schedule.accrued.evalf();
        if (rest < 0.0 || rest == 0.0 && !schedule.count.isZero()) {
          return null;
        }
      } else {
        schedule.count = F.CInfinity;
      }
    } else {
      schedule.count = end;
      schedule.accrued = F.C0;
    }
    schedule.toNext = engine.evaluate(F.Subtract(F.C1, schedule.accrued));
    schedule.nextTime =
        engine.evaluate(F.Plus(settlement, F.Times(interval, schedule.toNext)));
    return schedule;
  }

  /** The integer next to a real number which differs from it only by a rounding error. */
  private static IExpr wholeOrSame(IExpr number) {
    double x = number.evalf();
    return number.isInexactNumber() && Math.abs(x - Math.rint(x)) < TIME_TOLERANCE
        ? F.ZZ((long) Math.rint(x))
        : number;
  }

  private static boolean isReal(IExpr expr) {
    return expr.isNumericFunction(true) && Double.isFinite(expr.evalfNaN());
  }

  /**
   * The coupons of a bond with dates as maturity and settlement.
   *
   * @return <code>null</code> if the settlement isn't before the maturity or the coupon interval is
   *         no number of months
   */
  private static Schedule dateSchedule(IExpr maturity, IExpr settlement, IExpr interval,
      DayCount basis) {
    DateTimeFunctions.DateSpec maturitySpec = DateTimeFunctions.dateSpec(maturity);
    DateTimeFunctions.DateSpec settlementSpec = DateTimeFunctions.dateSpec(settlement);
    double months = 12.0 * interval.evalfNaN();
    int m = (int) Math.rint(months);
    if (maturitySpec == null || settlementSpec == null || m < 1
        || !(Math.abs(months - m) < 1.0e-9)) {
      return null;
    }
    LocalDate end = maturitySpec.instant.toLocalDate();
    LocalDate date = settlementSpec.instant.toLocalDate();
    if (!date.isBefore(end)) {
      return null;
    }
    Schedule schedule = new Schedule();
    // the number of whole intervals from the next coupon to the maturity
    long whole = ChronoUnit.MONTHS.between(date, end) / m + 1;
    while (!monthsBefore(end, whole * m).isAfter(date)) {
      whole--;
    }
    schedule.settlement = date;
    schedule.next = monthsBefore(end, whole * m);
    schedule.previous = monthsBefore(end, (whole + 1) * m);
    schedule.months = m;
    schedule.basis = basis;
    schedule.count = F.ZZ(whole + 1);
    IExpr perYear = F.QQ(12, m);
    EvalEngine engine = EvalEngine.get();
    schedule.accrued = engine.evaluate(
        F.Times(perYear, basis.years(schedule.previous, date, schedule.next, m)));
    schedule.toNext = engine.evaluate(F.Subtract(F.C1, schedule.accrued));
    long years = ChronoUnit.YEARS.between(date, end);
    while (end.minusYears(years).isAfter(date)) {
      years++;
    }
    schedule.nextTime = F.QQ(12 * years - whole * m, 12);
    return schedule;
  }

  /** The date <code>months</code> months before; the last day of a month gives last days. */
  private static LocalDate monthsBefore(LocalDate date, long months) {
    LocalDate result = date.minusMonths(months);
    return date.getDayOfMonth() == date.lengthOfMonth()
        ? result.withDayOfMonth(result.lengthOfMonth())
        : result;
  }

  @Override
  public int[] expectedArgSize(IAST ast) {
    return ARGS_2_3;
  }

  @Override
  public int status() {
    return ImplementationStatus.PARTIAL_SUPPORT;
  }
}
