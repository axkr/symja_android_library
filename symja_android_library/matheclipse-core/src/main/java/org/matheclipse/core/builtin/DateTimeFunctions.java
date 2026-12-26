package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import java.math.BigInteger;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.stream.Stream;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.eval.interfaces.AbstractSymbolEvaluator;
import org.matheclipse.core.eval.util.OptionArgs;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.DateGranularity;
import org.matheclipse.core.expression.data.DateObjectExpr;
import org.matheclipse.core.expression.data.TimeObjectExpr;
import org.matheclipse.core.interfaces.Attribute;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.ISymbol;
import org.matheclipse.core.patternmatching.IPatternMatcher;
import com.google.common.math.DoubleMath;

/**
 * Date and time functions.
 *
 * <p>
 * All calculations are done on a {@link LocalDateTime} in the proleptic Gregorian calendar without
 * daylight saving time corrections and without leap seconds.
 * </p>
 */
public class DateTimeFunctions {

  /** The epoch of {@link S#AbsoluteTime}. */
  private static final LocalDateTime EPOCH_1900 = LocalDateTime.of(1900, 1, 1, 0, 0);

  /** The epoch of {@link S#UnixTime}. */
  private static final LocalDateTime EPOCH_1970 = LocalDateTime.of(1970, 1, 1, 0, 0);

  /**
   * Julian day number of 1970-01-01T00:00. Julian day 0 is noon of November 24th, 4714 BCE in the
   * proleptic Gregorian calendar.
   */
  private static final double JULIAN_DATE_EPOCH_1970 = 2440587.5;

  private static final long NANOS_PER_DAY = 86400_000_000_000L;

  private static final BigInteger NANOS_PER_SECOND = BigInteger.valueOf(1_000_000_000L);

  /**
   * See <a href="https://pangin.pro/posts/computation-in-static-initializer">Beware of computation
   * in static initializer</a>
   */
  private static class Initializer {

    private static void init() {
      S.$TimeZone.setEvaluator(new TimeZoneConstant());

      S.AbsoluteTime.setEvaluator(new AbsoluteTime());
      S.CalendarConvert.setEvaluator(new CalendarConvert());
      S.Clock.setEvaluator(new Clock());
      S.Date.setEvaluator(new Date());
      S.DateBounds.setEvaluator(new DateBounds());
      S.DateDifference.setEvaluator(new DateDifference());
      S.DateInterval.setEvaluator(new DateInterval());
      S.DateList.setEvaluator(new DateList());
      S.DateObject.setEvaluator(new DateObject());
      S.DateObjectQ.setEvaluator(new DateObjectQ());
      S.DateOverlapsQ.setEvaluator(new DateOverlapsQ());
      S.DatePlus.setEvaluator(new DatePlus());
      S.DateRange.setEvaluator(new DateRange());
      S.DateSelect.setEvaluator(new DateSelect());
      S.DateString.setEvaluator(new DateString());
      S.DateValue.setEvaluator(new DateValue());
      S.DateWithinQ.setEvaluator(new DateWithinQ());
      S.Dated.setEvaluator(new Dated());
      S.DayCount.setEvaluator(new DayCount());
      S.DayMatchQ.setEvaluator(new DayMatchQ());
      S.DayName.setEvaluator(new DayName());
      S.DayPlus.setEvaluator(new DayPlus());
      S.DayRange.setEvaluator(new DayRange());
      S.DayRound.setEvaluator(new DayRound());
      S.FromAbsoluteTime.setEvaluator(new FromAbsoluteTime());
      S.FromDateString.setEvaluator(new FromDateString());
      S.FromJulianDate.setEvaluator(new FromJulianDate());
      S.FromUnixTime.setEvaluator(new FromUnixTime());
      S.JulianDate.setEvaluator(new JulianDate());
      S.LeapYearQ.setEvaluator(new LeapYearQ());
      S.MaxDate.setEvaluator(new MaxDate());
      S.MidDate.setEvaluator(new MidDate());
      S.MinDate.setEvaluator(new MinDate());
      S.NextDate.setEvaluator(new NextDate());
      S.PreviousDate.setEvaluator(new PreviousDate());
      S.RandomDate.setEvaluator(new RandomDate());
      S.RandomTime.setEvaluator(new RandomTime());
      S.Tomorrow.setEvaluator(new Tomorrow());
      S.TimeObject.setEvaluator(new TimeObject());
      S.TimeZoneOffset.setEvaluator(new TimeZoneOffset());
      S.UnixTime.setEvaluator(new UnixTime());
      S.Yesterday.setEvaluator(new Yesterday());
    }
  }

  public static void initialize() {
    Initializer.init();
  }

  // ==================================================================================
  // date interpretation
  // ==================================================================================

  /**
   * The interpretation of an arbitrary expression as a date.
   *
   * <p>
   * Beside the {@link DateObjectExpr} - which has the granularity implied by the input and
   * therefore a truncated instant - the untruncated {@link #instant} is kept, because
   * {@link S#DateList}, {@link S#DateString} and {@link S#AbsoluteTime} must see for example the
   * <code>12:00</code> of <code>{1991, 6, 6.5}</code> even though the date list has only three
   * elements.
   * </p>
   */
  static final class DateSpec {
    /** the date object with the granularity implied by the input */
    final DateObjectExpr dateObject;

    /** the untruncated instant */
    final LocalDateTime instant;

    /** number of elements if the input was a date list, otherwise <code>0</code> */
    final int listSize;

    /** <code>true</code> if a component of the input was an inexact number */
    final boolean real;

    private DateSpec(DateObjectExpr dateObject, LocalDateTime instant, int listSize, boolean real) {
      this.dateObject = dateObject;
      this.instant = instant;
      this.listSize = listSize;
      this.real = real;
    }
  }

  /**
   * Interpret <code>expr</code> as a date in any of the standard date notations:
   * {@link DateObjectExpr}, a date list, a number of seconds since 1900, a date string or a
   * <code>{"string", {"element",...}}</code> pair.
   *
   * @return <code>null</code> if <code>expr</code> is not a date specification
   */
  static DateSpec dateSpec(IExpr expr) {
    return dateSpec(expr, null);
  }

  /**
   * @param granularity forces the granularity of the resulting date object, may be
   *        <code>null</code>
   */
  static DateSpec dateSpec(IExpr expr, DateGranularity granularity) {
    if (expr instanceof DateObjectExpr) {
      DateObjectExpr dateObject = (DateObjectExpr) expr;
      if (granularity != null) {
        dateObject = dateObject.withGranularity(granularity);
      }
      return new DateSpec(dateObject, dateObject.start(), 0, dateObject.isRealSeconds());
    }
    if (expr instanceof TimeObjectExpr) {
      return null;
    }
    if (expr.isList()) {
      IAST list = (IAST) expr;
      if (list.isEmpty()) {
        // DateList({}) is the current date
        LocalDateTime now = LocalDateTime.now();
        DateGranularity gran = granularity == null ? DateGranularity.INSTANT : granularity;
        return new DateSpec(DateObjectExpr.newInstance(gran.truncate(now), gran), now, 0, true);
      }
      if (list.argSize() == 2 && list.arg1().isString() && list.arg2().isList()) {
        LocalDateTime dateTime = parseFormatted(list.arg1().toString(), (IAST) list.arg2());
        if (dateTime == null) {
          return null;
        }
        DateGranularity gran = granularity == null ? DateGranularity.INSTANT : granularity;
        return new DateSpec(DateObjectExpr.newInstance(gran.truncate(dateTime), gran,
            DateObjectExpr.GREGORIAN, gran.isDateOnly() ? S.None : F.CD0, true), dateTime, 0, true);
      }
      boolean[] real = new boolean[1];
      LocalDateTime dateTime = dateTimeFromList(list, real);
      if (dateTime == null) {
        return null;
      }
      DateGranularity gran =
          granularity == null ? DateGranularity.ofListSize(list.argSize()) : granularity;
      if (gran == null) {
        return null;
      }
      DateObjectExpr dateObject = DateObjectExpr.newInstance(gran.truncate(dateTime), gran,
          DateObjectExpr.GREGORIAN, gran.isDateOnly() ? S.None : F.CD0, real[0]);
      return new DateSpec(dateObject, dateTime, list.argSize(), real[0]);
    }
    if (expr.isString()) {
      ParsedDateString parsed = parseDateString(expr.toString());
      if (parsed == null) {
        return null;
      }
      DateGranularity gran = granularity == null ? parsed.granularity : granularity;
      DateObjectExpr dateObject = DateObjectExpr.newInstance(gran.truncate(parsed.dateTime), gran,
          DateObjectExpr.GREGORIAN, gran.isDateOnly() ? S.None : F.CD0, false);
      return new DateSpec(dateObject, parsed.dateTime, 0, false);
    }
    if (expr.isNumber() && expr.isReal()) {
      double seconds = expr.evalf();
      LocalDateTime dateTime = plusSecondsOrNull(EPOCH_1900, seconds);
      if (dateTime == null) {
        return null;
      }
      DateGranularity gran = granularity == null ? DateGranularity.INSTANT : granularity;
      return new DateSpec(
          DateObjectExpr.newInstance(gran.truncate(dateTime), gran, DateObjectExpr.GREGORIAN,
              gran.isDateOnly() ? S.None : F.CD0, expr.isInexactNumber()),
          dateTime, 0, expr.isInexactNumber());
    }
    return null;
  }

  /** The days of 400 years of the Gregorian calendar, a whole number of weeks. */
  private static final BigInteger DAYS_OF_400_YEARS = BigInteger.valueOf(146097L);

  private static final BigInteger FOUR_HUNDRED = BigInteger.valueOf(400L);

  /**
   * A date given by a date list <code>{y, m, d, h, mi, s}</code> whose year is beyond the range of
   * {@link LocalDate}: the Gregorian calendar repeats after 400 years, weekdays included, so the
   * date is computed in a year of the same place in the 400 year cycle and the cycles are added to
   * its year again.
   */
  static final class FarDate {
    /** The date in a year of the cycle which starts with the year 2000. */
    final LocalDateTime date;

    /** The 400 year cycles to add to the year of {@link #date}. */
    final BigInteger cycles;

    private FarDate(LocalDateTime date, BigInteger cycles) {
      this.date = date;
      this.cycles = cycles;
    }

    /** The year as it is written in a date list, which has no year zero. */
    IExpr displayYear() {
      BigInteger year = cycles.multiply(FOUR_HUNDRED).add(BigInteger.valueOf(date.getYear()));
      return F.ZZ(year.signum() <= 0 ? year.subtract(BigInteger.ONE) : year);
    }

    IAST dateList() {
      return F.List(displayYear(), F.ZZ(date.getMonthValue()), F.ZZ(date.getDayOfMonth()),
          F.ZZ(date.getHour()), F.ZZ(date.getMinute()),
          F.num(date.getSecond() + date.getNano() / 1.0e9));
    }
  }

  /**
   * The date of a date list with an integer year beyond the range of {@link LocalDate}, an integer
   * month and an integer day of any size: the months beyond 12 and the days beyond the month are
   * carried over in closed form.
   *
   * @return <code>null</code> if <code>expr</code> isn't such a date list
   */
  static FarDate farDate(IExpr expr) {
    if (!expr.isList()) {
      return null;
    }
    IAST list = (IAST) expr;
    int argSize = list.argSize();
    if (argSize < 1 || argSize > 6 || !list.arg1().isInteger()
        || (argSize >= 2 && !list.arg2().isInteger())
        || (argSize >= 3 && !list.arg3().isInteger())) {
      return null;
    }
    BigInteger year = ((IInteger) list.arg1()).toBigNumerator();
    if (year.abs().compareTo(BigInteger.valueOf(100_000_000L)) < 0) {
      // in the range of LocalDate
      return null;
    }
    if (year.signum() < 0) {
      // there is no year zero: -1 is the astronomical year 0
      year = year.add(BigInteger.ONE);
    }
    BigInteger month =
        argSize >= 2 ? ((IInteger) list.arg2()).toBigNumerator() : BigInteger.ONE;
    BigInteger day = argSize >= 3 ? ((IInteger) list.arg3()).toBigNumerator() : BigInteger.ONE;
    // the year of the month, then whole 400 year cycles of the days
    BigInteger[] yearMonth =
        year.multiply(BigInteger.valueOf(12L)).add(month.subtract(BigInteger.ONE))
            .divideAndRemainder(BigInteger.valueOf(12L));
    if (yearMonth[1].signum() < 0) {
      yearMonth[0] = yearMonth[0].subtract(BigInteger.ONE);
      yearMonth[1] = yearMonth[1].add(BigInteger.valueOf(12L));
    }
    BigInteger[] dayCycles = day.subtract(BigInteger.ONE).divideAndRemainder(DAYS_OF_400_YEARS);
    if (dayCycles[1].signum() < 0) {
      dayCycles[0] = dayCycles[0].subtract(BigInteger.ONE);
      dayCycles[1] = dayCycles[1].add(DAYS_OF_400_YEARS);
    }
    BigInteger[] yearCycles = yearMonth[0].divideAndRemainder(FOUR_HUNDRED);
    if (yearCycles[1].signum() < 0) {
      yearCycles[0] = yearCycles[0].subtract(BigInteger.ONE);
      yearCycles[1] = yearCycles[1].add(FOUR_HUNDRED);
    }
    double[] time = new double[] {0.0, 0.0, 0.0};
    for (int i = 4; i <= argSize; i++) {
      double value = list.get(i).toDoubleDefault(Double.NaN);
      if (Double.isNaN(value)) {
        return null;
      }
      time[i - 4] = value;
    }
    LocalDateTime date = dateTimeOf(2000 + yearCycles[1].intValue(), yearMonth[1].intValue() + 1,
        dayCycles[1].intValue() + 1.0, time[0], time[1], time[2]);
    if (date == null) {
      return null;
    }
    return new FarDate(date, yearCycles[0].add(dayCycles[0]).subtract(BigInteger.valueOf(5L)));
  }

  /** Convenience wrapper which only returns the {@link DateObjectExpr}. */
  static DateObjectExpr toDateObject(IExpr expr) {
    DateSpec spec = dateSpec(expr);
    return spec == null ? null : spec.dateObject;
  }

  /**
   * Normalize a date list <code>{y}</code> ... <code>{y,m,d,h,mi,s}</code> to a
   * {@link LocalDateTime}.
   *
   * <p>
   * Out of range components are rolled over, including <code>0</code> and negative values. The day,
   * hour, minute and second components may be fractional.
   * </p>
   *
   * @param real set to <code>true</code> if one of the components was an inexact number
   * @return <code>null</code> if <code>list</code> is not a date list
   */
  static LocalDateTime dateTimeFromList(IAST list, boolean[] real) {
    int argSize = list.argSize();
    if (argSize < 1 || argSize > 6) {
      return null;
    }
    int displayYear = list.arg1().toIntDefault();
    if (!F.isPresent(displayYear)) {
      return null;
    }
    int month = 1;
    if (argSize >= 2) {
      month = list.arg2().toIntDefault();
      if (!F.isPresent(month)) {
        return null;
      }
    }
    double[] rest = new double[] {1.0, 0.0, 0.0, 0.0};
    for (int i = 3; i <= argSize; i++) {
      IExpr arg = list.get(i);
      double value = arg.toDoubleDefault(Double.NaN);
      if (Double.isNaN(value)) {
        return null;
      }
      if (arg.isInexactNumber()) {
        real[0] = true;
      }
      rest[i - 3] = value;
    }
    return dateTimeOf(DateObjectExpr.toJavaYear(displayYear), month, rest[0], rest[1], rest[2],
        rest[3]);
  }

  /**
   * Build a {@link LocalDateTime} from possibly out of range and possibly fractional components.
   *
   * <p>
   * Out of range means a month of zero or a day beyond the end of one, which normalise into the
   * neighbouring month or year. It does not extend to components that no date can hold at all: a
   * year of 2147483647 is past what {@link LocalDate} accepts, and a component that is not a finite
   * number is not a date component. Both answer <code>null</code>, the same way the rest of the
   * date specification reader reports something it cannot read - callers check for it.
   *
   * @return the date, or <code>null</code> if these components do not describe one
   */
  static LocalDateTime dateTimeOf(int year, int month, double day, double hour, double minute,
      double second) {
    if (!Double.isFinite(day) || !Double.isFinite(hour) || !Double.isFinite(minute)
        || !Double.isFinite(second)) {
      return null;
    }
    long monthIndex = (long) year * 12L + (month - 1L);
    int normYear = (int) Math.floorDiv(monthIndex, 12L);
    int normMonth = (int) Math.floorMod(monthIndex, 12L) + 1;
    long dayInt = (long) Math.floor(day);
    long hourInt = (long) Math.floor(hour);
    long minuteInt = (long) Math.floor(minute);
    long secondInt = (long) Math.floor(second);
    double fractionSeconds = (day - dayInt) * 86400.0 //
        + (hour - hourInt) * 3600.0 //
        + (minute - minuteInt) * 60.0 //
        + (second - secondInt);
    try {
      return LocalDateTime.of(normYear, normMonth, 1, 0, 0) //
          .plusDays(dayInt - 1) //
          .plusHours(hourInt) //
          .plusMinutes(minuteInt) //
          .plusSeconds(secondInt) //
          .plusNanos(Math.round(fractionSeconds * 1.0e9));
    } catch (DateTimeException | ArithmeticException e) {
      return null;
    }
  }

