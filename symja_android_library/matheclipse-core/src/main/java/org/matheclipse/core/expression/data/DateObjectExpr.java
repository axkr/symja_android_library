package org.matheclipse.core.expression.data;

import java.io.Externalizable;
import java.io.IOException;
import java.io.ObjectInput;
import java.io.ObjectOutput;
import java.math.BigInteger;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Month;
import java.time.format.TextStyle;
import java.time.temporal.WeekFields;
import java.util.Locale;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.builtin.DateTimeFunctions;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.DataExpr;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Data wrapper for a <code>DateObject</code>.
 *
 * <p>
 * Beside the {@link LocalDateTime} instant an instance carries
 * </p>
 * <ul>
 * <li>a {@link DateGranularity} - the calendar period the date denotes,</li>
 * <li>a calendar type - {@value #GREGORIAN} or {@value #JULIAN}. The wrapped {@link LocalDateTime}
 * is the instant in the (proleptic) Gregorian calendar for both of them; only the year, month and
 * day which are displayed are the ones of the calendar,</li>
 * <li>a time zone - {@link S#None} for date only granularities, otherwise the numerical offset to
 * GMT.</li>
 * </ul>
 *
 * <p>
 * The seconds component keeps track of whether it was derived from an inexact number, so that
 * <code>DateObject({2024,2,29,13,5,7})</code> prints an integer while a date computed from a
 * machine number prints a real.
 * </p>
 */
public class DateObjectExpr extends DataExpr<LocalDateTime> implements Externalizable {

  private static final long serialVersionUID = 33260626252103831L;

  public static final String GREGORIAN = "Gregorian";

  public static final String JULIAN = "Julian";

  /** The number of the day in the year of the calendar of <code>dateObject</code>. */
  private static int dayOfYear(LocalDate date, DateObjectExpr dateObject, int year) {
    if (dateObject == null || dateObject.isGregorian()) {
      return date.getDayOfYear();
    }
    return (int) (date.toEpochDay() - ofJulianCalendar(year, 1, 1).toEpochDay()) + 1;
  }

  /** Indexed by {@link DayOfWeek#getValue()} minus one. */
  public static final IBuiltInSymbol[] WEEKDAY_SYMBOLS = new IBuiltInSymbol[] { //
      S.Monday, S.Tuesday, S.Wednesday, S.Thursday, S.Friday, S.Saturday, S.Sunday};

  /**
   * All supported date element names. The index into this array is used by {@link dateElement}.
   */
  public static final String[] DATE_ELEMENTS = new String[] { //
      "Year", "YearShort", "Quarter", "QuarterName", "QuarterNameShort", //
      "Month", "MonthShort", "MonthName", "MonthNameShort", "MonthNameInitial", //
      "Day", "DayShort", "DayName", "DayNameShort", "DayNameInitial", //
      "Hour", "HourShort", "Hour12", "Hour12Short", "Hour24", "Hour24Short", //
      "AMPM", "AMPMLowerCase", //
      "Minute", "MinuteShort", "Second", "SecondShort", "Millisecond", "MillisecondShort", //
      "Week", "WeekShort", "ISOWeek", "ISOWeekYear", "ISOYear", "ISOWeekDay", //
      "ISOYearDay", "ISOYearDayShort", "DayOfYear", "ISOWeekDate", "Granularity"};

  /**
   * Compute a date element.
   *
   * @param asString <code>true</code> for the {@link S#DateString} rendering - zero padded strings
   *        - and <code>false</code> for the {@link S#DateValue} rendering - integers, symbols and
   *        strings
   * @return {@link F#NIL} if <code>name</code> is not a supported date element
   */
  public static IExpr dateElement(String name, LocalDateTime date, DateObjectExpr dateObject,
      boolean asString) {
    int index = DateObjectExpr.dateElementIndex(name);
    if (index < 0) {
      return F.NIL;
    }
    int[] fields = calendarFields(date.toLocalDate(),
        dateObject == null ? GREGORIAN : dateObject.fCalendar);
    final int year = fields[0];
    final int month = fields[1];
    final int day = fields[2];
    int quarter = (month - 1) / 3 + 1;
    switch (name) {
      case "Year":
        if (asString && year <= 0) {
          // a year before year 1 is written 5 BC
          return F.stringx(-toDisplayYear(year) + " BC");
        }
        // the digits without leading zeros: the year 1 is "1", only "ISOYear" has four digits
        return integerOrPadded(toDisplayYear(year), 1, asString);
      case "YearShort":
        return integerOrPadded(Math.abs(toDisplayYear(year)) % 100, 2, asString);
      case "Quarter":
        return integerOrPadded(quarter, 1, asString);
      case "QuarterName":
        return F.stringx("Quarter " + quarter);
      case "QuarterNameShort":
        return F.stringx("Q" + quarter);
      case "Month":
        return integerOrPadded(month, 2, asString);
      case "MonthShort":
        return integerOrPadded(month, 1, asString);
      case "MonthName":
        return F.stringx(Month.of(month).getDisplayName(TextStyle.FULL, Locale.US));
      case "MonthNameShort":
        return F.stringx(Month.of(month).getDisplayName(TextStyle.SHORT, Locale.US));
      case "MonthNameInitial":
        return F.stringx(Month.of(month).getDisplayName(TextStyle.NARROW, Locale.US));
      case "Day":
        return integerOrPadded(day, 2, asString);
      case "DayShort":
        return integerOrPadded(day, 1, asString);
      case "DayName":
        return asString ? F.stringx(date.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.US))
            : weekdaySymbol(date.getDayOfWeek());
      case "DayNameShort":
        return F.stringx(date.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.US));
      case "DayNameInitial":
        return F.stringx(date.getDayOfWeek().getDisplayName(TextStyle.NARROW, Locale.US));
      case "Hour":
      case "Hour24":
        return integerOrPadded(date.getHour(), 2, asString);
      case "HourShort":
      case "Hour24Short":
        return integerOrPadded(date.getHour(), 1, asString);
      case "Hour12":
        return integerOrPadded(hour12(date.getHour()), 2, asString);
      case "Hour12Short":
        return integerOrPadded(hour12(date.getHour()), 1, asString);
      case "AMPM":
        return F.stringx(date.getHour() < 12 ? "AM" : "PM");
      case "AMPMLowerCase":
        return F.stringx(date.getHour() < 12 ? "am" : "pm");
      case "Minute":
        return integerOrPadded(date.getMinute(), 2, asString);
      case "MinuteShort":
        return integerOrPadded(date.getMinute(), 1, asString);
      case "Second":
        return integerOrPadded(date.getSecond(), 2, asString);
      case "SecondShort":
        return integerOrPadded(date.getSecond(), 1, asString);
      case "Millisecond":
        return integerOrPadded(date.getNano() / 1_000_000, 3, asString);
      case "MillisecondShort":
        return integerOrPadded(date.getNano() / 1_000_000, 1, asString);
      case "Week":
      case "ISOWeek":
        return integerOrPadded(date.get(WeekFields.ISO.weekOfWeekBasedYear()), 2, asString);
      case "WeekShort":
        return integerOrPadded(date.get(WeekFields.ISO.weekOfWeekBasedYear()), 1, asString);
      case "ISOWeekYear":
        return integerOrPadded(date.get(WeekFields.ISO.weekBasedYear()), 4, asString);
      case "ISOYear":
        // the year of the calendar of the date, like the month and the day of "ISODate"
        if (asString && year <= 0) {
          // the sign before the padded digits: -0005
          return F.stringx(String.format(Locale.US, "-%04d", -toDisplayYear(year)));
        }
        return integerOrPadded(toDisplayYear(year), 4, asString);
      case "ISOWeekDay":
        return integerOrPadded(date.getDayOfWeek().getValue(), 1, asString);
      case "ISOYearDay":
        return integerOrPadded(dayOfYear(date.toLocalDate(), dateObject, year), 3, asString);
      case "DayOfYear":
      case "ISOYearDayShort":
        return integerOrPadded(dayOfYear(date.toLocalDate(), dateObject, year), 1, asString);
      case "ISOWeekDate":
        return F.stringx(
            String.format(Locale.US, "%04d-W%02d-%d", date.get(WeekFields.ISO.weekBasedYear()),
                date.get(WeekFields.ISO.weekOfWeekBasedYear()), date.getDayOfWeek().getValue()));
      case "Granularity":
        return F.stringx(dateObject == null ? DateGranularity.INSTANT.getName()
            : dateObject.getGranularity().getName());
      default:
        return F.NIL;
    }
  }

  /** The number of days from the epoch day 0 of {@link LocalDate} to the Julian day number 0. */
  private static final long JULIAN_DAY_NUMBER_1970 = 2440588L;

  /**
   * The year, month and day of a proleptic Gregorian date in a calendar.
   *
   * @param calendar {@link #GREGORIAN} or {@link #JULIAN}
   * @return an array <code>{year, month, day}</code>; the year before the year 1 is 0
   */
  public static int[] calendarFields(LocalDate date, String calendar) {
    if (!JULIAN.equals(calendar)) {
      return new int[] {date.getYear(), date.getMonthValue(), date.getDayOfMonth()};
    }
    long c = date.toEpochDay() + JULIAN_DAY_NUMBER_1970 + 32082;
    long d = Math.floorDiv(4 * c + 3, 1461L);
    long e = c - Math.floorDiv(1461 * d, 4L);
    long m = (5 * e + 2) / 153;
    int day = (int) (e - (153 * m + 2) / 5 + 1);
    int month = (int) (m + 3 - 12 * (m / 10));
    int year = (int) (d - 4800 + m / 10);
    return new int[] {year, month, day};
  }

  /**
   * The proleptic Gregorian date of a date in the Julian calendar.
   *
   * @param year the year, the year before the year 1 is 0
   * @param month 1 to 12
   * @param day the day of the month; a day beyond its end is in one of the next months
   */
  public static LocalDate ofJulianCalendar(int year, int month, int day) {
    long a = (14 - month) / 12;
    long y = year + 4800L - a;
    long m = month + 12 * a - 3;
    long julianDayNumber =
        day + (153 * m + 2) / 5 + 365 * y + Math.floorDiv(y, 4L) - 32083;
    return LocalDate.ofEpochDay(julianDayNumber - JULIAN_DAY_NUMBER_1970);
  }

  /**
   * Add whole months of a calendar. The day of the month is kept if the month has it, otherwise it
   * is the last one of the month.
   */
  public static LocalDateTime plusMonths(LocalDateTime date, long months, String calendar) {
    if (!JULIAN.equals(calendar)) {
      return date.plusMonths(months);
    }
    int[] fields = calendarFields(date.toLocalDate(), JULIAN);
    long index = Math.addExact(fields[0] * 12L + fields[1] - 1, months);
    int year = Math.toIntExact(Math.floorDiv(index, 12L));
    int month = (int) Math.floorMod(index, 12L) + 1;
    LocalDate first = ofJulianCalendar(year, month, 1);
    LocalDate next = month == 12 ? ofJulianCalendar(year + 1, 1, 1) : ofJulianCalendar(year, month + 1, 1);
    int day = (int) Math.min(fields[2], next.toEpochDay() - first.toEpochDay());
    return first.plusDays(day - 1).atTime(date.toLocalTime());
  }

  /** The first instant of the period which contains <code>date</code> in a calendar. */
  public static LocalDateTime truncate(LocalDateTime date, DateGranularity granularity,
      String calendar) {
    if (JULIAN.equals(calendar)) {
      int[] fields = calendarFields(date.toLocalDate(), JULIAN);
      switch (granularity) {
        case YEAR:
          return ofJulianCalendar(fields[0], 1, 1).atStartOfDay();
        case QUARTER:
          return ofJulianCalendar(fields[0], ((fields[1] - 1) / 3) * 3 + 1, 1).atStartOfDay();
        case MONTH:
          return ofJulianCalendar(fields[0], fields[1], 1).atStartOfDay();
        default:
          // the other periods are the same ones in both calendars
      }
    }
    return granularity.truncate(date);
  }

  public static int dateElementIndex(String name) {
    for (int i = 0; i < DateObjectExpr.DATE_ELEMENTS.length; i++) {
      if (DateObjectExpr.DATE_ELEMENTS[i].equals(name)) {
        return i;
      }
    }
    return -1;
  }

  private static int hour12(int hour) {
    int result = hour % 12;
    return result == 0 ? 12 : result;
  }

  private static IExpr integerOrPadded(int value, int digits, boolean asString) {
    if (!asString) {
      return F.ZZ(value);
    }
    if (value < 0) {
      return F.stringx(Integer.toString(value));
    }
    StringBuilder buf = new StringBuilder(Integer.toString(value));
    while (buf.length() < digits) {
      buf.insert(0, '0');
    }
    return F.stringx(buf.toString());
  }

  /**
   * Create a date object with {@link DateGranularity#INSTANT} granularity in the Gregorian calendar
   * without a time zone.
   */
  public static DateObjectExpr newInstance(final LocalDateTime value) {
    return new DateObjectExpr(value, DateGranularity.INSTANT, GREGORIAN, S.None, false);
  }

  /** Create a date object in the Gregorian calendar. */
  public static DateObjectExpr newInstance(final LocalDateTime value,
      final DateGranularity granularity) {
    return new DateObjectExpr(value, granularity, GREGORIAN,
        granularity.isDateOnly() ? S.None : F.CD0, false);
  }

  public static DateObjectExpr newInstance(final LocalDateTime value,
      final DateGranularity granularity, final String calendar, final IExpr timeZone,
      final boolean realSeconds) {
    return new DateObjectExpr(value, granularity, calendar, timeZone, realSeconds);
  }

  /**
   * Map a weekday symbol or a weekday name string to a {@link DayOfWeek}.
   *
   * @return <code>null</code> if <code>expr</code> is not a weekday specification
   */
  public static DayOfWeek toDayOfWeek(IExpr expr) {
    for (int i = 0; i < DateObjectExpr.WEEKDAY_SYMBOLS.length; i++) {
      if (expr == DateObjectExpr.WEEKDAY_SYMBOLS[i]) {
        return DayOfWeek.of(i + 1);
      }
    }
    if (expr.isString()) {
      String name = expr.toString();
      for (int i = 0; i < DateObjectExpr.WEEKDAY_SYMBOLS.length; i++) {
        if (DateObjectExpr.WEEKDAY_SYMBOLS[i].getSymbolName().equalsIgnoreCase(name)) {
          return DayOfWeek.of(i + 1);
        }
      }
    }
    return null;
  }

  /** The inverse of {@link #toJavaYear(int)}. */
  public static int toDisplayYear(int year) {
    return year <= 0 ? year - 1 : year;
  }

  /**
   * Convert a year as it is written in a date specification to the astronomical year numbering
   * {@link java.time.LocalDate} uses.
   *
   * <p>
   * There is no year zero, so <code>-1</code> denotes 1 BCE which is the astronomical year
   * <code>0</code>. Positive years are the same in both numberings.
   * </p>
   */
  public static int toJavaYear(int year) {
    return year < 0 ? year + 1 : year;
  }

  /**
   * The mean instant of dates of the same granularity, calendar and time zone, as a date of that
   * granularity.
   *
   * @param dates date objects
   * @return {@link F#NIL} if the dates are of different kinds
   */
  public static @AllowNIL IExpr mean(IAST dates) {
    if (dates.argSize() == 0 || !dates.forAll(x -> x instanceof DateObjectExpr)) {
      return F.NIL;
    }
    final DateObjectExpr first = (DateObjectExpr) dates.arg1();
    BigInteger nanos = BigInteger.ZERO;
    for (IExpr arg : dates) {
      final DateObjectExpr date = (DateObjectExpr) arg;
      if (date.fGranularity != first.fGranularity || !date.fCalendar.equals(first.fCalendar)
          || !date.fTimeZone.equals(first.fTimeZone)) {
        return F.NIL;
      }
      final Duration offset = Duration.between(first.fData, date.fData);
      nanos = nanos.add(BigInteger.valueOf(offset.getSeconds()).multiply(NANOS_PER_SECOND)
          .add(BigInteger.valueOf(offset.getNano())));
    }
    final BigInteger[] mean =
        nanos.divide(BigInteger.valueOf(dates.argSize())).divideAndRemainder(NANOS_PER_SECOND);
    return first.withDateTime(
        first.fData.plusSeconds(mean[0].longValueExact()).plusNanos(mean[1].longValueExact()));
  }

  private static final BigInteger NANOS_PER_SECOND = BigInteger.valueOf(1_000_000_000L);

  public static IBuiltInSymbol weekdaySymbol(DayOfWeek dayOfWeek) {
    return DateObjectExpr.WEEKDAY_SYMBOLS[dayOfWeek.getValue() - 1];
  }

  private DateGranularity fGranularity;

  private String fCalendar;

  private IExpr fTimeZone;

  private boolean fRealSeconds;

  /**
   * No-argument constructor required for {@link Externalizable} deserialization.
   */
  public DateObjectExpr() {
    super(S.DateObject, null);
    fGranularity = DateGranularity.INSTANT;
    fCalendar = GREGORIAN;
    fTimeZone = S.None;
    fRealSeconds = false;
  }

  protected DateObjectExpr(final LocalDateTime value, final DateGranularity granularity,
      final String calendar, final IExpr timeZone, final boolean realSeconds) {
    super(S.DateObject, value);
    fGranularity = granularity;
    fCalendar = calendar;
    fTimeZone = timeZone;
    fRealSeconds = realSeconds;
  }

  @Override
  public int compareTo(IExpr expr) {
    if (expr instanceof DateObjectExpr) {
      DateObjectExpr other = (DateObjectExpr) expr;
      int result = fData.compareTo(other.fData);
      if (result != 0) {
        return result < 0 ? -1 : 1;
      }
      return fGranularity.compareFineness(other.fGranularity);
    }
    return super.compareTo(expr);
  }

  @Override
  public IExpr copy() {
    return new DateObjectExpr(fData, fGranularity, fCalendar, fTimeZone, fRealSeconds);
  }

  /**
   * The date list which is printed for this date object; its length depends on the granularity.
   */
  public IAST dateList() {
    int listSize = fGranularity.getListSize();
    IASTAppendable list = F.ListAlloc(listSize);
    int[] fields = calendarFields(fData.toLocalDate(), fCalendar);
    list.append(F.ZZ(toDisplayYear(fields[0])));
    if (listSize >= 2) {
      list.append(F.ZZ(fields[1]));
    }
    if (listSize >= 3) {
      list.append(F.ZZ(fields[2]));
    }
    if (listSize >= 4) {
      list.append(F.ZZ(fData.getHour()));
    }
    if (listSize >= 5) {
      list.append(F.ZZ(fData.getMinute()));
    }
    if (listSize >= 6) {
      list.append(secondsExpr());
    }
    return list;
  }

  /**
   * The first instant after the period this date object denotes. Equal to {@link #start()} for
   * {@link DateGranularity#INSTANT}.
   */
  public LocalDateTime end() {
    if (!isGregorian()) {
      switch (fGranularity) {
        case YEAR:
          return plusMonths(fData, 12, fCalendar);
        case QUARTER:
          return plusMonths(fData, 3, fCalendar);
        case MONTH:
          return plusMonths(fData, 1, fCalendar);
        default:
          // the other periods are the same ones in both calendars
      }
    }
    return fGranularity.next(fData);
  }

  /**
   * Two dates of the same granularity are equal if they start at the same instant, whatever their
   * calendar and time zone are. Dates of different granularity are not decided.
   */
  @Override
  public COMPARE_TERNARY equalTernary(IExpr that, EvalEngine engine) {
    if (that instanceof DateObjectExpr && this != that) {
      IExpr comparison = DateTimeFunctions.compareDatePeriods(this, that, S.Equal, engine);
      return comparison.isNIL() ? COMPARE_TERNARY.UNDECIDABLE
          : comparison.isZero() ? COMPARE_TERNARY.TRUE : COMPARE_TERNARY.FALSE;
    }
    return super.equalTernary(that, engine);
  }

  @Override
  public boolean equals(final Object obj) {
    if (this == obj) {
      return true;
    }
    if (obj instanceof DateObjectExpr) {
      DateObjectExpr other = (DateObjectExpr) obj;
      return fData.equals(other.fData) && fGranularity == other.fGranularity
          && fCalendar.equals(other.fCalendar) && fTimeZone.equals(other.fTimeZone);
    }
    return false;
  }

  /**
   * Evaluate <code>DateObject(...)("element")</code>, i.e. this date object applied to a date
   * element name.
   */
  @Override
  public IExpr evaluateHead(IAST ast, EvalEngine engine) {
    if (ast.isAST1() && ast.arg1().isString()) {
      return org.matheclipse.core.expression.data.DateObjectExpr.dateElement(ast.arg1().toString(),
          fData, this, false);
    }
    return F.NIL;
  }

  /** A date object is its own normal form, so there is nothing to convert. */
  @Override
  public IAST normal(boolean nilIfUnevaluated) {
    return nilIfUnevaluated ? F.NIL : fullForm();
  }

  /**
   * The <code>DateObject(...)</code> expression which represents this data object. Trailing
   * components which are at their default value are omitted.
   */
  @Override
  public IAST fullForm() {
    boolean printTimeZone = !fGranularity.isDateOnly() || fTimeZone != S.None;
    boolean printCalendar = printTimeZone || !isGregorian();
    IASTAppendable result = F.ast(S.DateObject, 4);
    result.append(dateList());
    result.append(F.stringx(fGranularity.getName()));
    if (printCalendar) {
      result.append(F.stringx(fCalendar));
    }
    if (printTimeZone) {
      result.append(fTimeZone);
    }
    return result;
  }

  public String getCalendar() {
    return fCalendar;
  }

  public DateGranularity getGranularity() {
    return fGranularity;
  }

  public IExpr getTimeZone() {
    return fTimeZone;
  }

  @Override
  public int hashCode() {
    int hash = (fData == null) ? 353 : 353 + fData.hashCode();
    return hash + 31 * fGranularity.hashCode();
  }

  @Override
  public boolean isDateOrTimeObject() {
    return true;
  }

  @Override
  public int hierarchy() {
    return DATEOBJECTEXPRID;
  }

  public boolean isGregorian() {
    return GREGORIAN.equals(fCalendar);
  }

  public boolean isRealSeconds() {
    return fRealSeconds;
  }

  @Override
  public void readExternal(ObjectInput in) throws IOException, ClassNotFoundException {
    fData = (LocalDateTime) in.readObject();
    fGranularity = DateGranularity.values()[in.readInt()];
    fCalendar = in.readUTF();
    fTimeZone = (IExpr) in.readObject();
    fRealSeconds = in.readBoolean();
  }

  /** The seconds component including a possible fraction. */
  public IExpr secondsExpr() {
    int nano = fData.getNano();
    if (fRealSeconds || nano != 0) {
      return F.num(fData.getSecond() + nano / 1.0e9);
    }
    return F.ZZ(fData.getSecond());
  }

  /** The first instant of the period this date object denotes. */
  public LocalDateTime start() {
    return fData;
  }

  @Override
  public String toString() {
    return fullForm().toString();
  }

  /**
   * Return a copy of this date object which denotes the period with another instant in it.
   *
   * @param dateTime an instant, which is truncated to the granularity of this date object
   */
  public DateObjectExpr withDateTime(LocalDateTime dateTime) {
    return new DateObjectExpr(truncate(dateTime, fGranularity, fCalendar), fGranularity, fCalendar,
        fTimeZone, fRealSeconds);
  }

  /** Return this date in another calendar, {@link #GREGORIAN} or {@link #JULIAN}. */
  public DateObjectExpr withCalendar(String calendar) {
    if (!fCalendar.equals(calendar) && (fGranularity == DateGranularity.YEAR
        || fGranularity == DateGranularity.QUARTER || fGranularity == DateGranularity.MONTH)) {
      // a month or a year is the one with the same name
      int[] fields = calendarFields(fData.toLocalDate(), fCalendar);
      LocalDate first = JULIAN.equals(calendar) ? ofJulianCalendar(fields[0], fields[1], 1)
          : LocalDate.of(fields[0], fields[1], 1);
      return new DateObjectExpr(first.atStartOfDay(), fGranularity, calendar, fTimeZone,
          fRealSeconds);
    }
    return new DateObjectExpr(truncate(fData, fGranularity, calendar), fGranularity, calendar,
        fTimeZone, fRealSeconds);
  }

  /** The instant at which this date ends, in the same time zone. */
  public DateObjectExpr withEndAsInstant() {
    return new DateObjectExpr(fGranularity == DateGranularity.INSTANT ? fData : end(),
        DateGranularity.INSTANT, fCalendar, fTimeZone, fRealSeconds);
  }

  /**
   * Return a copy of this date object with a different granularity. The instant is truncated to the
   * new granularity, the time zone is kept.
   */
  public DateObjectExpr withGranularity(DateGranularity granularity) {
    return new DateObjectExpr(truncate(fData, granularity, fCalendar), granularity, fCalendar, fTimeZone,
        fRealSeconds);
  }

  public DateObjectExpr withRealSeconds(boolean realSeconds) {
    return new DateObjectExpr(fData, fGranularity, fCalendar, fTimeZone, realSeconds);
  }

  public DateObjectExpr withTimeZone(IExpr timeZone) {
    return new DateObjectExpr(fData, fGranularity, fCalendar, timeZone, fRealSeconds);
  }

  @Override
  public void writeExternal(ObjectOutput output) throws IOException {
    output.writeObject(fData);
    output.writeInt(fGranularity.ordinal());
    output.writeUTF(fCalendar);
    output.writeObject(fTimeZone);
    output.writeBoolean(fRealSeconds);
  }
}