  /**
   * {@link #plusSeconds} for a count of seconds that may not land on the calendar at all, which is
   * what a number reaching {@link #dateSpec(IExpr)} can be.
   *
   * <p>
   * Two ways to miss. A number large enough carries the date past the range of
   * {@link LocalDate#ofEpochDay(long)}, which complains rather than answering, and
   * <code>DayMatchQ(9223372036854775807, 2)</code> failed with that complaint instead of the
   * unevaluated expression WMA gives. A {@code NaN} misses more quietly: narrowing it to a long
   * gives <code>0</code>, so the date would come back as the 1900 epoch itself, which is a wrong
   * answer rather than no answer.
   *
   * @return the date, or <code>null</code> if <code>seconds</code> does not denote one
   */
  static LocalDateTime plusSecondsOrNull(LocalDateTime dateTime, double seconds) {
    if (!Double.isFinite(seconds)) {
      return null;
    }
    try {
      return plusSeconds(dateTime, seconds);
    } catch (DateTimeException | ArithmeticException e) {
      return null;
    }
  }

  /**
   * The exact number of nanoseconds from {@code from} to {@code to}.
   *
   * <p>
   * {@link Duration#toNanos()} cannot be used: a long holds only about 292 years of nanoseconds, so
   * it throws an {@code ArithmeticException} for any pair of dates further apart than that - which
   * is every difference reaching back past the 1900 epoch that a bare number denotes. Seconds and
   * the nanosecond adjustment are each well within range, and Java normalises the adjustment to be
   * non-negative, so combining them signs correctly.
   */
  static BigInteger nanosBetween(LocalDateTime from, LocalDateTime to) {
    Duration duration = Duration.between(from, to);
    return BigInteger.valueOf(duration.getSeconds()).multiply(NANOS_PER_SECOND)
        .add(BigInteger.valueOf(duration.getNano()));
  }

  /**
   * Move {@code origin} by an exact number of nanoseconds, which can be more than a long holds.
   *
   * @return the date, or <code>null</code> if the offset carries it off the calendar
   */
  static LocalDateTime plusNanos(LocalDateTime origin, BigInteger nanos) {
    BigInteger[] secondsAndNanos = nanos.divideAndRemainder(NANOS_PER_SECOND);
    if (secondsAndNanos[0].bitLength() >= 63) {
      return null;
    }
    try {
      return origin.plusSeconds(secondsAndNanos[0].longValue())
          .plusNanos(secondsAndNanos[1].longValue());
    } catch (DateTimeException | ArithmeticException e) {
      return null;
    }
  }

  /** Add a possibly fractional number of seconds to a date. */
  static LocalDateTime plusSeconds(LocalDateTime dateTime, double seconds) {
    long whole = (long) Math.floor(seconds);
    long nanos = Math.round((seconds - whole) * 1.0e9);
    return dateTime.plusSeconds(whole).plusNanos(nanos);
  }

  // ==================================================================================
  // date string parsing
  // ==================================================================================

  private static final class ParsedDateString {
    final LocalDateTime dateTime;
    final DateGranularity granularity;

    private ParsedDateString(LocalDateTime dateTime, DateGranularity granularity) {
      this.dateTime = dateTime;
      this.granularity = granularity;
    }
  }

  private static final String[] MONTH_NAMES = new String[] {"january", "february", "march", "april",
      "may", "june", "july", "august", "september", "october", "november", "december"};

  /** Map a full or abbreviated english month name to <code>1..12</code>, or <code>-1</code>. */
  private static int monthOfName(String name) {
    String lower = name.toLowerCase(Locale.US);
    for (int i = 0; i < MONTH_NAMES.length; i++) {
      if (MONTH_NAMES[i].equals(lower) || MONTH_NAMES[i].substring(0, 3).equals(lower)) {
        return i + 1;
      }
    }
    return -1;
  }

  /**
   * Parse a date string in one of the commonly used notations.
   *
   * @return <code>null</code> if the string cannot be interpreted as a date
   */
  private static ParsedDateString parseDateString(String str) {
    String text = str.trim();
    if (text.isEmpty()) {
      return null;
    }
    // split off a time of day, on the 24 hour clock or the 12 hour one - "July 1, 2022 12:00 am"
    // is how the Wolfram Language writes the dates of a DateRange of strings
    LocalTime time = null;
    java.util.regex.Matcher timeMatcher = java.util.regex.Pattern
        .compile("[T ](\\d{1,2}):(\\d{2})(?::(\\d{2}(?:\\.\\d+)?))?\\s*([AaPp]\\.?[Mm]\\.?)?\\s*$")
        .matcher(text);
    if (timeMatcher.find()) {
      int hour = Integer.parseInt(timeMatcher.group(1));
      int minute = Integer.parseInt(timeMatcher.group(2));
      double second = timeMatcher.group(3) == null ? 0.0 : Double.parseDouble(timeMatcher.group(3));
      int wholeSecond = (int) second;
      int nanos = (int) Math.round((second - wholeSecond) * 1.0e9);
      String meridiem = timeMatcher.group(4);
      if (meridiem != null) {
        if (hour < 1 || hour > 12) {
          return null;
        }
        boolean pm = Character.toLowerCase(meridiem.charAt(0)) == 'p';
        hour = hour % 12 + (pm ? 12 : 0);
      }
      if (hour > 23 || minute > 59 || wholeSecond > 59) {
        return null;
      }
      time = LocalTime.of(hour, minute, wholeSecond, nanos);
      text = text.substring(0, timeMatcher.start()).trim();
    }

    LocalDate date = parseDateOnly(text);
    if (date == null) {
      return null;
    }
    if (time != null) {
      return new ParsedDateString(LocalDateTime.of(date, time), DateGranularity.INSTANT);
    }
    if (text.matches("-?\\d{1,6}")) {
      return new ParsedDateString(date.atStartOfDay(), DateGranularity.YEAR);
    }
    if (text.matches("-?\\d{1,6}[-/]\\d{1,2}")) {
      return new ParsedDateString(date.atStartOfDay(), DateGranularity.MONTH);
    }
    return new ParsedDateString(date.atStartOfDay(), DateGranularity.DAY);
  }

  /** A leading day of the week, as in <code>"Wed 4 Jan 2012"</code>. */
  private static final java.util.regex.Pattern WEEKDAY_PREFIX = java.util.regex.Pattern.compile(
      "^(?i:mon|tue|tues|wed|thu|thur|thurs|fri|sat|sun)(?i:day|nesday|rsday|urday)?\\.?,?\\s+");

  /** A year after a month name: two digits are a year of 1970 ... 2069. */
  private static int yearOf(String digits) {
    if (digits.length() == 2) {
      int year = Integer.parseInt(digits);
      return year < 70 ? 2000 + year : 1900 + year;
    }
    return DateObjectExpr.toJavaYear(Integer.parseInt(digits));
  }

  /** Parse the date part of a date string. */
  private static LocalDate parseDateOnly(String text) {
    try {
      text = WEEKDAY_PREFIX.matcher(text).replaceFirst("");
      // 2026, 2026-07, 2026-07-15
      java.util.regex.Matcher m = java.util.regex.Pattern
          .compile("^(-?\\d{1,6})(?:[-/](\\d{1,2})(?:[-/](\\d{1,2}))?)?$").matcher(text);
      if (m.matches()) {
        int year = Integer.parseInt(m.group(1));
        int month = m.group(2) == null ? 1 : Integer.parseInt(m.group(2));
        int day = m.group(3) == null ? 1 : Integer.parseInt(m.group(3));
        try {
          return LocalDate.of(DateObjectExpr.toJavaYear(year), month, day);
        } catch (DateTimeException dte) {
          // 31/10/91 is no year 31: the day comes first
        }
      }
      // 31/10/1991 or 31/10/91 - day first, because a leading four digit group was matched above
      m = java.util.regex.Pattern.compile("^(\\d{1,2})[-./](\\d{1,2})[-./](\\d{2}|\\d{4})$")
          .matcher(text);
      if (m.matches()) {
        int day = Integer.parseInt(m.group(1));
        int month = Integer.parseInt(m.group(2));
        int year = expandYear(Integer.parseInt(m.group(3)), m.group(3).length());
        return LocalDate.of(year, month, day);
      }
      // 6 June 1991, 4th July 1776, 1 Feb 2024
      m = java.util.regex.Pattern
          .compile("^(\\d{1,2})(?:st|nd|rd|th)?\\.?\\s+([A-Za-z]+)\\.?,?\\s+(-?\\d{1,6})$")
          .matcher(text);
      if (m.matches()) {
        int month = monthOfName(m.group(2));
        if (month > 0) {
          return LocalDate.of(yearOf(m.group(3)), month, Integer.parseInt(m.group(1)));
        }
        return null;
      }
      // July 4, 1776 / Jan 8th, 2022 / Feb 1 2024 / March 5, 2025
      m = java.util.regex.Pattern
          .compile("^([A-Za-z]+)\\.?\\s+(\\d{1,2})(?:st|nd|rd|th)?,?\\s+(-?\\d{1,6})$")
          .matcher(text);
      if (m.matches()) {
        int month = monthOfName(m.group(1));
        if (month > 0) {
          return LocalDate.of(yearOf(m.group(3)), month, Integer.parseInt(m.group(2)));
        }
        return null;
      }
      // Jan1, Jan 8th, 1 Feb, 4July - a day without a year is one of this year
      m = java.util.regex.Pattern.compile("^([A-Za-z]+)\\.?\\s*(\\d{1,2})(?:st|nd|rd|th)?$")
          .matcher(text);
      if (m.matches() && monthOfName(m.group(1)) > 0) {
        return LocalDate.of(LocalDate.now().getYear(), monthOfName(m.group(1)),
            Integer.parseInt(m.group(2)));
      }
      m = java.util.regex.Pattern.compile("^(\\d{1,2})(?:st|nd|rd|th)?\\s*([A-Za-z]+)\\.?$")
          .matcher(text);
      if (m.matches() && monthOfName(m.group(2)) > 0) {
        return LocalDate.of(LocalDate.now().getYear(), monthOfName(m.group(2)),
            Integer.parseInt(m.group(1)));
      }
    } catch (RuntimeException rex) {
      return null;
    }
    return null;
  }

  /** Expand a two digit year. */
  private static int expandYear(int year, int digits) {
    if (digits > 2) {
      return year;
    }
    return year < 50 ? 2000 + year : 1900 + year;
  }

  /**
   * Parse a date string with an explicit list of format elements, for example
   * <code>{"01/02/03", {"Day", "Month", "YearShort"}}</code>.
   *
   * @return <code>null</code> if the string does not match the elements
   */
  private static LocalDateTime parseFormatted(String str, IAST elements) {
    int year = 1900;
    int month = 1;
    int day = 1;
    int hour = 0;
    int minute = 0;
    int second = 0;
    boolean yearSeen = false;
    int position = 0;
    String text = str;
    for (int i = 1; i < elements.size(); i++) {
      IExpr element = elements.get(i);
      if (!element.isString()) {
        return null;
      }
      String name = element.toString();
      if (isSeparatorElement(name)) {
        // literal separator - skip it if it is there
        while (position < text.length() && !Character.isLetterOrDigit(text.charAt(position))) {
          position++;
        }
        continue;
      }
      // skip any separator characters before a value
      while (position < text.length() && !Character.isLetterOrDigit(text.charAt(position))) {
        position++;
      }
      if (position >= text.length()) {
        return null;
      }
      if (Character.isDigit(text.charAt(position))) {
        int end = position;
        while (end < text.length() && Character.isDigit(text.charAt(end))) {
          end++;
        }
        String digits = text.substring(position, end);
        int value = Integer.parseInt(digits);
        position = end;
        switch (name) {
          case "Year":
            year = value;
            yearSeen = true;
            break;
          case "YearShort":
            year = expandYear(value, digits.length());
            yearSeen = true;
            break;
          case "Month":
          case "MonthShort":
            month = value;
            break;
          case "Day":
          case "DayShort":
            day = value;
            break;
          case "Hour":
          case "Hour24":
          case "Hour12":
          case "HourShort":
            hour = value;
            break;
          case "Minute":
          case "MinuteShort":
            minute = value;
            break;
          case "Second":
          case "SecondShort":
            second = value;
            break;
          default:
            return null;
        }
      } else {
        int end = position;
        while (end < text.length() && Character.isLetter(text.charAt(end))) {
          end++;
        }
        String word = text.substring(position, end);
        position = end;
        switch (name) {
          case "MonthName":
          case "MonthNameShort":
            month = monthOfName(word);
            if (month < 0) {
              return null;
            }
            break;
          case "DayName":
          case "DayNameShort":
            break;
          case "AMPM":
          case "AMPMLowerCase":
            if (word.equalsIgnoreCase("PM") && hour < 12) {
              hour += 12;
            } else if (word.equalsIgnoreCase("AM") && hour == 12) {
              hour = 0;
            }
            break;
          default:
            return null;
        }
      }
    }
    if (!yearSeen) {
      year = LocalDateTime.now().getYear();
    }
    try {
      return dateTimeOf(DateObjectExpr.toJavaYear(year), month, day, hour, minute, second);
    } catch (RuntimeException rex) {
      return null;
    }
  }

  /** <code>true</code> for a format element which is not a date element but a literal separator. */
  private static boolean isSeparatorElement(String name) {
    return DateObjectExpr.dateElementIndex(name) < 0;
  }

  /** The default date format, i.e. <code>Mon 1 Jan 1900 00:00:00</code>. */
  private static final String[] DEFAULT_DATE_TIME_FORMAT = new String[] {"DayNameShort", " ",
      "DayShort", " ", "MonthNameShort", " ", "Year", " ", "Hour24", ":", "Minute", ":", "Second"};

  /** The default format for a date object which carries no time of day. */
  private static final String[] DEFAULT_DATE_FORMAT =
      new String[] {"DayNameShort", " ", "DayShort", " ", "MonthNameShort", " ", "Year"};

  /**
   * The named {@link S#DateString} formats which expand to a list of elements. Single date elements
   * such as <code>"Year"</code> are handled by {@link DateObjectExpr#dateElement} directly.
   */
  private static String[] namedFormat(String name) {
    switch (name) {
      case "ISODate":
        return new String[] {"ISOYear", "-", "Month", "-", "Day"};
      case "ISOTime":
        return new String[] {"Hour24", ":", "Minute", ":", "Second"};
      case "ISODateTime":
        return new String[] {"ISOYear", "-", "Month", "-", "Day", "T", "Hour24", ":", "Minute", ":",
            "Second"};
      case "Date":
        return new String[] {"DayName", " ", "DayShort", " ", "MonthName", " ", "Year"};
      case "DateShort":
        return DEFAULT_DATE_FORMAT;
      case "Time":
        return new String[] {"Hour24", ":", "Minute", ":", "Second"};
      case "DateTime":
        return new String[] {"DayName", " ", "DayShort", " ", "MonthName", " ", "Year", " ",
            "Hour24", ":", "Minute", ":", "Second"};
      case "DateTimeShort":
        return DEFAULT_DATE_TIME_FORMAT;
      default:
        return null;
    }
  }

  /**
   * Format <code>date</code> with a list of format elements. Elements which are not date elements
   * are concatenated literally.
   */
  private static String formatDate(LocalDateTime date, DateObjectExpr dateObject, IAST elements) {
    StringBuilder buf = new StringBuilder();
    for (int i = 1; i < elements.size(); i++) {
      IExpr element = elements.get(i);
      if (element.isString()) {
        appendFormatElement(buf, date, dateObject, element.toString());
      } else {
        buf.append(element.toString());
      }
    }
    return buf.toString();
  }

  private static String formatDate(LocalDateTime date, DateObjectExpr dateObject,
      String[] elements) {
    StringBuilder buf = new StringBuilder();
    for (String element : elements) {
      appendFormatElement(buf, date, dateObject, element);
    }
    return buf.toString();
  }

  private static void appendFormatElement(StringBuilder buf, LocalDateTime date,
      DateObjectExpr dateObject, String name) {
    String[] expanded = namedFormat(name);
    if (expanded != null) {
      for (String element : expanded) {
        appendFormatElement(buf, date, dateObject, element);
      }
      return;
    }
    IExpr value = DateObjectExpr.dateElement(name, date, dateObject, true);
    if (value.isPresent()) {
      buf.append(value.toString());
    } else {
      // "Any other string given in the list of elements is concatenated literally"
      buf.append(name);
    }
  }

  // ==================================================================================
  // absolute time / unix time / julian date
  // ==================================================================================

  /** Seconds since 1900-01-01, as an exact integer if possible. */
  static IExpr absoluteTime(LocalDateTime date, boolean real) {
    long seconds = ChronoUnit.SECONDS.between(EPOCH_1900, date);
    int nanos = date.getNano();
    if (real || nanos != 0) {
      return F.num(seconds + nanos / 1.0e9);
    }
    return F.ZZ(seconds);
  }

  /**
   * Whole seconds since 1970-01-01. WMA's <code>UnixTime</code> is always an integer and drops a
   * fraction of a second: <code>UnixTime({2020,1,1,0,0,0.6})</code> and
   * <code>UnixTime({2020,1,1,0,0,0.4})</code> are the same.
   */
  static IExpr unixTime(LocalDateTime date) {
    // toEpochSecond() rounds towards negative infinity, also before 1970
    return F.ZZ(date.toEpochSecond(ZoneOffset.UTC));
  }

  /** The Julian date of a {@link LocalDateTime}. */
  static double julianDate(LocalDateTime date) {
    long epochDay = date.toLocalDate().toEpochDay();
    double dayFraction = date.toLocalTime().toNanoOfDay() / (double) NANOS_PER_DAY;
    return JULIAN_DATE_EPOCH_1970 + epochDay + dayFraction;
  }

  /** Create a date object at instant granularity in the given time zone. */
  private static DateObjectExpr instantObject(LocalDateTime date, IExpr timeZone,
      boolean realSeconds) {
    return DateObjectExpr.newInstance(date, DateGranularity.INSTANT, DateObjectExpr.GREGORIAN,
        timeZone, realSeconds);
  }

  // ==================================================================================
  // granularity and unit helpers
  // ==================================================================================

  /**
   * Map a granularity name to a {@link DateGranularity}.
   *
   * @return <code>null</code> if <code>expr</code> is not a granularity name
   */
  static DateGranularity toGranularity(IExpr expr) {
    if (expr.isString()) {
      return DateGranularity.of(expr.toString());
    }
    return null;
  }

  /**
   * The calendar unit denoted by a unit name such as <code>"Months"</code>. Both the singular and
   * the plural form are accepted.
   *
   * @return <code>null</code> if <code>name</code> is not a calendar unit
   */
  static String toCalendarUnit(String name) {
    String singular = name.endsWith("s") ? name.substring(0, name.length() - 1) : name;
    switch (singular) {
      case "Year":
      case "Quarter":
      case "Month":
      case "Week":
      case "Day":
      case "Hour":
      case "Minute":
      case "Second":
        return singular;
      default:
        return null;
    }
  }

  /**
   * The calendar unit of <code>DatePlus</code>: the units of {@link #toCalendarUnit(String)}, the
   * longer units <code>"Decade"</code>, <code>"Century"</code> and <code>"Millennium"</code> and
   * the day kinds <code>"BusinessDay"</code>, <code>"Weekday"</code>, <code>"Weekend"</code> and
   * <code>"Monday"</code> to <code>"Sunday"</code>. The day kinds are singular only.
   *
   * @return <code>null</code> if <code>name</code> is no such unit
   */
  static String toIncrementUnit(String name) {
    String unit = toCalendarUnit(name);
    if (unit != null) {
      return unit;
    }
    switch (name) {
      case "Decades":
        return "Decade";
      case "Centuries":
        return "Century";
      case "Millennia":
        return "Millennium";
      default:
        break;
    }
    switch (name) {
      case "Decade":
      case "Century":
      case "Millennium":
      case "BusinessDay":
      case "Weekday":
      case "Weekend":
      case "Monday":
      case "Tuesday":
      case "Wednesday":
      case "Thursday":
      case "Friday":
      case "Saturday":
      case "Sunday":
        return name;
      default:
        return null;
    }
  }

  /**
   * Step <code>count</code> times to the next (for a negative count the previous) day of the kind
   * <code>unit</code>: a business day (Monday to Friday), a weekend day or a named day of the week.
   *
   * @return <code>null</code> if <code>unit</code> is no day kind or <code>count</code> is not
   *         integral
   */
  private static LocalDateTime plusDayKind(LocalDateTime date, String unit, double count) {
    java.util.function.Predicate<java.time.DayOfWeek> wanted;
    switch (unit) {
      case "BusinessDay":
      case "Weekday":
        wanted = d -> d != java.time.DayOfWeek.SATURDAY && d != java.time.DayOfWeek.SUNDAY;
        break;
      case "Weekend":
        wanted = d -> d == java.time.DayOfWeek.SATURDAY || d == java.time.DayOfWeek.SUNDAY;
        break;
      default:
        java.time.DayOfWeek named;
        try {
          named = java.time.DayOfWeek.valueOf(unit.toUpperCase(java.util.Locale.US));
        } catch (IllegalArgumentException iae) {
          return null;
        }
        wanted = d -> d == named;
        break;
    }
    if (count != Math.rint(count) || Math.abs(count) > 1_000_000) {
      return null;
    }
    long steps = (long) Math.abs(count);
    int direction = count < 0 ? -1 : 1;
    LocalDateTime result = date;
    EvalEngine engine = EvalEngine.get();
    for (long i = 0; i < steps; i++) {
      if ((i & 0xFFF) == 0) {
        engine.checkTimeLimit();
      }
      do {
        result = result.plusDays(direction);
      } while (!wanted.test(result.getDayOfWeek()));
    }
    return result;
  }

  /**
   * Add <code>count</code> calendar units to a date. Month and year arithmetic clips to the end of
   * the target month, i.e. the &quot;RollBackward&quot; method.
   */
  static LocalDateTime plusCalendarUnit(LocalDateTime date, String unit, double count,
      String calendar) {
    switch (unit) {
      case "Year":
        return plusMonths(date, 12, count, calendar);
      case "Quarter":
        return plusMonths(date, 3, count, calendar);
      case "Month":
        return plusMonths(date, 1, count, calendar);
      case "Week":
        return plusSecondsOrNull(date, count * 7 * 86400.0);
      case "Day":
        return plusSecondsOrNull(date, count * 86400.0);
      case "Hour":
        return plusSecondsOrNull(date, count * 3600.0);
      case "Minute":
        return plusSecondsOrNull(date, count * 60.0);
      case "Second":
        return plusSecondsOrNull(date, count);
      // the longer units count in years, so 1.5 decades are 15 years and 0.3 decades exactly 3
      case "Decade":
        return plusMonths(date, 12, years(count, 10), calendar);
      case "Century":
        return plusMonths(date, 12, years(count, 100), calendar);
      case "Millennium":
        return plusMonths(date, 12, years(count, 1000), calendar);
      default:
        return plusDayKind(date, unit, count);
    }
  }

  /**
   * The number of years in <code>count</code> units of <code>yearsPerUnit</code> years, multiplied
   * in decimal so that a count such as <code>0.3</code> gives exactly <code>3</code> decades' years.
   */
  private static double years(double count, int yearsPerUnit) {
    if (!Double.isFinite(count)) {
      return count;
    }
    return java.math.BigDecimal.valueOf(count).multiply(java.math.BigDecimal.valueOf(yearsPerUnit))
        .doubleValue();
  }

  /**
   * Add {@code count} units of {@code monthsPerUnit} months each, where a fractional count is that
   * fraction of the unit the whole ones end in.
   *
   * <p>
   * A calendar unit has no fixed length - a year is 365 days or 366, a month 28 to 31 - so the
   * fraction has to be measured against the one unit it falls in: half a year from 2020-01-01 is
   * half of the 366 days of 2020, and from 2021-01-01 half of 365. A whole count moves by whole
   * calendar units as it always did, so the day of the month is kept.
   */
  private static LocalDateTime plusMonths(LocalDateTime date, int monthsPerUnit, double count,
      String calendar) {
    if (!Double.isFinite(count)) {
      return null;
    }
    double whole = Math.floor(count);
    LocalDateTime base;
    try {
      base = DateObjectExpr.plusMonths(date, (long) whole * monthsPerUnit, calendar);
    } catch (DateTimeException | ArithmeticException e) {
      return null;
    }
    double fraction = count - whole;
    if (fraction == 0.0) {
      return base;
    }
    double unitSeconds =
        Duration.between(base, DateObjectExpr.plusMonths(base, monthsPerUnit, calendar)).toNanos()
            / 1.0e9;
    return plusSecondsOrNull(base, fraction * unitSeconds);
  }

  /** <code>true</code> if the unit is finer than a day. */
  private static boolean isTimeUnit(String unit) {
    return "Hour".equals(unit) || "Minute".equals(unit) || "Second".equals(unit);
  }

  /**
   * Extract the <code>{count, unit}</code> increments of a {@link S#DatePlus} or
   * {@link S#DateRange} increment specification.
   *
   * @return <code>null</code> if <code>expr</code> is not an increment specification
   */
  static List<Object[]> toIncrements(IExpr expr) {
    List<Object[]> result = new ArrayList<Object[]>();
    if (expr.isQuantity()) {
      IAST quantity = (IAST) expr;
      if (!quantity.arg2().isString()) {
        return null;
      }
      String unit = toIncrementUnit(quantity.arg2().toString());
      if (unit == null) {
        return null;
      }
      double count = quantity.arg1().toDoubleDefault(Double.NaN);
      if (Double.isNaN(count)) {
        return null;
      }
      result.add(new Object[] {unit, Double.valueOf(count)});
      return result;
    }
    if (expr.isString()) {
      String unit = toIncrementUnit(expr.toString());
      if (unit == null) {
        return null;
      }
      result.add(new Object[] {unit, Double.valueOf(1.0)});
      return result;
    }
    if (expr.isList()) {
      IAST list = (IAST) expr;
      if (list.argSize() == 2 && list.arg2().isString()) {
        String unit = toIncrementUnit(list.arg2().toString());
        double count = list.arg1().toDoubleDefault(Double.NaN);
        if (unit == null || Double.isNaN(count)) {
          return null;
        }
        result.add(new Object[] {unit, Double.valueOf(count)});
        return result;
      }
      for (int i = 1; i < list.size(); i++) {
        List<Object[]> nested = toIncrements(list.get(i));
        if (nested == null) {
          return null;
        }
        result.addAll(nested);
      }
      return result;
    }
    if (expr.isNumber() && expr.isReal()) {
      double count = expr.evalf();
      result.add(new Object[] {"Day", Double.valueOf(count)});
      return result;
    }
    return null;
  }

  /** Apply a list of increments in the order they are given. */
  static LocalDateTime applyIncrements(LocalDateTime date, List<Object[]> increments) {
    return applyIncrements(date, increments, DateObjectExpr.GREGORIAN);
  }

  /** Apply a list of increments, with the months and years of a calendar. */
  static LocalDateTime applyIncrements(LocalDateTime date, List<Object[]> increments,
      String calendar) {
    LocalDateTime result = date;
    for (Object[] increment : increments) {
      result =
          plusCalendarUnit(result, (String) increment[0], ((Double) increment[1]).doubleValue(),
              calendar);
      if (result == null) {
        return null;
      }
    }
    return result;
  }

  /** <code>true</code> if one of the increments is finer than a day. */
  static boolean hasTimeIncrement(List<Object[]> increments) {
    for (Object[] increment : increments) {
      if (isTimeUnit((String) increment[0])) {
        return true;
      }
    }
    return false;
  }

  // ==================================================================================
  // arithmetic and comparison hooks
  // ==================================================================================

  /**
   * Subtract a pair of date objects, or add the time quantity arguments of a <code>Plus(...)</code>
   * expression to its single {@link DateObjectExpr} or {@link TimeObjectExpr} argument.
   *
   * @return {@link F#NIL} if the sum is neither a supported date difference nor a date shifted by
   *         quantities with calendar units
   */
  public static @AllowNIL IExpr plusDateObject(IAST ast) {
    if (ast.isAST2()) {
      for (int i = 1; i <= 2; i++) {
        IExpr positive = ast.get(i);
        IExpr negative = ast.get(3 - i);
        if (positive instanceof DateObjectExpr && negative.isTimes() && negative.argSize() == 2
            && negative.first().isMinusOne() && negative.second() instanceof DateObjectExpr) {
          return subtractDateObjects((DateObjectExpr) positive, (DateObjectExpr) negative.second());
        }
      }
    }
    int datePosition = -1;
    for (int i = 1; i < ast.size(); i++) {
      IExpr arg = ast.get(i);
      if (arg.isDateOrTimeObject()) {
        if (datePosition > 0) {
          return F.NIL;
        }
        datePosition = i;
      }
    }
    if (datePosition < 0) {
      return F.NIL;
    }
    List<Object[]> increments = new ArrayList<Object[]>();
    IASTAppendable rest = F.PlusAlloc(ast.size());
    for (int i = 1; i < ast.size(); i++) {
      if (i == datePosition) {
        continue;
      }
      IExpr arg = ast.get(i);
      if (arg.isQuantity() && ((IAST) arg).arg2().isString()) {
        IAST quantity = (IAST) arg;
        String unit = toIncrementUnit(quantity.arg2().toString());
        double count = quantity.arg1().toDoubleDefault(Double.NaN);
        if (unit != null && !Double.isNaN(count)) {
          increments.add(new Object[] {unit, Double.valueOf(count)});
          continue;
        }
      }
      rest.append(arg);
    }
    if (increments.isEmpty()) {
      return F.NIL;
    }
    IExpr date = ast.get(datePosition);
    IExpr shifted;
    if (date instanceof DateObjectExpr) {
      DateObjectExpr dateObject = (DateObjectExpr) date;
      LocalDateTime result =
          applyIncrements(dateObject.start(), increments, dateObject.getCalendar());
      if (result == null) {
        return F.NIL;
      }
      shifted = dateObject.withDateTime(result);
    } else {
      TimeObjectExpr timeObject = (TimeObjectExpr) date;
      LocalDateTime result = applyIncrements(
          LocalDateTime.of(LocalDate.of(2000, 1, 1), timeObject.toData()), increments);
      if (result == null) {
        return F.NIL;
      }
      // a time object wraps around midnight and gets an explicit time zone
      shifted = timeObject.withTime(result.toLocalTime()).withTimeZone(F.CD0);
    }
    if (rest.argSize() == 0) {
      return shifted;
    }
    rest.append(shifted);
    return rest;
  }

  /** Subtract dates before Plus collects them as symbolic terms. */
  private static @AllowNIL IExpr subtractDateObjects(DateObjectExpr to, DateObjectExpr from) {
    DateGranularity granularity = to.getGranularity().compareFineness(from.getGranularity()) < 0
        ? to.getGranularity() : from.getGranularity();
    LocalDateTime start = from.start();
    LocalDateTime end = to.start();
    if (!granularity.isDateOnly()) {
      // Compare instants on the same clock, including named zones with date-specific offsets.
      start = utcInstant(from);
      end = utcInstant(to);
      if (start == null || end == null) {
        return F.NIL;
      }
    }
    start = granularity.truncate(start);
    end = granularity.truncate(end);
    String unit = granularity.getName();
    if (!granularity.isDateOnly()) {
      // Instant differences choose seconds, minutes, hours or days according to their size.
      BigInteger magnitude = nanosBetween(start, end).abs();
      if (magnitude.compareTo(BigInteger.valueOf(NANOS_PER_DAY)) >= 0) {
        unit = "Day";
      } else if (magnitude.compareTo(BigInteger.valueOf(3600_000_000_000L)) >= 0) {
        unit = "Hour";
      } else if (magnitude.compareTo(BigInteger.valueOf(60_000_000_000L)) >= 0) {
        unit = "Minute";
      } else {
        unit = granularity == DateGranularity.INSTANT ? "Second" : granularity.getName();
      }
    }
    IExpr value = DateDifference.difference(start, end, unit);
    if (value.isNIL()) {
      return F.NIL;
    }
    if (to.isRealSeconds() || from.isRealSeconds()) {
      value = F.num(value.evalf());
    }
    return F.Quantity(value, F.stringx(unit + "s"));
  }

  /**
   * Rewrite the implicit multiplication of a date or time object with a string into the property
   * access it was written as.
   *
   * <p>
   * With <code>ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS</code> - the relaxed syntax mode - the
   * input <code>DateObject({2024,7,4})("Day")</code> is parsed as
   * <code>Times(DateObject(...), "Day")</code>, because <code>expr(...)</code> is read as an
   * implicit product. Multiplying a date by a string has no meaning of its own, so it is turned
   * back into <code>DateObject(...)("Day")</code> which the {@link S#DateObject} evaluator
   * resolves.
   * </p>
   *
   * @return {@link F#NIL} if the product is not a date or time object multiplied by a string
   */
  public static @AllowNIL IExpr timesDateObject(IAST ast) {
    if (ast.argSize() != 2) {
      return F.NIL;
    }
    IExpr first = ast.arg1();
    IExpr second = ast.arg2();
    if (first.isDateOrTimeObject() && second.isString()) {
      return F.unaryAST1(first, second);
    }
    if (second.isDateOrTimeObject() && first.isString()) {
      return F.unaryAST1(second, first);
    }
    return F.NIL;
  }

  /**
   * Compare two {@link DateObjectExpr} or two {@link TimeObjectExpr} expressions by their start
   * instant. Dates with a time in different time zones are compared on the same clock.
   *
   * @return {@link F#NIL} if the two expressions are not comparable dates or times
   */
  public static @AllowNIL IExpr compareDateObject(IExpr a0, IExpr a1) {
    if (a0 instanceof DateObjectExpr && a1 instanceof DateObjectExpr) {
      DateObjectExpr date0 = (DateObjectExpr) a0;
      DateObjectExpr date1 = (DateObjectExpr) a1;
      LocalDateTime start0 = date0.start();
      LocalDateTime start1 = date1.start();
      if (date0.getTimeZone() != S.None && date1.getTimeZone() != S.None
          && !date0.getTimeZone().equals(date1.getTimeZone())) {
        start0 = utcInstant(date0);
        start1 = utcInstant(date1);
        if (start0 == null || start1 == null) {
          return F.NIL;
        }
      }
      return F.ZZ(start0.compareTo(start1));
    }
    if (a0 instanceof TimeObjectExpr && a1 instanceof TimeObjectExpr) {
      return F.ZZ(((TimeObjectExpr) a0).toData().compareTo(((TimeObjectExpr) a1).toData()));
    }
    return F.NIL;
  }

  /**
   * Compare two dates as periods of time, or two times: a negative number if <code>a0</code> ends
   * before <code>a1</code> begins, a positive one if it begins after the end of <code>a1</code> and
   * <code>0</code> for the same period of the same calendar.
   *
   * @param head the relation which compares the dates, the owner of the message
   * @return {@link F#NIL} after the message <code>nordol</code> if different periods overlap, or if
   *         the two expressions are not comparable dates or times
   */
  public static @AllowNIL IExpr compareDatePeriods(IExpr a0, IExpr a1, ISymbol head,
      EvalEngine engine) {
    if (a0 instanceof DateObjectExpr && a1 instanceof DateObjectExpr) {
      DateObjectExpr date0 = (DateObjectExpr) a0;
      DateObjectExpr date1 = (DateObjectExpr) a1;
      if (date0.getGranularity() != date1.getGranularity()
          || date0.getGranularity() != DateGranularity.INSTANT
              && !date0.getCalendar().equals(date1.getCalendar())) {
        IExpr starts = compareDateObject(date0, date1);
        if (starts.isNIL()) {
          return F.NIL;
        }
        boolean isFirst = starts.isNegative();
        DateObjectExpr first = isFirst ? date0 : date1;
        DateObjectExpr second = isFirst ? date1 : date0;
        IExpr gap = compareDateObject(first.withEndAsInstant(), second);
        if (gap.isNIL()) {
          return F.NIL;
        }
        if (starts.isZero() || gap.isPositive()) {
          // `1` and `2` cannot be compared because they are overlapping.
          return Errors.printMessage(head, "nordol", F.list(a0, a1), engine);
        }
        return starts;
      }
    }
    return compareDateObject(a0, a1);
  }

  /**
   * The start of a date on the clock of UTC.
   *
   * @return <code>null</code> if its time zone isn't known
   */
  private static LocalDateTime utcInstant(DateObjectExpr date) {
    DateSpec utc = DateString.inZone(dateSpec(date), date, F.C0, EvalEngine.get());
    return utc == null ? null : utc.instant;
  }

  // ==================================================================================
  // date lists as results
  // ==================================================================================

  /** The six element date list of a {@link LocalDateTime}, seconds as a machine real. */
  static IAST dateListOf(LocalDateTime date) {
    return F.List(F.ZZ(DateObjectExpr.toDisplayYear(date.getYear())), F.ZZ(date.getMonthValue()),
        F.ZZ(date.getDayOfMonth()), F.ZZ(date.getHour()), F.ZZ(date.getMinute()),
        F.num(date.getSecond() + date.getNano() / 1.0e9));
  }

  /** The three element date list <code>{y, m, d}</code> of a {@link LocalDateTime}. */
  static IAST dayListOf(LocalDateTime date) {
    return F.List(F.ZZ(DateObjectExpr.toDisplayYear(date.getYear())), F.ZZ(date.getMonthValue()),
        F.ZZ(date.getDayOfMonth()));
  }

  // ==================================================================================
  // evaluators
  // ==================================================================================

  /** <code>$TimeZone</code> - the time zone to assume for dates and times. */
  private static final class TimeZoneConstant extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      // a value given by the user, also inside Block({$TimeZone = ...}, ...), belongs to the engine
      IExpr value = engine.getDollarValue(S.$TimeZone);
      return value.isPresent() ? value : F.CD0;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      // don't set the CONSTANT attribute, the value may be changed by the user
    }
  }

  /**
   * The current value of <code>$TimeZone</code> as an offset in hours, <code>0</code> if it is no
   * real number.
   */
  private static double timeZoneHours(EvalEngine engine) {
    IExpr zone = engine.evaluate(S.$TimeZone);
    if (zone.isReal()) {
      double hours = zone.evalf();
      if (Double.isFinite(hours)) {
        return hours;
      }
    }
    return 0.0;
  }

  /**
   * The offset from GMT in hours of the value of a <code>TimeZone</code> option at
   * <code>date</code>: a real number stands for itself, a named zone such as
   * <code>"America/New_York"</code> gives the offset in force then.
   *
   * @param zone the value of the option
   * @param date a date
   * @param localDate <code>true</code> if <code>date</code> is a wall clock time of the zone,
   *        <code>false</code> if it is GMT
   * @return {@link Double#NaN} if <code>zone</code> names no time zone
   */
  private static double zoneHours(IExpr zone, LocalDateTime date, boolean localDate) {
    if (zone.isReal()) {
      double hours = zone.evalf();
      return Double.isFinite(hours) ? hours : Double.NaN;
    }
    if (zone.isString()) {
      try {
        java.time.zone.ZoneRules rules = java.time.ZoneId.of(zone.toString()).getRules();
        ZoneOffset offset =
            localDate ? rules.getValidOffsets(date).stream().findFirst().orElse(rules.getOffset(date))
                : rules.getOffset(date.toInstant(ZoneOffset.UTC));
        return offset.getTotalSeconds() / 3600.0;
      } catch (java.time.DateTimeException ex) {
        return Double.NaN;
      }
    }
    return Double.NaN;
  }

  /** <code>Tomorrow</code> - the next day as a day granularity date object. */
  private static final class Tomorrow extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return DateObjectExpr.newInstance(
          LocalDateTime.now().truncatedTo(ChronoUnit.DAYS).plusDays(1), DateGranularity.DAY);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      // don't set CONSTANT attribute !
    }
  }

  /**
   * The common part of <code>RandomDate</code> and <code>RandomTime</code>: the arguments
   * <code>(spec, n, DateGranularity -&gt; g)</code>, and a uniformly distributed instant of a
   * period, truncated to the granularity.
   */
  private abstract static class AbstractRandomDate extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int last = ast.argSize();
      DateGranularity granularity = null;
      while (last >= 1 && ast.get(last).isRuleAST()) {
        IExpr option = ast.get(last);
        if (option.first() != S.DateGranularity) {
          return F.NIL;
        }
        granularity = toGranularity(option.second());
        if (granularity == null) {
          return F.NIL;
        }
        last--;
      }
      if (last > 2) {
        return F.NIL;
      }
      IExpr spec = last >= 1 ? ast.arg1() : null;
      IExpr count = last >= 2 ? ast.arg2() : null;
      if (last == 1 && spec.isInteger() && spec.isPositive()) {
        // RandomDate(n) - n dates of the default period
        count = spec;
        spec = null;
      }
      LocalDateTime[] period = period(spec, engine);
      if (period == null) {
        return F.NIL;
      }
      if (count == null) {
        return random(period, granularity, engine);
      }
      int[] dimensions;
      if (count.isInteger()) {
        dimensions = new int[] {count.toIntDefault()};
      } else if (count.isList()) {
        dimensions = new int[count.argSize()];
        for (int i = 0; i < dimensions.length; i++) {
          dimensions[i] = count.getAt(i + 1).toIntDefault();
        }
      } else {
        return F.NIL;
      }
      for (int dimension : dimensions) {
        if (dimension < 0) {
          return F.NIL;
        }
      }
      return randomArray(dimensions, 0, period, granularity, engine);
    }

    private IExpr randomArray(int[] dimensions, int level, LocalDateTime[] period,
        DateGranularity granularity, EvalEngine engine) {
      IASTAppendable list = F.ListAlloc(dimensions[level]);
      for (int i = 0; i < dimensions[level]; i++) {
        engine.checkTimeLimit();
        list.append(level + 1 < dimensions.length
            ? randomArray(dimensions, level + 1, period, granularity, engine)
            : random(period, granularity, engine));
      }
      return list;
    }

    /**
     * The period to choose an instant from: <code>{start, end}</code>, the end excluded.
     *
     * @param spec <code>null</code> for the default period
     * @return <code>null</code> if <code>spec</code> is not a valid period
     */
    abstract LocalDateTime[] period(IExpr spec, EvalEngine engine);

    /** The result for an instant and a granularity, which may be <code>null</code>. */
    abstract IExpr toResult(LocalDateTime instant, DateGranularity granularity);

    private IExpr random(LocalDateTime[] period, DateGranularity granularity, EvalEngine engine) {
      long seconds = period[1].toEpochSecond(ZoneOffset.UTC)
          - period[0].toEpochSecond(ZoneOffset.UTC);
      long nanoDifference = period[1].getNano() - period[0].getNano();
      double random = engine.getRandom().nextDouble();
      LocalDateTime instant;
      if (seconds < Long.MAX_VALUE / 1_000_000_000L - 1) {
        // up to about 292 years the period has a number of nanoseconds that fits a long
        long nanos = seconds * 1_000_000_000L + nanoDifference;
        instant = period[0].plusNanos((long) (random * nanos));
      } else {
        // a longer period is drawn in seconds; a double keeps them to well below a second
        double offset = random * (seconds + nanoDifference / 1.0e9);
        long wholeSeconds = (long) Math.floor(offset);
        long fraction = (long) ((offset - wholeSeconds) * 1.0e9);
        instant = period[0].plusSeconds(wholeSeconds).plusNanos(fraction);
      }
      if (granularity != null) {
        instant = granularity.truncate(instant);
      }
      return toResult(instant, granularity);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_INFINITY;
    }
  }

  /**
   * <code>RandomDate()</code> - a random date of the current year; <code>RandomDate(date)</code> -
   * one of the period the <code>DateObject</code> denotes; <code>RandomDate({date1, date2})</code> -
   * one from the start of <code>date1</code> to the end of <code>date2</code>.
   * <code>RandomDate(spec, n)</code> gives a list of <code>n</code> dates.
   */
  private static final class RandomDate extends AbstractRandomDate {

    @Override
    LocalDateTime[] period(IExpr spec, EvalEngine engine) {
      if (spec == null) {
        LocalDateTime start = DateGranularity.YEAR.truncate(LocalDateTime.now());
        return new LocalDateTime[] {start, DateGranularity.YEAR.next(start)};
      }
      if (spec.isList() && spec.argSize() == 2 && spec.first() instanceof DateObjectExpr
          && spec.second() instanceof DateObjectExpr) {
        LocalDateTime start = ((DateObjectExpr) spec.first()).start();
        LocalDateTime end = ((DateObjectExpr) spec.second()).end();
        // an end before the start is the same interval written the other way round
        return end.isBefore(start) ? new LocalDateTime[] {end, start}
            : new LocalDateTime[] {start, end};
      }
      if (spec instanceof DateObjectExpr) {
        DateObjectExpr date = (DateObjectExpr) spec;
        return new LocalDateTime[] {date.start(), date.end()};
      }
      // First argument `1` is not a valid specification of a time interval.
      Errors.printMessage(S.RandomDate, "nvintv", F.list(spec), engine);
      return null;
    }

    @Override
    IExpr toResult(LocalDateTime instant, DateGranularity granularity) {
      return DateObjectExpr.newInstance(instant,
          granularity == null ? DateGranularity.INSTANT : granularity);
    }
  }

  /**
   * <code>RandomTime()</code> - a random time of the day; <code>RandomTime(time)</code> - one of
   * the period the time denotes; <code>RandomTime({time1, time2})</code> - one from the start of
   * <code>time1</code> to the end of <code>time2</code>. <code>RandomTime(spec, n)</code> gives a
   * list of <code>n</code> times.
   */
  private static final class RandomTime extends AbstractRandomDate {

    private static final LocalDate DAY = LocalDate.of(2000, 1, 1);

    @Override
    LocalDateTime[] period(IExpr spec, EvalEngine engine) {
      if (spec == null) {
        return new LocalDateTime[] {DAY.atStartOfDay(), DAY.plusDays(1).atStartOfDay()};
      }
      if (spec.isList() && spec.argSize() == 2 && !spec.first().isNumber()) {
        TimeObjectExpr from = timeObject(spec.first(), engine);
        TimeObjectExpr to = timeObject(spec.second(), engine);
        if (from == null || to == null) {
          return null;
        }
        LocalDateTime start = LocalDateTime.of(DAY, from.toData());
        LocalDateTime end = to.getGranularity().next(LocalDateTime.of(DAY, to.toData()));
        // an end before the start is the same interval written the other way round
        return end.isBefore(start) ? new LocalDateTime[] {end, start}
            : new LocalDateTime[] {start, end};
      }
      TimeObjectExpr time = timeObject(spec, engine);
      if (time == null) {
        return null;
      }
      LocalDateTime start = LocalDateTime.of(DAY, time.toData());
      return new LocalDateTime[] {start, time.getGranularity().next(start)};
    }

    private static TimeObjectExpr timeObject(IExpr spec, EvalEngine engine) {
      if (spec instanceof TimeObjectExpr) {
        return (TimeObjectExpr) spec;
      }
      if (spec.isList() || spec.isString()) {
        IExpr time = engine.evaluate(F.unaryAST1(S.TimeObject, spec));
        if (time instanceof TimeObjectExpr) {
          return (TimeObjectExpr) time;
        }
      }
      return null;
    }

    @Override
    IExpr toResult(LocalDateTime instant, DateGranularity granularity) {
      return TimeObjectExpr.newInstance(instant.toLocalTime(),
          granularity == null ? DateGranularity.INSTANT : granularity);
    }
  }

  /** <code>Yesterday</code> - the previous day as a day granularity date object. */
  private static final class Yesterday extends AbstractSymbolEvaluator {

    @Override
    public IExpr evaluate(final ISymbol symbol, EvalEngine engine) {
      return DateObjectExpr.newInstance(
          LocalDateTime.now().truncatedTo(ChronoUnit.DAYS).minusDays(1), DateGranularity.DAY);
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      // don't set CONSTANT attribute !
    }
  }

  /**
   * <code>Clock(spec, t, n)</code> - a variable which runs <code>n</code> times through the range
   * <code>spec</code>, each run taking <code>t</code> seconds. <code>spec</code> is
   * <code>vmax</code>, <code>{vmin, vmax}</code> or <code>{vmin, vmax, dv}</code>. Outside a
   * dynamic display the clock doesn't tick: it evaluates to its starting value <code>vmin</code>
   * (<code>0</code> for the forms without <code>vmin</code>), exactly as written.
   */
  private static final class Clock extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.argSize() >= 1) {
        IExpr spec = ast.arg1();
        if (spec.isList()) {
          if (spec.argSize() < 2 || spec.argSize() > 3) {
            return F.NIL;
          }
          return spec.first();
        }
      }
      return F.C0;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_3;
    }
  }

  private static final class AbsoluteTime extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        return F.num(absoluteTime(LocalDateTime.now(), true).evalf());
      }
      IExpr arg1 = ast.arg1();
      if (ast.isAST1() && arg1.isRuleAST() && arg1.first() == S.TimeZone) {
        // the current time as seen in the time zone
        LocalDateTime utc = LocalDateTime.now(java.time.ZoneOffset.UTC);
        double hours = zoneHours(arg1.second(), utc, false);
        if (Double.isNaN(hours)) {
          return F.NIL;
        }
        return F.num(absoluteTime(utc, true).evalf() + hours * 3600.0);
      }
      boolean timeZoneOption =
          ast.isAST2() && ast.arg2().isRuleAST() && ast.arg2().first() == S.TimeZone;
      if (ast.isAST2() && !timeZoneOption) {
        return F.NIL;
      }
      if (arg1.isNumber() && arg1.isReal()) {
        // AbsoluteTime of a number of seconds is the identity
        return arg1;
      }
      DateSpec spec = dateSpec(arg1);
      if (spec == null) {
        return F.NIL;
      }
      boolean real = spec.real;
      if (arg1.isList() && ((IAST) arg1).argSize() == 2 && ((IAST) arg1).arg1().isString()) {
        real = true;
      }
      IExpr seconds = absoluteTime(spec.instant, real);
      boolean hasZone =
          arg1 instanceof DateObjectExpr && spec.dateObject.getTimeZone().isReal();
      if (timeZoneOption || hasZone) {
        // the date is read in its own time zone or in $TimeZone, and the result counts on the clock
        // of the given zone or of $TimeZone
        double hours = timeZoneOption ? zoneHours(ast.arg2().second(), spec.instant, true)
            : timeZoneHours(engine);
        if (Double.isNaN(hours)) {
          return F.NIL;
        }
        double zone = hasZone ? spec.dateObject.getTimeZone().evalf() : timeZoneHours(engine);
        double shift = (hours - zone) * 3600.0;
        return seconds.isInteger() && DoubleMath.isMathematicalInteger(shift)
            ? seconds.plus(F.ZZ((long) shift))
            : F.num(seconds.evalf() + shift);
      }
      return seconds;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }
  }

  private static final class FromAbsoluteTime extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (!arg1.isNumber() || !arg1.isReal()) {
        if (!arg1.isAST() || arg1.isList()) {
          // Argument `1` cannot be interpreted as an absolute time input.
          return Errors.printMessage(S.FromAbsoluteTime, "arg", F.list(arg1), engine);
        }
        return F.NIL;
      }
      LocalDateTime date = plusSecondsOrNull(EPOCH_1900, arg1.evalf());
      if (date == null) {
        // a number of seconds so large that it names no representable date
        return F.NIL;
      }
      return instantObject(date, F.CD0, arg1.isInexactNumber());
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      // FromAbsoluteTime::arg only; the arg messages of other functions have other texts
      newSymbol.putMessage(IPatternMatcher.SET, "arg",
          F.stringx("Argument `1` cannot be interpreted as an absolute time input."));
      super.setUp(newSymbol);
    }
  }

  private static final class UnixTime extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        // the instant itself - LocalDateTime.now() is the wall clock of the local time zone
        return F.ZZ(Instant.now().getEpochSecond());
      }
      DateSpec spec = dateSpec(ast.arg1());
      if (spec == null) {
        return F.NIL;
      }
      IExpr option = F.NIL;
      if (ast.isAST2()) {
        if (!ast.arg2().isRuleAST() || ast.arg2().first() != S.TimeZone) {
          return F.NIL;
        }
        option = ast.arg2().second();
        if (option != S.Automatic && Double.isNaN(zoneHours(option, spec.instant, true))) {
          return F.NIL;
        }
      }
      LocalDateTime date = spec.instant;
      // the time zone of a date object is its own
      IExpr timeZone = option.isPresent() && option != S.Automatic
          && !(ast.arg1() instanceof DateObjectExpr) ? option : spec.dateObject.getTimeZone();
      double hours = zoneHours(timeZone, date, true);
      if (!Double.isNaN(hours)) {
        // the date is given in a local time zone - convert back to GMT
        date = plusSecondsOrNull(date, -hours * 3600.0);
        if (date == null) {
          return F.NIL;
        }
      }
      return unixTime(date);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }
  }

  /**
   * The value of the option <code>TimeZone</code> as a machine real number, by default
   * <code>0.0</code>.
   */
  private static IExpr timeZoneOption(OptionArgs options) {
    IExpr option = options.getOption(S.TimeZone);
    return option.isPresent() && option.isReal() ? F.num(option.evalf()) : F.CD0;
  }

  /** The options of <code>FromUnixTime</code> and <code>FromJulianDate</code>. */
  private static IAST fromDateNumberOptions() {
    return F.List(F.Rule(S.CalendarType, S.Automatic), F.Rule(S.DateFormat, S.Automatic),
        F.Rule(S.DateGranularity, S.Automatic), F.Rule(S.TimeSystem, F.stringx("UT")),
        F.Rule(S.TimeZone, S.Automatic));
  }

  /**
   * Whether the options which only have their default implemented are left at it: the Gregorian
   * calendar, no date format and universal time. Another value is reported.
   */
  private static boolean isDefaultCalendar(IAST ast, OptionArgs options, EvalEngine engine) {
    IExpr[] names = {S.CalendarType, S.DateFormat, S.TimeSystem};
    String[] defaults = {"Gregorian", null, "UT"};
    for (int i = 0; i < names.length; i++) {
      IExpr value = options.getOption((ISymbol) names[i]);
      if (value.isPresent() && value != S.Automatic
          && !(defaults[i] != null && value.isString(defaults[i]))) {
        // `1` currently not supported in `2`.
        Errors.printMessage(ast.topHead(), "unsupported",
            F.List(F.Rule(names[i], value), ast.topHead()), engine);
        return false;
      }
    }
    return true;
  }

  private static final class FromUnixTime extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (!arg1.isNumber() || !arg1.isReal()) {
        return F.NIL;
      }
      IExpr timeZone = F.CD0;
      DateGranularity granularity = DateGranularity.INSTANT;
      if (ast.argSize() > 1) {
        OptionArgs options = new OptionArgs(ast.topHead(), ast, 2, engine);
        if (options.isUnknownOption() || !isDefaultCalendar(ast, options, engine)) {
          return F.NIL;
        }
        timeZone = timeZoneOption(options);
        IExpr option = options.getOption(S.DateGranularity);
        if (option.isPresent() && option != S.Automatic) {
          granularity = toGranularity(option);
          if (granularity == null) {
            return F.NIL;
          }
        }
      }
      LocalDateTime date = plusSecondsOrNull(EPOCH_1970, arg1.evalf() + timeZone.evalf() * 3600.0);
      if (date == null) {
        return F.NIL;
      }
      return DateObjectExpr.newInstance(granularity.truncate(date), granularity,
          DateObjectExpr.GREGORIAN, timeZone, arg1.isInexactNumber());
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, fromDateNumberOptions());
    }
  }

  /**
   * The Julian date at which a variant of the Julian date counts zero, or <code>NaN</code> if
   * <code>variant</code> names none. <code>"Julian"</code> itself is no variant.
   */
  private static double julianVariantEpoch(IExpr variant) {
    if (!variant.isString()) {
      return Double.NaN;
    }
    switch (variant.toString()) {
      case "Modified":
        return 2400000.5;
      case "Reduced":
        return 2400000.0;
      case "Truncated":
        return 2440000.5;
      case "Dublin":
        return 2415020.0;
      case "CNES":
        return 2433282.5;
      case "CCSDS":
        return 2436204.5;
      default:
        return Double.NaN;
    }
  }

  private static final class JulianDate extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        return F.num(julianDate(LocalDateTime.now()));
      }
      double epoch = 0.0;
      IExpr date = ast.arg1();
      if (ast.isAST2()) {
        // JulianDate("variant", date): the Julian date counted from the variant's epoch
        epoch = julianVariantEpoch(ast.arg1());
        if (Double.isNaN(epoch)) {
          if (ast.arg1().equals(F.stringx("Julian"))) {
            // the Julian date itself is no variant
            return F.NIL;
          }
          // Argument `1` is not a recognized Julian date variant.
          return Errors.printMessage(S.JulianDate, "jdtp", F.List(ast.arg1()), engine);
        }
        date = ast.arg2();
      } else if (date.isString()) {
        epoch = julianVariantEpoch(date);
        if (!Double.isNaN(epoch)) {
          // a bare variant is the current instant in that variant
          return F.num(julianDate(LocalDateTime.now()) - epoch);
        }
        if (dateSpec(date) == null) {
          // Argument `1` is not a recognized Julian date variant.
          return Errors.printMessage(S.JulianDate, "jdtp", F.List(date), engine);
        }
        epoch = 0.0;
      }
      DateSpec spec = dateSpec(date);
      if (spec == null) {
        // Argument `1` cannot be interpreted as a date or time input.
        return Errors.printMessage(S.JulianDate, "arg", F.List(date), engine);
      }
      LocalDateTime instant = spec.instant;
      if (date instanceof DateObjectExpr && spec.dateObject.getTimeZone().isReal()) {
        // the Julian date counts the days from noon in Greenwich
        instant = utcInstant(spec.dateObject);
        if (instant == null) {
          return F.NIL;
        }
      }
      return F.num(julianDate(instant) - epoch);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      // JulianDate::arg only; the arg messages of other functions have other texts
      newSymbol.putMessage(IPatternMatcher.SET, "arg",
          F.stringx("Argument `1` cannot be interpreted as a date or time input."));
      super.setUp(newSymbol);
    }
  }

  private static final class FromJulianDate extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      double epoch = 0.0;
      int optionStart = 2;
      if (ast.argSize() >= 2 && !ast.arg2().isRuleAST() && !ast.arg2().isListOfRules(false)) {
        // FromJulianDate("variant", jd)
        epoch = julianVariantEpoch(arg1);
        if (Double.isNaN(epoch)) {
          // Argument `1` is not a recognized Julian date variant.
          return Errors.printMessage(S.FromJulianDate, "jdtp", F.List(arg1), engine);
        }
        arg1 = ast.arg2();
        optionStart = 3;
      }
      if (!arg1.isNumber() || !arg1.isReal()) {
        return F.NIL;
      }
      double julianDate = arg1.evalf() + epoch;
      if (!Double.isFinite(julianDate)) {
        return F.NIL;
      }
      IExpr timeZone = F.CD0;
      if (ast.argSize() >= optionStart) {
        OptionArgs options = new OptionArgs(ast.topHead(), ast, optionStart, engine);
        if (options.isUnknownOption() || !isDefaultCalendar(ast, options, engine)) {
          return F.NIL;
        }
        timeZone = timeZoneOption(options);
      }
      double days = julianDate - JULIAN_DATE_EPOCH_1970;
      long epochDay = (long) Math.floor(days);
      double dayFraction = days - epochDay;
      LocalDateTime date;
      try {
        date = LocalDate.ofEpochDay(epochDay).atStartOfDay()
            .plusNanos(Math.round(dayFraction * NANOS_PER_DAY));
      } catch (DateTimeException | ArithmeticException ex) {
        // A LocalDateTime runs to year +/-999999999 and no further, so a Julian day this large
        // names no date it can hold. WMA answers a DateObject with a year of a few hundred
        // digits, which would need a date representation of arbitrary precision rather than the
        // java.time one used throughout here; leaving the expression alone is the honest answer
        // until there is one.
        return F.NIL;
      }
      LocalDateTime zoned = plusSecondsOrNull(date, timeZone.evalf() * 3600.0);
      return zoned == null ? F.NIL : instantObject(zoned, timeZone, arg1.isInexactNumber());
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      setOptions(newSymbol, fromDateNumberOptions());
    }
  }

  /** <code>Date()</code>: the current local date as a date list with real seconds. */
  private static final class Date extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return dateListOf(LocalDateTime.now());
    }

    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_0;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.setAttributes(Attribute.PROTECTED, Attribute.READPROTECTED);
    }
  }

  private static final class DateList extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        return dateListOf(LocalDateTime.now());
      }
      IExpr last = ast.last();
      if (last.isRuleAST() && last.first() == S.TimeZone) {
        // DateList(date, TimeZone -> tz): the date, read in its own zone or in $TimeZone, as the
        // local time of the zone tz
        IExpr zone = last.second();
        if (ast.isAST1()) {
          LocalDateTime utc = LocalDateTime.ofInstant(Instant.now(), ZoneOffset.UTC);
          double targetHours = zoneHours(zone, utc, false);
          LocalDateTime date =
              Double.isNaN(targetHours) ? null : plusSecondsOrNull(utc, targetHours * 3600.0);
          return date == null ? F.NIL : dateListOf(date);
        }
        if (!ast.isAST2()) {
          return F.NIL;
        }
        DateSpec spec = dateSpec(ast.arg1());
        if (spec == null) {
          return F.NIL;
        }
        IExpr ownZone = spec.dateObject.getTimeZone();
        double sourceHours = ast.arg1() instanceof DateObjectExpr && ownZone.isReal()
            ? ownZone.evalf()
            : timeZoneHours(engine);
        // a named zone has the offset in force at that instant
        LocalDateTime utc = plusSecondsOrNull(spec.instant, -sourceHours * 3600.0);
        if (utc == null) {
          return F.NIL;
        }
        double targetHours = zoneHours(zone, utc, false);
        LocalDateTime date =
            Double.isNaN(targetHours) ? null : plusSecondsOrNull(utc, targetHours * 3600.0);
        return date == null ? F.NIL : dateListOf(date);
      }
      DateSpec spec = dateSpec(ast.arg1());
      if (spec == null) {
        FarDate far = farDate(ast.arg1());
        return far == null ? F.NIL : far.dateList();
      }
      return dateListOf(spec.instant);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }
  }

  private static final class DateObject extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head() instanceof DateObjectExpr) {
        // property access, i.e. DateObject(...)("Year")
        return propertyValue((DateObjectExpr) ast.head(), ast);
      }
      if (ast.isAST0()) {
        return DateObjectExpr.newInstance(LocalDateTime.now().truncatedTo(ChronoUnit.DAYS),
            DateGranularity.DAY);
      }
      IExpr arg1 = ast.arg1();
      // DateObject(date, gran, cal, tz, opts): the options come last, and TimeZone -> tz gives the
      // zone as the fourth argument does - the components are then local time in that zone
      int positional = ast.argSize();
      IExpr timeZone = null;
      IExpr calendarType = S.Automatic;
      while (positional >= 2 && ast.get(positional).isRuleAST()) {
        IAST rule = (IAST) ast.get(positional);
        if (rule.arg1() == S.TimeZone) {
          timeZone = rule.arg2();
        } else if (rule.arg1() == S.CalendarType) {
          calendarType = rule.arg2();
        } else {
          return F.NIL;
        }
        positional--;
      }
      if (positional >= 3) {
        calendarType = ast.arg3();
      }
      if (calendarType != S.Automatic
          && !calendarType.isString(DateObjectExpr.GREGORIAN)
          && !calendarType.isString(DateObjectExpr.JULIAN)) {
        // `1` is not a recognized CalendarType specification.
        return Errors.printMessage(S.DateObject, "nocal", F.list(calendarType), engine);
      }
      if (timeZone == null && positional >= 4) {
        timeZone = ast.get(4);
      }
      if (timeZone != null) {
        if (!timeZone.isReal()) {
          // a named zone is not supported
          return F.NIL;
        }
        timeZone = F.num(timeZone.evalf());
      }
      if (positional == 2 && arg1 instanceof DateObjectExpr
          && ast.arg2() instanceof TimeObjectExpr) {
        LocalDate localDate = ((DateObjectExpr) arg1).start().toLocalDate();
        LocalTime localTime = ((TimeObjectExpr) ast.arg2()).toData();
        return instantObject(LocalDateTime.of(localDate, localTime),
            timeZone == null ? F.CD0 : timeZone, false);
      }
      DateSpec spec;
      if (positional >= 2) {
        DateGranularity granularity = toGranularity(ast.arg2());
        if (granularity == null) {
          return F.NIL;
        }
        spec = dateSpec(arg1, granularity);
      } else {
        spec = dateSpec(arg1);
      }
      if (spec == null) {
        return F.NIL;
      }
      DateObjectExpr dateObject = spec.dateObject;
      if (calendarType != S.Automatic) {
        String calendar = calendarType.toString();
        if (arg1.isList() || arg1.isString()) {
          if (DateObjectExpr.JULIAN.equals(calendar)) {
            dateObject = readInJulianCalendar(spec, arg1);
            if (dateObject == null) {
              return F.NIL;
            }
          }
        } else {
          dateObject = dateObject.withCalendar(calendar);
        }
      }
      return timeZone == null ? dateObject : dateObject.withTimeZone(timeZone);
    }

    /**
     * The date whose year, month and day are the ones of the Julian calendar.
     *
     * @param spec the same date read in the Gregorian calendar
     * @param date the date list or date string
     * @return <code>null</code> if it is no date
     */
    private static DateObjectExpr readInJulianCalendar(DateSpec spec, IExpr date) {
      int[] fields = {spec.instant.getYear(), spec.instant.getMonthValue(), 1};
      LocalDateTime clock = spec.instant;
      if (date.isList() && spec.listSize > 0) {
        // the days count from the begin of the month: 29 February 1900 is a date
        IAST list = (IAST) date;
        int year = list.arg1().toIntDefault();
        int month = list.argSize() >= 2 ? list.arg2().toIntDefault() : 1;
        if (F.isNotPresent(year) || F.isNotPresent(month)) {
          return null;
        }
        long index = DateObjectExpr.toJavaYear(year) * 12L + month - 1L;
        fields[0] = (int) Math.floorDiv(index, 12L);
        fields[1] = (int) Math.floorMod(index, 12L) + 1;
      }
      LocalDateTime first = LocalDateTime.of(fields[0], fields[1], 1, 0, 0);
      LocalDateTime julianFirst =
          DateObjectExpr.ofJulianCalendar(fields[0], fields[1], 1).atStartOfDay();
      LocalDateTime instant = julianFirst.plus(Duration.between(first, clock));
      DateObjectExpr dateObject = spec.dateObject;
      return DateObjectExpr.newInstance(
          DateObjectExpr.truncate(instant, dateObject.getGranularity(), DateObjectExpr.JULIAN),
          dateObject.getGranularity(), DateObjectExpr.JULIAN, dateObject.getTimeZone(),
          dateObject.isRealSeconds());
    }

    /** Evaluate <code>DateObject(...)("element")</code>. */
    private static @AllowNIL IExpr propertyValue(DateObjectExpr dateObject, IAST ast) {
      if (ast.argSize() != 1 || !ast.arg1().isString()) {
        return F.NIL;
      }
      String name = ast.arg1().toString();
      return DateObjectExpr.dateElement(name, dateObject.start(), dateObject, false);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_INFINITY;
    }
  }

  private static final class DateObjectQ extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return F.booleSymbol(ast.arg1() instanceof DateObjectExpr);
    }

    @Override
    public int status() {
      return ImplementationStatus.FULL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_1;
    }
  }

  private static final class TimeObject extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.head() instanceof TimeObjectExpr) {
        TimeObjectExpr timeObject = (TimeObjectExpr) ast.head();
        if (ast.argSize() != 1 || !ast.arg1().isString()) {
          return F.NIL;
        }
        String name = ast.arg1().toString();
        if ("Granularity".equals(name)) {
          return F.stringx(timeObject.getGranularity().getName());
        }
        return DateObjectExpr.dateElement(name,
            LocalDateTime.of(LocalDate.of(2000, 1, 1), timeObject.toData()), null, false);
      }
      if (ast.isAST0()) {
        return TimeObjectExpr.newInstance(LocalTime.now().truncatedTo(ChronoUnit.SECONDS),
            DateGranularity.INSTANT);
      }
      IExpr arg1 = ast.arg1();
      DateGranularity granularity = null;
      if (ast.isAST2()) {
        granularity = toGranularity(ast.arg2());
        if (granularity == null) {
          return F.NIL;
        }
      }
      if (arg1 instanceof TimeObjectExpr) {
        TimeObjectExpr timeObject = (TimeObjectExpr) arg1;
        return granularity == null ? timeObject
            : TimeObjectExpr.newInstance(granularity
                .truncate(LocalDateTime.of(LocalDate.of(2000, 1, 1), timeObject.toData()))
                .toLocalTime(), granularity);
      }
      if (arg1 instanceof DateObjectExpr) {
        DateObjectExpr dateObject = (DateObjectExpr) arg1;
        return TimeObjectExpr.newInstance(dateObject.start().toLocalTime(),
            granularity == null ? DateGranularity.INSTANT : granularity);
      }
      if (arg1.isList()) {
        IAST list = (IAST) arg1;
        int argSize = list.argSize();
        if (argSize < 1 || argSize > 3) {
          return F.NIL;
        }
        double[] components = new double[] {0.0, 0.0, 0.0};
        boolean real = false;
        for (int i = 1; i <= argSize; i++) {
          IExpr arg = list.get(i);
          double value = arg.toDoubleDefault(Double.NaN);
          if (Double.isNaN(value)) {
            return F.NIL;
          }
          if (arg.isInexactNumber()) {
            real = true;
          }
          components[i - 1] = value;
        }
        long nanoOfDay = Math.round(components[0] * 3600.0e9 + components[1] * 60.0e9 //
            + components[2] * 1.0e9);
        LocalTime time = LocalTime.ofNanoOfDay(Math.floorMod(nanoOfDay, NANOS_PER_DAY));
        DateGranularity gran = granularity;
        if (gran == null) {
          gran = argSize == 1 ? DateGranularity.HOUR
              : (argSize == 2 ? DateGranularity.MINUTE : DateGranularity.INSTANT);
        }
        time = gran.truncate(LocalDateTime.of(LocalDate.of(2000, 1, 1), time)).toLocalTime();
        return TimeObjectExpr.newInstance(time, gran, S.None,
            real && gran == DateGranularity.INSTANT && time.getNano() != 0);
      }
      if (arg1.isNumber() && arg1.isReal()) {
        double hours = arg1.evalf();
        long nanoOfDay = Math.round(hours * 3600.0e9);
        LocalTime time = LocalTime.ofNanoOfDay(Math.floorMod(nanoOfDay, NANOS_PER_DAY));
        DateGranularity gran = granularity == null ? DateGranularity.HOUR : granularity;
        time = gran.truncate(LocalDateTime.of(LocalDate.of(2000, 1, 1), time)).toLocalTime();
        return TimeObjectExpr.newInstance(time, gran);
      }
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_3;
    }
  }

  private static final class DateString extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(IAST ast, EvalEngine engine) {
      // DateString(..., TimeZone -> tz): the date is expressed in the zone tz before formatting
      IExpr zone = F.NIL;
      if (ast.argSize() > 0 && ast.last().isRuleAST() && ast.last().first() == S.TimeZone) {
        zone = ast.last().second();
        ast = ast.most();
      }
      if (ast.argSize() > 2) {
        // only the TimeZone option may follow the date and the format
        return Errors.printArgMessage(ast, ARGS_0_2, engine);
      }
      if (ast.isAST0()) {
        LocalDateTime now = now(zone);
        return now == null ? F.NIL
            : F.stringx(formatDate(now, null, DEFAULT_DATE_TIME_FORMAT));
      }
      IExpr arg1 = ast.arg1();
      if (arg1 instanceof TimeObjectExpr) {
        return timeString((TimeObjectExpr) arg1, ast.isAST2() ? ast.arg2() : F.NIL);
      }
      if (ast.isAST1()) {
        if (arg1.isString()) {
          // a single string argument is a format specification for the current date
          LocalDateTime now = now(zone);
          return now == null ? F.NIL
              : F.stringx(formatDate(now, null, new String[] {arg1.toString()}));
        }
        if (arg1.isList() && !isFormattedStringPair(arg1)) {
          if (arg1.argSize() > 0 && ((IAST) arg1).forAll(x -> x.isString())) {
            // a list of format elements for the current date
            LocalDateTime now = now(zone);
            return now == null ? F.NIL : F.stringx(formatDate(now, null, (IAST) arg1));
          }
          DateSpec spec = inZone(dateSpec(arg1), arg1, zone, engine);
          if (spec == null) {
            return F.NIL;
          }
          return F.stringx(formatDate(spec.instant, spec.dateObject, DEFAULT_DATE_TIME_FORMAT));
        }
        DateSpec spec = inZone(dateSpec(arg1), arg1, zone, engine);
        if (spec == null) {
          return F.NIL;
        }
        String[] format = arg1 instanceof DateObjectExpr
            ? defaultFormat(((DateObjectExpr) arg1).getGranularity())
            : DEFAULT_DATE_TIME_FORMAT;
        return F.stringx(formatDate(spec.instant, spec.dateObject, format));
      }
      // two arguments: date and format
      DateSpec spec = inZone(dateSpec(arg1), arg1, zone, engine);
      if (spec == null) {
        return F.NIL;
      }
      IExpr arg2 = ast.arg2();
      if (arg2.isString()) {
        return F.stringx(formatDate(spec.instant, spec.dateObject, new String[] {arg2.toString()}));
      }
      if (arg2.isList()) {
        return F.stringx(formatDate(spec.instant, spec.dateObject, (IAST) arg2));
      }
      return F.NIL;
    }

    /** A time of day, by default as precise as the granularity of the time object. */
    private static @AllowNIL IExpr timeString(TimeObjectExpr time, IExpr format) {
      LocalDateTime date = LocalDate.of(1900, 1, 1).atTime(time.toData());
      if (format.isString()) {
        return F.stringx(formatDate(date, null, new String[] {format.toString()}));
      }
      if (format.isList()) {
        return F.stringx(formatDate(date, null, (IAST) format));
      }
      return format.isPresent() ? F.NIL
          : F.stringx(formatDate(date, null, timeFormat(time.getGranularity())));
    }

    private static String[] timeFormat(DateGranularity granularity) {
      switch (granularity) {
        case HOUR:
          return new String[] {"Hour12Short", " ", "AMPMLowerCase"};
        case MINUTE:
          return new String[] {"Hour24", ":", "Minute"};
        default:
          return new String[] {"Hour24", ":", "Minute", ":", "Second"};
      }
    }

    /** The format of a date object shows the elements it has. */
    private static String[] defaultFormat(DateGranularity granularity) {
      switch (granularity) {
        case YEAR:
          return new String[] {"Year"};
        case MONTH:
          return new String[] {"MonthNameShort", " ", "Year"};
        case HOUR:
        case MINUTE:
          return Stream.of(DEFAULT_DATE_FORMAT, new String[] {" "}, timeFormat(granularity))
              .flatMap(Stream::of).toArray(String[]::new);
        default:
          return granularity.isDateOnly() ? DEFAULT_DATE_FORMAT : DEFAULT_DATE_TIME_FORMAT;
      }
    }

    /**
     * The current date on the clock of <code>zone</code>, or of this computer if <code>zone</code>
     * is {@link F#NIL}.
     *
     * @return <code>null</code> if <code>zone</code> names no time zone
     */
    private static LocalDateTime now(IExpr zone) {
      if (zone.isNIL()) {
        return LocalDateTime.now();
      }
      LocalDateTime utc = LocalDateTime.ofInstant(Instant.now(), ZoneOffset.UTC);
      double targetHours = zoneHours(zone, utc, false);
      return Double.isNaN(targetHours) ? null : plusSecondsOrNull(utc, targetHours * 3600.0);
    }

    /**
     * The date of <code>spec</code> on the clock of <code>zone</code>. The date is read in its own
     * time zone if it is a date object which has one, otherwise in <code>$TimeZone</code>.
     *
     * @param zone the value of the <code>TimeZone</code> option, {@link F#NIL} keeps the date
     * @return <code>null</code> if <code>spec</code> is <code>null</code> or <code>zone</code>
     *         names no time zone
     */
    private static DateSpec inZone(DateSpec spec, IExpr date, IExpr zone, EvalEngine engine) {
      if (spec == null || zone.isNIL()) {
        return spec;
      }
      IExpr ownZone = date instanceof DateObjectExpr ? spec.dateObject.getTimeZone() : S.None;
      double sourceHours =
          ownZone.isReal() || ownZone.isString() ? zoneHours(ownZone, spec.instant, true)
              : timeZoneHours(engine);
      if (Double.isNaN(sourceHours)) {
        return null;
      }
      LocalDateTime utc = plusSecondsOrNull(spec.instant, -sourceHours * 3600.0);
      if (utc == null) {
        return null;
      }
      double targetHours = zoneHours(zone, utc, false);
      LocalDateTime local =
          Double.isNaN(targetHours) ? null : plusSecondsOrNull(utc, targetHours * 3600.0);
      if (local == null) {
        return null;
      }
      DateObjectExpr dateObject = spec.dateObject.withDateTime(local).withTimeZone(zone);
      return new DateSpec(dateObject, local, spec.listSize, spec.real);
    }

    private static boolean isFormattedStringPair(IExpr expr) {
      if (expr.isList()) {
        IAST list = (IAST) expr;
        return list.argSize() == 2 && list.arg1().isString() && list.arg2().isList();
      }
      return false;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_3;
    }
  }

  private static final class DateValue extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST1()) {
        IExpr arg1 = ast.arg1();
        if (arg1.isString()) {
          return DateObjectExpr.dateElement(arg1.toString(), LocalDateTime.now(), null, false);
        }
        if (arg1.isList()) {
          return arg1.mapThread(ast, 1);
        }
        return F.NIL;
      }
      DateSpec spec = dateSpec(ast.arg1());
      if (spec == null) {
        // a list of elements of something which is no date gives the list of the calls
        return ast.arg2().isList() && ast.arg2().argSize() > 0
            ? ((IAST) ast.arg2()).mapThread(x -> ast.setAtCopy(2, x))
            : F.NIL;
      }
      IExpr arg2 = ast.arg2();
      if (arg2.isList()) {
        IASTAppendable result = F.ListAlloc(arg2.size());
        for (int i = 1; i < ((IAST) arg2).size(); i++) {
          IExpr value = elementValue(spec, ((IAST) arg2).get(i));
          if (value.isNIL()) {
            return F.NIL;
          }
          result.append(value);
        }
        return result;
      }
      return elementValue(spec, arg2);
    }

    private static @AllowNIL IExpr elementValue(DateSpec spec, IExpr element) {
      if (!element.isString()) {
        return F.NIL;
      }
      return DateObjectExpr.dateElement(element.toString(), spec.instant, spec.dateObject, false);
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

  private static final class FromDateString extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (!arg1.isString()) {
        return F.NIL;
      }
      DateSpec spec = dateSpec(arg1);
      return spec == null ? F.NIL : spec.dateObject;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private static final class DayName extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        return DateObjectExpr.weekdaySymbol(LocalDateTime.now().getDayOfWeek());
      }
      for (int i = 2; i < ast.size(); i++) {
        if (!ast.get(i).isRuleAST()) {
          // only options such as CalendarType -> "Gregorian" may follow the date
          return F.NIL;
        }
      }
      IExpr arg1 = ast.arg1();
      if (arg1.isString() && DateObjectExpr.toDayOfWeek(arg1) != null) {
        // a weekday name is not a date
        return F.NIL;
      }
      DateSpec spec = dateSpec(arg1);
      if (spec == null) {
        FarDate far = farDate(arg1);
        return far == null ? F.NIL : DateObjectExpr.weekdaySymbol(far.date.getDayOfWeek());
      }
      return DateObjectExpr.weekdaySymbol(spec.instant.getDayOfWeek());
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_2;
    }
  }

  private static final class LeapYearQ extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      DateSpec spec = dateSpec(ast.arg1());
      if (spec == null) {
        return F.NIL;
      }
      return F.booleSymbol(LocalDate.of(spec.instant.getYear(), 1, 1).isLeapYear());
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  // CPD-OFF DayCount and DayRange date pair preamble
  private static final class DayCount extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      DateSpec from = dateSpec(ast.arg1());
      DateSpec to = dateSpec(ast.arg2());
      if (from == null || to == null) {
        return F.NIL;
      }
      if (from.instant.isAfter(to.instant)) {
        // the days between two dates are counted in either order
        DateSpec temp = from;
        from = to;
        to = temp;
      }
      LocalDate start = from.instant.toLocalDate();
      LocalDate end = to.instant.toLocalDate();
      if (ast.argSize() >= 3) {
      // CPD-ON
        if (!isDaySpec(ast.arg3())) {
          // Unrecognized day type specification `1`.
          return Errors.printMessage(S.DayCount, "dtype", F.list(ast.arg3()), engine);
        }
        DayOfWeek dayOfWeek = DateObjectExpr.toDayOfWeek(ast.arg3());
        String dayType = ast.arg3().isString() ? ast.arg3().toString() : null;
        long count = 0;
        LocalDate current = start.plusDays(1);
        while (!current.isAfter(end)) {
          if (matchesDayType(current, dayOfWeek, dayType)) {
            count++;
          }
          current = current.plusDays(1);
        }
        return F.ZZ(count);
      }
      // the length of the time between the two dates rounded to whole days, a half day to the
      // even number of days
      Duration duration = Duration.between(from.instant, to.instant);
      double days = (duration.getSeconds() + duration.getNano() * 1.0e-9) / 86400.0;
      return F.ZZ((long) Math.rint(days));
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
   * <code>true</code> if <code>date</code> matches a weekday or one of the supported day type
   * strings.
   */
  static boolean matchesDayType(LocalDate date, DayOfWeek dayOfWeek, String dayType) {
    if (dayOfWeek != null) {
      return date.getDayOfWeek() == dayOfWeek;
    }
    if (dayType == null) {
      return true;
    }
    boolean weekend = date.getDayOfWeek() == DayOfWeek.SATURDAY //
        || date.getDayOfWeek() == DayOfWeek.SUNDAY;
    switch (dayType) {
      case "Weekend":
      case "WeekendDay":
        return weekend;
      case "Weekday":
      case "BusinessDay":
        return !weekend;
      case "All":
        return true;
      case "EndOfMonth":
        return date.getDayOfMonth() == date.lengthOfMonth();
      case "BeginningOfMonth":
        return date.getDayOfMonth() == 1;
      default:
        return false;
    }
  }

  /**
   * <code>true</code> if the day specification is one this implementation understands.
   */
  static boolean isDaySpec(IExpr expr) {
    if (DateObjectExpr.toDayOfWeek(expr) != null) {
      return true;
    }
    if (expr.isString()) {
      switch (expr.toString()) {
        case "Weekend":
        case "WeekendDay":
        case "Weekday":
        case "BusinessDay":
        case "All":
        case "EndOfMonth":
        case "BeginningOfMonth":
          return true;
        default:
          return false;
      }
    }
    return expr == S.All;
  }

  private static final class DayMatchQ extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      DateSpec spec = dateSpec(ast.arg1());
      if (spec == null || !isDaySpec(ast.arg2())) {
        return F.NIL;
      }
      DayOfWeek dayOfWeek = DateObjectExpr.toDayOfWeek(ast.arg2());
      String dayType = ast.arg2().isString() ? ast.arg2().toString() : null;
      return F.booleSymbol(matchesDayType(spec.instant.toLocalDate(), dayOfWeek, dayType));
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

  private static final class DayPlus extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      DateSpec spec = dateSpec(ast.arg1());
      if (spec == null) {
        return F.NIL;
      }
      int count = ast.arg2().toIntDefault();
      if (!F.isPresent(count)) {
        // Invalid day increment specification `1`; value must be an integer.
        return Errors.printMessage(S.DayPlus, "nint", F.List(ast.arg2()), engine);
      }
      LocalDate date = spec.instant.toLocalDate();
      if (ast.argSize() >= 3) {
        if (!isDaySpec(ast.arg3())) {
          return F.NIL;
        }
        DayOfWeek dayOfWeek = DateObjectExpr.toDayOfWeek(ast.arg3());
        String dayType = ast.arg3().isString() ? ast.arg3().toString() : null;
        int step = count >= 0 ? 1 : -1;
        int remaining = Math.abs(count);
        while (remaining > 0) {
          date = date.plusDays(step);
          if (matchesDayType(date, dayOfWeek, dayType)) {
            remaining--;
          }
        }
      } else {
        date = date.plusDays(count);
      }
      return DateObjectExpr.newInstance(date.atStartOfDay(), DateGranularity.DAY);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_3;
    }

    @Override
    public void setUp(final ISymbol newSymbol) {
      newSymbol.putMessage(IPatternMatcher.SET, "nint", F.stringx(Errors.DAYPLUS_NINT));
    }
  }

  private static final class DayRound extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      DateSpec spec = dateSpec(ast.arg1());
      if (spec == null) {
        return F.NIL;
      }
      if (ast.argSize() >= 3) {
        // the rounding direction ("Next", "Preceding", ...) is not implemented; don't silently
        // round in the default direction instead
        return F.NIL;
      }
      LocalDate date = spec.instant.toLocalDate();
      if (ast.argSize() >= 2) {
        IExpr arg2 = ast.arg2();
        if (arg2.isString() && "Day".equals(arg2.toString())) {
          // nothing to do, the date is rounded to day granularity below
        } else {
          if (!isDaySpec(arg2)) {
            return F.NIL;
          }
          DayOfWeek dayOfWeek = DateObjectExpr.toDayOfWeek(arg2);
          String dayType = arg2.isString() ? arg2.toString() : null;
          while (!matchesDayType(date, dayOfWeek, dayType)) {
            date = date.plusDays(1);
          }
        }
      }
      // a date object keeps its time zone, any other date specification gets none
      IExpr timeZone =
          ast.arg1() instanceof DateObjectExpr ? spec.dateObject.getTimeZone() : S.None;
      return DateObjectExpr.newInstance(date.atStartOfDay(), DateGranularity.DAY,
          DateObjectExpr.GREGORIAN, timeZone, false);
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

  // CPD-OFF DayCount and DayRange date pair preamble
  private static final class DayRange extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      DateSpec from = dateSpec(ast.arg1());
      DateSpec to = dateSpec(ast.arg2());
      if (from == null || to == null) {
        return F.NIL;
      }
      LocalDate start = from.instant.toLocalDate();
      LocalDate end = to.instant.toLocalDate();
      if (start.isAfter(end)) {
      // CPD-ON
        LocalDate swap = start;
        start = end;
        end = swap;
      }
      DayOfWeek dayOfWeek = null;
      String dayType = null;
      if (ast.argSize() >= 3) {
        if (!isDaySpec(ast.arg3())) {
          return F.NIL;
        }
        dayOfWeek = DateObjectExpr.toDayOfWeek(ast.arg3());
        dayType = ast.arg3().isString() ? ast.arg3().toString() : null;
      }
      IASTAppendable result = F.ListAlloc();
      LocalDate current = start;
      while (!current.isAfter(end)) {
        if (matchesDayType(current, dayOfWeek, dayType)) {
          result.append(DateObjectExpr.newInstance(current.atStartOfDay(), DateGranularity.DAY));
        }
        current = current.plusDays(1);
      }
      return result;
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

  private static final class DateRange extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      DateSpec from = dateSpec(ast.arg1());
      DateSpec to = dateSpec(ast.arg2());
      if (from == null || to == null) {
        return F.NIL;
      }
      List<Object[]> increments;
      if (ast.argSize() >= 3) {
        increments = toIncrements(ast.arg3());
        if (increments == null || increments.isEmpty()) {
          return F.NIL;
        }
      } else {
        increments = toIncrements(F.C1);
      }
      LocalDateTime current = from.instant;
      LocalDateTime end = to.instant;
      // As in the Wolfram Language: date lists in, date lists out; otherwise DateObjects, in the
      // calendar and time zone of the start, at its granularity - or at the step's, where the step
      // is finer, so that an hourly range from a day shows its hours
      boolean dateLists = from.listSize > 0 && to.listSize > 0;
      boolean dateStrings = ast.arg1().isString() && ast.arg2().isString();
      DateObjectExpr start = from.dateObject;
      DateGranularity granularity = start.getGranularity();
      DateGranularity stepGranularity = stepGranularity(increments);
      if (stepGranularity.compareFineness(granularity) > 0) {
        granularity = stepGranularity;
      }
      IExpr timeZone = start.getTimeZone();
      if (!granularity.isDateOnly() && (timeZone == null || timeZone == S.None)) {
        timeZone = F.CD0;
      }
      IASTAppendable result = F.ListAlloc();
      int iterations = 0;
      while (!current.isAfter(end)) {
        result.append(dateLists ? dateListOf(current)
            : dateStrings ? F.stringx(dateRangeString(current))
            : DateObjectExpr.newInstance(
                DateObjectExpr.truncate(current, granularity, start.getCalendar()), granularity,
                start.getCalendar(), timeZone, start.isRealSeconds()));
        LocalDateTime next = applyIncrements(current, increments, start.getCalendar());
        if (next == null || !next.isAfter(current) || ++iterations > 100000) {
          break;
        }
        current = next;
      }
      return result;
    }

    /**
     * A date computed from date strings, as a string again: <code>"July 1, 2022 12:00 am"</code>.
     * The dates of a range of date strings and a date string moved by <code>DatePlus</code> are
     * written this way.
     */
    static String dateRangeString(LocalDateTime dateTime) {
      int hour = dateTime.getHour() % 12;
      // the seconds are written only where there are some
      String seconds = dateTime.getSecond() == 0 && dateTime.getNano() == 0 ? ""
          : String.format(Locale.US, ":%02d", dateTime.getSecond());
      return String.format(Locale.US, "%s %d, %d %d:%02d%s %s",
          dateTime.getMonth().getDisplayName(java.time.format.TextStyle.FULL, Locale.US),
          dateTime.getDayOfMonth(), DateObjectExpr.toDisplayYear(dateTime.getYear()),
          hour == 0 ? 12 : hour, dateTime.getMinute(), seconds,
          dateTime.getHour() < 12 ? "am" : "pm");
    }

    /**
     * The granularity the step itself resolves: a whole number of days or coarser units needs no
     * more than a day, an hour step hours and so on, and a fraction of a unit the instant.
     */
    private static DateGranularity stepGranularity(List<Object[]> increments) {
      DateGranularity result = DateGranularity.YEAR;
      for (Object[] increment : increments) {
        double count = ((Double) increment[1]).doubleValue();
        DateGranularity unit;
        if (count != Math.rint(count)) {
          unit = DateGranularity.INSTANT;
        } else {
          switch ((String) increment[0]) {
            case "Hour":
              unit = DateGranularity.HOUR;
              break;
            case "Minute":
              unit = DateGranularity.MINUTE;
              break;
            case "Second":
              unit = DateGranularity.SECOND;
              break;
            default:
              unit = DateGranularity.YEAR;
              break;
          }
        }
        if (unit.ordinal() > result.ordinal()) {
          result = unit;
        }
      }
      return result;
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

  private static final class NextDate extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return nextOrPreviousDate(ast, true);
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

  private static final class PreviousDate extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return nextOrPreviousDate(ast, false);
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

  private static @AllowNIL IExpr nextOrPreviousDate(IAST ast, boolean forward) {
    IExpr dateArgument;
    IExpr specArgument;
    if (ast.isAST1()) {
      dateArgument = F.NIL;
      specArgument = ast.arg1();
    } else {
      dateArgument = ast.arg1();
      specArgument = ast.arg2();
    }
    DateSpec spec;
    if (dateArgument.isNIL()) {
      LocalDateTime now = LocalDateTime.now();
      spec = new DateSpec(DateObjectExpr.newInstance(now), now, 0, false);
    } else {
      spec = dateSpec(dateArgument);
      if (spec == null) {
        return F.NIL;
      }
    }
    // the last moment of the given date: after the end of a whole day, month or year
    final DateGranularity given = spec.dateObject.getGranularity();
    final LocalDateTime last = !forward || given == DateGranularity.INSTANT ? spec.instant
        : given.next(given.truncate(spec.instant)).minusNanos(1);
    DayOfWeek dayOfWeek = DateObjectExpr.toDayOfWeek(specArgument);
    if (dayOfWeek != null) {
      LocalDate date = last.toLocalDate();
      do {
        date = forward ? date.plusDays(1) : date.minusDays(1);
      } while (date.getDayOfWeek() != dayOfWeek);
      return DateObjectExpr.newInstance(date.atStartOfDay(), DateGranularity.DAY);
    }
    DateGranularity granularity = toGranularity(specArgument);
    if (granularity != null) {
      final LocalDateTime result;
      if (forward) {
        // the first period which starts after the given date
        result = granularity.next(granularity.truncate(last));
      } else {
        result = granularity.truncate(granularity.truncate(spec.instant).minusNanos(1));
      }
      final DateObjectExpr date = DateObjectExpr.newInstance(result, granularity);
      return dateArgument instanceof DateObjectExpr && !granularity.isDateOnly()
          ? date.withTimeZone(spec.dateObject.getTimeZone())
          : date;
    }
    if (specArgument.isString()) {
      switch (specArgument.toString()) {
        case "Weekday":
        case "Weekend":
        case "EndOfMonth":
        case "BeginningOfMonth":
          LocalDate date = last.toLocalDate();
          do {
            date = date.plusDays(forward ? 1 : -1);
          } while (!matchesDayType(date, null, specArgument.toString()));
          return DateObjectExpr.newInstance(date.atStartOfDay(), DateGranularity.DAY);
        case "BusinessDay":
          return F.NIL;
        default:
      }
    }
    if (!specArgument.isList()) {
      // `1` is not a recognized date granularity specification.
      return Errors.printMessage(ast.topHead(), "ngran", F.list(specArgument), EvalEngine.get());
    }
    return F.NIL;
  }

  private static final class DatePlus extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (ast.isAST1()) {
        // DatePlus[increment] shifts the current instant, so the only argument is the increment
        // rather than a date, and the answer is a date list because "now" has a time of day. The
        // one argument form was advertised by expectedArgSize all along but read arg2 regardless.
        List<Object[]> nowIncrements = toIncrements(arg1);
        if (nowIncrements == null) {
          return F.NIL;
        }
        LocalDateTime shifted = applyIncrements(LocalDateTime.now(), nowIncrements);
        return shifted == null ? F.NIL : dateListOf(shifted);
      }
      DateSpec spec = dateSpec(arg1);
      if (spec == null) {
        // Expression `1` cannot be interpreted as a date specification.
        return Errors.printMessage(S.DatePlus, "date", F.List(arg1), engine);
      }
      List<Object[]> increments = toIncrements(ast.arg2());
      if (increments == null) {
        IExpr increment = ast.arg2();
        IExpr unknown = increment.isList2() && increment.second().isString()
            && toIncrementUnit(increment.second().toString()) == null ? increment.second()
                : increment;
        // `1` is not a recognized calendar increment specification for DatePlus.
        return Errors.printMessage(S.DatePlus, "inc", F.list(unknown), engine);
      }
      LocalDateTime result =
          applyIncrements(spec.instant, increments, spec.dateObject.getCalendar());
      if (result == null) {
        for (Object[] increment : increments) {
          String unit = String.valueOf(increment[0]);
          double count = ((Number) increment[1]).doubleValue();
          if (count != Math.rint(count) && toCalendarUnit(unit) == null
              && !unit.equals("Decade") && !unit.equals("Century") && !unit.equals("Millennium")) {
            // Argument `1` should be an integer value for `2`.
            return Errors.printMessage(S.DatePlus, "nint", F.list(F.num(count), F.$str(unit)),
                engine);
          }
        }
        return F.NIL;
      }
      if (arg1 instanceof DateObjectExpr) {
        DateObjectExpr dateObject = (DateObjectExpr) arg1;
        DateObjectExpr moved = dateObject.withDateTime(result);
        // an inexact number of seconds gives inexact seconds
        return isInexactSecondsIncrement(ast.arg2()) ? moved.withRealSeconds(true) : moved;
      }
      if (arg1.isString()) {
        // a date string gives a date string
        return F.stringx(DateRange.dateRangeString(result));
      }
      if (spec.listSize > 0) {
        return datePlusList(result, (IAST) arg1,
            hasInexactSeconds(arg1) || isInexactSecondsIncrement(ast.arg2()));
      }
      return instantObject(result, spec.dateObject.getTimeZone(), spec.real);
    }

    /**
     * The date list of the sum of a date list and increments. It is as long as the given date list
     * and longer only as far as the clock fields of the result are not zero: <code>{2026, 12, 31}
     * </code> plus 24 hours is <code>{2027, 1, 1}</code>, plus 25 hours <code>{2027, 1, 1, 1}</code>.
     * A fractional clock field in the given date gives the full date list.
     *
     * @param inexactSeconds the seconds are a machine number even if they are integral
     */
    private static IAST datePlusList(LocalDateTime result, IAST dateList,
        boolean inexactSeconds) {
      boolean fractionalClock = false;
      for (int i = 4; i < dateList.size(); i++) {
        IExpr component = dateList.get(i);
        if (component.isInexactNumber() && !component.isInteger()
            && component.evalf() != Math.rint(component.evalf())) {
          fractionalClock = true;
        }
      }
      int length = fractionalClock ? 6 : Math.max(dateList.argSize(), 3);
      double second = result.getSecond() + result.getNano() / 1.0e9;
      if (second != 0.0) {
        length = 6;
      } else if (result.getMinute() != 0) {
        length = Math.max(length, 5);
      } else if (result.getHour() != 0) {
        length = Math.max(length, 4);
      }
      IAST full = dateListOf(result);
      if (!inexactSeconds && result.getNano() == 0) {
        full = full.setAtCopy(6, F.ZZ(result.getSecond()));
      }
      if (length >= 6) {
        return full;
      }
      IASTAppendable list = F.ListAlloc(length);
      for (int i = 1; i <= length; i++) {
        list.append(full.get(i));
      }
      return list;
    }

    /** Test if <code>date</code> is a date list with inexact seconds. */
    private static boolean hasInexactSeconds(IExpr date) {
      return date.isList() && date.argSize() >= 6 && date.getAt(6).isInexactNumber();
    }

    /** Test if <code>increment</code> adds an inexact number of seconds. */
    private static boolean isInexactSecondsIncrement(IExpr increment) {
      if (increment.isQuantity() || (increment.isList2() && increment.second().isString())) {
        return increment.first().isInexactNumber() && increment.second().isString()
            && increment.second().toString().startsWith("Second");
      }
      if (increment.isList()) {
        return ((IAST) increment).exists(DatePlus::isInexactSecondsIncrement);
      }
      return false;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private static final class DateDifference extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // DateDifference[date] measures from the current instant to date, which is why it comes out
      // negative for a date in the past. dateSpec of the empty list is "now", the same reading
      // DateList[{}] uses. Like DatePlus this arity was advertised by expectedArgSize all along
      // and then read arg2 regardless.
      final boolean fromNow = ast.isAST1();
      DateSpec from = dateSpec(fromNow ? F.CEmptyList : ast.arg1());
      DateSpec to = dateSpec(fromNow ? ast.arg1() : ast.arg2());
      if (from == null || to == null) {
        return F.NIL;
      }
      String unit = "Day";
      if (ast.argSize() >= 3) {
        if (!ast.arg3().isString()) {
          return F.NIL;
        }
        unit = toCalendarUnit(ast.arg3().toString());
        if (unit == null) {
          return F.NIL;
        }
      }
      IExpr zone = from.dateObject.getTimeZone();
      IExpr toZone = to.dateObject.getTimeZone();
      if (!fromNow && ast.arg1() instanceof DateObjectExpr && ast.arg2() instanceof DateObjectExpr
          && zone != S.None && toZone != S.None && !zone.equals(toZone)) {
        // both dates on the clock of the first one
        to = DateString.inZone(to, ast.arg2(), zone, engine);
        if (to == null) {
          return F.NIL;
        }
      }
      IExpr value = difference(from.instant, to.instant, unit);
      if (value.isNIL()) {
        return F.NIL;
      }
      return F.Quantity(value, F.stringx(pluralUnit(unit)));
    }

    private static String pluralUnit(String unit) {
      return unit + "s";
    }

    /**
     * The difference of two dates in the given unit. Exact whenever the result is a whole number of
     * units.
     */
    private static @AllowNIL IExpr difference(LocalDateTime from, LocalDateTime to, String unit) {
      switch (unit) {
        case "Day":
          return exactOrReal(nanosBetween(from, to), NANOS_PER_DAY);
        case "Week":
          // a whole number of weeks is exact, any other difference is a machine number
          BigInteger nanos = nanosBetween(from, to);
          BigInteger weekNanos = BigInteger.valueOf(7 * NANOS_PER_DAY);
          return nanos.remainder(weekNanos).signum() == 0 ? F.ZZ(nanos.divide(weekNanos))
              : F.num(new java.math.BigDecimal(nanos)
                  .divide(new java.math.BigDecimal(weekNanos), java.math.MathContext.DECIMAL64)
                  .doubleValue());
        case "Hour":
          return exactOrReal(nanosBetween(from, to), 3600_000_000_000L);
        case "Minute":
          return exactOrReal(nanosBetween(from, to), 60_000_000_000L);
        case "Second":
          return exactOrReal(nanosBetween(from, to), 1_000_000_000L);
        case "Month":
          return monthOrYearDifference(from, to, 1);
        case "Quarter":
          return monthOrYearDifference(from, to, 3);
        case "Year":
          return monthOrYearDifference(from, to, 12);
        default:
          return F.NIL;
      }
    }

    /**
     * A whole number of units between the two dates is exact. Otherwise the remaining part is
     * measured against the length of the unit it falls into:
     * <code>DateDifference[{2020,1,1},{2020,7,1},"Year"]</code> is <code>182/366</code> because the
     * year 2020 has 366 days.
     */
    private static IExpr monthOrYearDifference(LocalDateTime from, LocalDateTime to,
        int monthsPerUnit) {
      // the number of whole units, using the same end of month clipping as DatePlus
      long units = ChronoUnit.MONTHS.between(from, to) / monthsPerUnit;
      while (!from.plusMonths((units + 1) * monthsPerUnit).isAfter(to)) {
        units++;
      }
      while (from.plusMonths(units * monthsPerUnit).isAfter(to)) {
        units--;
      }
      LocalDateTime shifted = from.plusMonths(units * monthsPerUnit);
      if (shifted.equals(to)) {
        return F.ZZ(units);
      }
      LocalDateTime nextUnit = from.plusMonths((units + 1) * monthsPerUnit);
      double span = Duration.between(shifted, nextUnit).toNanos();
      double fraction = Duration.between(shifted, to).toNanos() / span;
      return F.num(units + fraction);
    }

    /** An exact rational if the nano difference is a multiple of the unit, otherwise a real. */
    private static IExpr exactOrReal(BigInteger nanos, long nanosPerUnit) {
      BigInteger perUnit = BigInteger.valueOf(nanosPerUnit);
      BigInteger[] quotientAndRemainder = nanos.divideAndRemainder(perUnit);
      if (quotientAndRemainder[1].signum() == 0) {
        return F.ZZ(quotientAndRemainder[0]);
      }
      return F.QQ(nanos, perUnit);
    }

    private static long gcd(long a, long b) {
      while (b != 0) {
        long temp = b;
        b = a % b;
        a = temp;
      }
      return a == 0 ? 1 : a;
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

  private static final class TimeZoneOffset extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (ast.isAST0()) {
        return F.CD0;
      }
      IExpr zone = ast.arg1();
      if (zone == S.None) {
        return F.C0;
      }
      if (!zone.isReal()) {
        return F.NIL;
      }
      IExpr base = F.C0;
      if (ast.argSize() >= 2) {
        base = ast.arg2();
        if (base == S.None) {
          base = F.C0;
        } else if (!base.isReal()) {
          return F.NIL;
        }
      }
      return engine.evaluate(F.Subtract(zone, base));
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_0_3;
    }
  }

  private static final class Dated extends AbstractCoreFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // Dated is an inert wrapper
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private static final class DateInterval extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      // DateInterval stays in its unevaluated form; the endpoints are interpreted by the functions
      // which consume it
      return F.NIL;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /**
   * The half open span <code>[start, end)</code> of a date or a date interval.
   *
   * <p>
   * A granular date denotes the whole period it names, so <code>DateObject({2024, 2})</code> spans
   * all of February. A <code>DateInterval</code> includes the full extent of its end date, i.e.
   * <code>DateInterval({{2019,1,1},{2019,1,20}})</code> ends at the beginning of January 21st.
   * </p>
   *
   * @return <code>null</code> if <code>expr</code> is not a date specification
   */
  static LocalDateTime[] boundsOf(IExpr expr) {
    if (isInterval(expr) && expr.first().isList()) {
      IAST endpoints = (IAST) expr.first();
      if (endpoints.argSize() == 2) {
        DateSpec start = dateSpec(endpoints.arg1());
        DateSpec end = dateSpec(endpoints.arg2());
        if (start == null || end == null) {
          return null;
        }
        return new LocalDateTime[] {start.dateObject.start(), end.dateObject.end()};
      }
      return null;
    }
    DateSpec spec = dateSpec(expr);
    if (spec == null) {
      return null;
    }
    return new LocalDateTime[] {spec.dateObject.start(), spec.dateObject.end()};
  }

  /** The granularity of a date or date interval, used to expand an interval to single dates. */
  static DateGranularity granularityOf(IExpr expr) {
    if (expr.isAST(S.DateInterval, 2) && expr.first().isList()) {
      IAST endpoints = (IAST) expr.first();
      if (endpoints.argSize() == 2) {
        DateSpec start = dateSpec(endpoints.arg1());
        return start == null ? null : start.dateObject.getGranularity();
      }
      return null;
    }
    DateSpec spec = dateSpec(expr);
    return spec == null ? null : spec.dateObject.getGranularity();
  }

  private static final class DateBounds extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      if (arg1.isList()) {
        if (!isDateSpecList(arg1)) {
          return F.NIL;
        }
        IAST list = (IAST) arg1;
        IExpr min = extremeDate(list, false);
        IExpr max = extremeDate(list, true);
        if (min.isNIL() || max.isNIL()) {
          return F.NIL;
        }
        return F.List(min, max);
      }
      if (!isDateOrInterval(arg1)) {
        // a plain number or string has no bounds
        return F.NIL;
      }
      LocalDateTime[] bounds = boundsOf(arg1);
      if (bounds == null) {
        return F.NIL;
      }
      DateSpec spec = dateSpec(arg1);
      IExpr timeZone = spec == null ? S.None : spec.dateObject.getTimeZone();
      return F.List(instantObject(bounds[0], timeZone, true),
          instantObject(bounds[1], timeZone, true));
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  /** <code>true</code> if every element of the list can be interpreted as a date. */
  static boolean isDateSpecList(IExpr expr) {
    if (!expr.isList()) {
      return false;
    }
    IAST list = (IAST) expr;
    if (list.isEmpty()) {
      return false;
    }
    for (int i = 1; i < list.size(); i++) {
      if (dateSpec(list.get(i)) == null) {
        return false;
      }
    }
    return true;
  }

  /**
   * The earliest or latest element of a list of dates, returned in the form in which it was given.
   * Of dates with an equal start instant the first one of the list is taken.
   */
  static @AllowNIL IExpr extremeDate(IAST list, boolean maximum) {
    IExpr best = F.NIL;
    DateObjectExpr bestDate = null;
    for (int i = 1; i < list.size(); i++) {
      DateSpec spec = dateSpec(list.get(i));
      if (spec == null) {
        return F.NIL;
      }
      if (bestDate == null || isBetter(spec.dateObject, bestDate, maximum)) {
        bestDate = spec.dateObject;
        best = list.get(i);
      }
    }
    return best;
  }

  private static boolean isBetter(DateObjectExpr candidate, DateObjectExpr current,
      boolean maximum) {
    final int comparison = compareDateObject(candidate, current).toIntDefault(0);
    return maximum ? comparison > 0 : comparison < 0;
  }

  private static final class MaxDate extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return minMaxDate(ast, true);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private static final class MinDate extends AbstractFunctionEvaluator {

    @Override
    public IExpr evaluate(final IAST ast, EvalEngine engine) {
      return minMaxDate(ast, false);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private static @AllowNIL IExpr minMaxDate(IAST ast, boolean maximum) {
    // the dates of an association are its values
    IExpr arg1 = ast.arg1().isAssociation() ? ((IAssociation) ast.arg1()).values() : ast.arg1();
    if (isInterval(arg1)) {
      // MinDate and MaxDate give the endpoints as they were specified, not the half open span
      if (!arg1.first().isList() || ((IAST) arg1.first()).argSize() != 2) {
        return F.NIL;
      }
      IAST endpoints = (IAST) arg1.first();
      DateSpec endpoint = dateSpec(endpoints.get(maximum ? 2 : 1));
      return endpoint == null ? F.NIL : endpoint.dateObject;
    }
    if (arg1.isList() && isDateSpecList(arg1)) {
      return extremeDate((IAST) arg1, maximum);
    }
    return F.NIL;
  }

  private static final class DateWithinQ extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();
      if (!isDateOrInterval(arg1) || !isDateOrInterval(arg2)) {
        return F.NIL;
      }
      LocalDateTime[] outer = boundsOf(arg1);
      LocalDateTime[] inner = boundsOf(arg2);
      if (outer == null || inner == null) {
        return F.NIL;
      }
      if (outer[0].equals(outer[1]) && inner[0].equals(inner[1])) {
        // two instants have no extent - the question is undecidable
        return F.NIL;
      }
      boolean within;
      if (inner[0].equals(inner[1])) {
        // an instant lies in the half open span [start, end)
        within = !inner[0].isBefore(outer[0]) && inner[0].isBefore(outer[1]);
      } else {
        within = !inner[0].isBefore(outer[0]) && !inner[1].isAfter(outer[1]);
      }
      return F.booleSymbol(within);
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

  private static final class DateOverlapsQ extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IExpr arg2 = ast.arg2();
      if (!isDateOrInterval(arg1) || !isDateOrInterval(arg2)) {
        return F.NIL;
      }
      LocalDateTime[] first = boundsOf(arg1);
      LocalDateTime[] second = boundsOf(arg2);
      if (first == null || second == null) {
        return F.NIL;
      }
      boolean overlaps = !first[0].isAfter(second[1]) && !second[0].isAfter(first[1]);
      if (overlaps && !first[0].equals(first[1]) && !second[0].equals(second[1])) {
        // half open intervals only touch if one starts where the other ends
        if (first[1].equals(second[0]) || second[1].equals(first[0])) {
          overlaps = isInterval(arg1) || isInterval(arg2);
        }
      }
      return F.booleSymbol(overlaps);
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

  private static boolean isInterval(IExpr expr) {
    return expr.isAST(S.DateInterval, 2);
  }

  /** <code>true</code> for a {@link DateObjectExpr} or a <code>DateInterval(...)</code>. */
  private static boolean isDateOrInterval(IExpr expr) {
    return expr instanceof DateObjectExpr || isInterval(expr);
  }

  private static final class MidDate extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      DateGranularity granularity = null;
      if (ast.argSize() >= 2) {
        granularity = toGranularity(ast.arg2());
        if (granularity == null) {
          return F.NIL;
        }
      }
      double fraction = 0.5;
      boolean explicitFraction = false;
      if (ast.argSize() >= 3) {
        double value = ast.arg3().toDoubleDefault(Double.NaN);
        if (Double.isNaN(value)) {
          return F.NIL;
        }
        if (value < 0.0 || value > 1.0) {
          // The fraction specification `1` should be a number between 0 and 1.
          return Errors.printMessage(S.MidDate, "fracspec", F.list(ast.arg3()), engine);
        }
        fraction = value;
        explicitFraction = true;
      }
      List<LocalDateTime[]> spans = new ArrayList<LocalDateTime[]>();
      IExpr timeZone = S.None;
      if (arg1.isAssociation()) {
        IAssociation association = (IAssociation) arg1;
        for (int i = 1; i < association.size(); i++) {
          IExpr value = association.getRule(i).second();
          LocalDateTime[] bounds = boundsOf(value);
          if (bounds == null) {
            return F.NIL;
          }
          spans.add(bounds);
        }
      } else if (arg1.isList()) {
        IAST list = (IAST) arg1;
        if (list.isEmpty()) {
          return F.NIL;
        }
        if (isDateSpec(list)) {
          LocalDateTime[] bounds = boundsOf(list);
          if (bounds == null) {
            return F.NIL;
          }
          spans.add(bounds);
        } else {
          for (int i = 1; i < list.size(); i++) {
            LocalDateTime[] bounds = boundsOf(list.get(i));
            if (bounds == null) {
              return F.NIL;
            }
            spans.add(bounds);
          }
        }
      } else {
        LocalDateTime[] bounds = boundsOf(arg1);
        if (bounds == null) {
          return F.NIL;
        }
        spans.add(bounds);
        DateSpec spec = dateSpec(arg1);
        if (spec != null) {
          timeZone = spec.dateObject.getTimeZone();
        }
      }
      if (spans.isEmpty()) {
        return F.NIL;
      }
      LocalDateTime result;
      if (spans.size() == 1) {
        result = interpolate(spans.get(0)[0], spans.get(0)[1], fraction);
      } else if (explicitFraction) {
        // an explicit fraction refers to the overall bounds of the whole collection
        LocalDateTime start = spans.get(0)[0];
        LocalDateTime end = spans.get(0)[1];
        for (LocalDateTime[] span : spans) {
          if (span[0].isBefore(start)) {
            start = span[0];
          }
          if (span[1].isAfter(end)) {
            end = span[1];
          }
        }
        result = interpolate(start, end, fraction);
      } else {
        result = granularMean(spans);
      }
      if (result == null) {
        return F.NIL;
      }
      if (granularity == null) {
        return instantObject(result, timeZone == S.None ? F.CD0 : timeZone, true);
      }
      return DateObjectExpr.newInstance(granularity.truncate(result), granularity);
    }

    /** <code>true</code> if the list itself is a date specification and not a list of dates. */
    private static boolean isDateSpec(IAST list) {
      if (list.argSize() < 1 || list.argSize() > 6) {
        return false;
      }
      for (int i = 1; i < list.size(); i++) {
        if (!list.get(i).isNumber()) {
          return false;
        }
      }
      return dateSpec(list) != null;
    }

    private static LocalDateTime interpolate(LocalDateTime start, LocalDateTime end,
        double fraction) {
      BigInteger nanos = nanosBetween(start, end);
      BigInteger scaled =
          new java.math.BigDecimal(nanos).multiply(java.math.BigDecimal.valueOf(fraction))
              .setScale(0, java.math.RoundingMode.HALF_UP).toBigIntegerExact();
      return plusNanos(start, scaled);
    }

    /**
     * The default &quot;GranularMean&quot; method: the mean of the midpoints of the single spans,
     * each weighted by the length of its span measured in the finest granularity present.
     *
     * <p>
     * Weighting by the finest granularity makes a list of dates which all have the same granularity
     * an unweighted mean, while a coarse date in a list of fine ones counts as often as it contains
     * the finer period.
     * <code>MidDate({DateObject({2024,10,1}), DateObject({2024,10,7},"Week")})</code> therefore
     * gives the same result as listing the seven days of that week separately.
     * </p>
     */
    private static LocalDateTime granularMean(List<LocalDateTime[]> spans) {
      // every length and offset here is a count of nanoseconds between two dates, which a long
      // holds only for spans under about 292 years; anything reaching back to the year zero
      // overflowed it
      BigInteger unit = null;
      for (LocalDateTime[] span : spans) {
        BigInteger length = nanosBetween(span[0], span[1]);
        if (length.signum() > 0 && (unit == null || length.compareTo(unit) < 0)) {
          unit = length;
        }
      }
      if (unit == null) {
        unit = BigInteger.ONE;
      }
      // accumulate as an exact mean of nanosecond offsets relative to the first span
      LocalDateTime origin = spans.get(0)[0];
      BigInteger weightedSum = BigInteger.ZERO;
      BigInteger totalWeight = BigInteger.ZERO;
      for (LocalDateTime[] span : spans) {
        BigInteger length = nanosBetween(span[0], span[1]);
        BigInteger weight = length.divide(unit).max(BigInteger.ONE);
        BigInteger midpoint =
            nanosBetween(origin, span[0]).add(length.divide(BigInteger.valueOf(2L)));
        weightedSum = weightedSum.add(weight.multiply(midpoint));
        totalWeight = totalWeight.add(weight);
      }
      BigInteger[] division = weightedSum.divideAndRemainder(totalWeight);
      BigInteger offset = division[0];
      // round the remainder to the nearest nanosecond
      if (division[1].abs().shiftLeft(1).compareTo(totalWeight.abs()) >= 0) {
        offset = offset.add(BigInteger.valueOf(weightedSum.signum() < 0 ? -1L : 1L));
      }
      return plusNanos(origin, offset);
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

  private static final class DateSelect extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      IExpr arg1 = ast.arg1();
      IExpr criterion = ast.arg2();
      IAST dates;
      if (isInterval(arg1)) {
        LocalDateTime[] bounds = boundsOf(arg1);
        DateGranularity granularity = granularityOf(arg1);
        if (bounds == null || granularity == null) {
          return F.NIL;
        }
        IASTAppendable list = F.ListAlloc();
        LocalDateTime current = granularity.truncate(bounds[0]);
        int iterations = 0;
        while (current.isBefore(bounds[1]) && ++iterations < 100000) {
          list.append(DateObjectExpr.newInstance(current, granularity));
          LocalDateTime next = granularity.next(current);
          if (!next.isAfter(current)) {
            break;
          }
          current = next;
        }
        dates = list;
      } else if (arg1.isList()) {
        dates = (IAST) arg1;
      } else {
        return F.NIL;
      }
      // a criterion with named slots like #Month reads the properties of a date
      boolean namedSlots =
          !criterion.isFree(x -> x.isAST(S.Slot, 2) && x.first().isString(), true);
      IASTAppendable result = F.ListAlloc(dates.size());
      for (int i = 1; i < dates.size(); i++) {
        IExpr date = dates.get(i);
        IExpr argument =
            namedSlots && date instanceof DateObjectExpr ? dateProperties(date, engine) : date;
        IExpr test = engine.evaluate(F.unaryAST1(criterion, argument));
        if (test.isTrue()) {
          result.append(date);
        }
      }
      return result;
    }

    /** The calendar properties of a date as an association. */
    private static IExpr dateProperties(IExpr date, EvalEngine engine) {
      IAssociation properties = F.assoc();
      for (String name : new String[] {"Year", "Month", "Day", "Hour", "Minute", "Second",
          "DayName"}) {
        IExpr value = engine.evaluate(F.unaryAST1(date, F.stringx(name)));
        properties.appendRule(F.Rule(F.stringx(name), value));
      }
      return properties;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_2_1;
    }
  }

  private static final class CalendarConvert extends AbstractFunctionEvaluator {

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      if (!(ast.arg1() instanceof DateObjectExpr) || !ast.arg2().isString()) {
        return F.NIL;
      }
      DateObjectExpr dateObject = (DateObjectExpr) ast.arg1();
      String calendar = ast.arg2().toString();
      if (dateObject.getCalendar().equals(calendar)) {
        return dateObject;
      }
      if (!DateObjectExpr.GREGORIAN.equals(calendar) && !DateObjectExpr.JULIAN.equals(calendar)) {
        return F.NIL;
      }
      return dateObject.withCalendar(calendar);
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_1_2;
    }
  }

  private DateTimeFunctions() {}
}
